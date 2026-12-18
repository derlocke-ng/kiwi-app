package io.github.derlocke_ng.kiwi.unlock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.derlocke_ng.kiwi.MainActivity
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.KiwiApplication
import io.github.derlocke_ng.kiwi.core.CaBundle
import io.github.derlocke_ng.kiwi.core.ControlApi
import io.github.derlocke_ng.kiwi.core.Lookup
import io.github.derlocke_ng.kiwi.core.Membership
import io.github.derlocke_ng.kiwi.core.Phone
import io.github.derlocke_ng.kiwi.core.Wait
import io.github.derlocke_ng.kiwi.core.Watch
import io.github.derlocke_ng.kiwi.lock.KeystoreVault
import kotlinx.coroutines.runBlocking
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * A machine waiting for unlock, told while Kiwi is locked or closed (the owner, 18 Dec 2026): one note per machine
 * per wait, "NAME waits for unlock", whose tap opens its page. The controller key rests behind Kiwi's lock, so this
 * asks with the watch token a login got (`Watch` in core), sealed by a Keystore key no lock guards, as the VPN's
 * config: it reads which machines wait, nothing else. Every 15 minutes with a network, and once after each login.
 * The same look follows a rotation of the network's CA (`/api/ca`, no token), as the session does.
 */
object Watcher {
    private const val EVERY = 1
    private const val NOW = 2
    private const val CHANNEL = "waits"
    private const val PREFS = "watch"

    /** After a login: the watch token kept for [membership]'s control node, and the looks begun. */
    fun keep(context: Context, membership: Membership, token: String) {
        WatchStore(context).write(membership.url, token)
        schedule(context)
    }

    /** Whether a watch token is kept for [membership]'s control node. */
    fun has(context: Context, membership: Membership): Boolean = WatchStore(context).read()?.first == membership.url

    /** Leaving the network: the token, the looks and the notes go. */
    fun forget(context: Context) {
        WatchStore(context).forget()
        context.getSystemService(JobScheduler::class.java)?.run {
            cancel(EVERY)
            cancel(NOW)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        context.getSystemService(NotificationManager::class.java)?.activeNotifications?.filter { it.tag?.startsWith(TAG) == true }
            ?.forEach { context.getSystemService(NotificationManager::class.java)?.cancel(it.tag, it.id) }
    }

    private fun schedule(context: Context) {
        val jobs = context.getSystemService(JobScheduler::class.java) ?: return
        val service = ComponentName(context, WatchJob::class.java)
        if (jobs.getPendingJob(EVERY) == null) {
            jobs.schedule(
                JobInfo.Builder(EVERY, service)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(15 * 60_000L)
                    .setPersisted(true)
                    .build(),
            )
        }
        jobs.schedule(JobInfo.Builder(NOW, service).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
    }

    /** One look: which machines wait, a note for each new wait, the notes of waits that ended taken away. Blocks. */
    internal fun look(context: Context) {
        val store = WatchStore(context)
        val (url, token) = store.read() ?: return
        val phone = Phone(File(context.filesDir, "controller.json"), KeystoreVault(context))
        val membership = phone.membership()
        if (membership == null || membership.url != url) {
            forget(context)
            return
        }
        val lookup = Lookup(servers = { dnsServers(context) })
        lookup.beside.sockets = LanSockets(context, lookup.beside)
        val host = runCatching { java.net.URI(url).host }.getOrNull()
        if (host != null) {
            val lan = context.getSharedPreferences("control-lan", Context.MODE_PRIVATE).getString(url, "").orEmpty()
            lookup.beside.set(host, lan.split(',').filter { it.isNotBlank() })
        }
        val api = ControlApi(url, membership.caPem, token, lookup, pin = membership.pinBytes)
        // a CA rotation followed while Kiwi is closed (backlog 33): its bundle, then its end, taken over this connection
        // as the session does (CaBundle), so a phone not opened through the overlap does not have to join again
        if (membership.pin == null && membership.caPem.isNotBlank()) {
            runCatching { CaBundle.fresh(api, membership.caPem) }.getOrNull()?.let { ca ->
                runCatching {
                    api.trust(ca)
                    phone.caMoved(url, ca)
                    host?.let { (context.applicationContext as? KiwiApplication)?.vpn?.homeCa(it, ca) }
                }
            }
        }
        // this phone's VPN by its device name: a master's key rotation followed while Kiwi is closed (backlog 33)
        val vpn = (context.applicationContext as? KiwiApplication)?.vpn
        val looked = Watch.look(api, vpn?.let { runBlocking { it.deviceName() } }.orEmpty())
        // kept before the look ends: the phone may stop Kiwi right after, and the control node counts it as told
        looked?.next?.let { next -> runCatching { runBlocking { vpn?.learnNext(next) } } }
        val waiting = looked?.waiting
        if (waiting == null) {
            // withdrawn (the controller removed or the store rekeyed): the next login asks for a new one
            forget(context)
            return
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val (news, told) = Watch.news(waiting, prefs.getStringSet("told", emptySet()).orEmpty())
        prefs.edit().putStringSet("told", told).apply()
        val notes = context.getSystemService(NotificationManager::class.java) ?: return
        val names = waiting.map { it.name }.toSet()
        notes.activeNotifications.filter { it.tag?.startsWith(TAG) == true && it.tag.removePrefix(TAG) !in names }
            .forEach { notes.cancel(it.tag, it.id) }
        if (news.isEmpty()) return
        notes.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.watch_channel), NotificationManager.IMPORTANCE_HIGH))
        news.forEach { tell(context, notes, it) }
    }

    private fun tell(context: Context, notes: NotificationManager, wait: Wait) {
        val open = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.OPEN, MainActivity.OPEN_MACHINE)
            .putExtra(MainActivity.MACHINE, wait.name)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, wait.name.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.watch_title, wait.name))
            .setContentText(context.getString(R.string.watch_text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .build()
        runCatching { notes.notify(TAG + wait.name, 1, note) }
    }

    /** The DNS servers of the networks the phone is on, the one in use first (as the app's own lookup). */
    private fun dnsServers(context: Context): List<java.net.InetAddress> {
        val networks = context.getSystemService(ConnectivityManager::class.java) ?: return emptyList()
        val inUse = networks.activeNetwork
        @Suppress("DEPRECATION")
        val all = listOfNotNull(inUse) + networks.allNetworks.filter { it != inUse }
        return all.flatMap { networks.getLinkProperties(it)?.dnsServers.orEmpty() }.distinct()
    }

    private const val TAG = "waits:"
}

/** The look, run by the phone's job scheduler. */
class WatchJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            // no answer (away from every network, the control node restarting): the next look asks again
            runCatching { Watcher.look(applicationContext) }
            jobFinished(params, false)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}

/** The watch token and the control node it is for, sealed by a Keystore key no lock guards (it reads only who waits). */
private class WatchStore(context: Context) {
    private val file = File(context.filesDir, "watch.bin")

    fun read(): Pair<String, String>? = runCatching {
        if (!file.isFile) return null
        val sealed = file.readBytes()
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV)) }
        val text = cipher.doFinal(sealed, IV, sealed.size - IV).decodeToString()
        text.substringBefore('\n') to text.substringAfter('\n')
    }.getOrNull()

    fun write(url: String, token: String) {
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val next = File(file.parentFile, file.name + ".new")
        next.writeBytes(cipher.iv + cipher.doFinal("$url\n$token".toByteArray()))
        java.nio.file.Files.move(next.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
    }

    fun forget() {
        file.delete()
        runCatching { KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(ALIAS) }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "kiwi-watch"
        const val AES_GCM = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
