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
import io.github.derlocke_ng.kiwi.MainActivity
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.KeystoreSealer
import io.github.derlocke_ng.kiwi.KiwiApplication
import io.github.derlocke_ng.kiwi.core.Alert
import io.github.derlocke_ng.kiwi.core.AlertNews
import io.github.derlocke_ng.kiwi.core.CaBundle
import io.github.derlocke_ng.kiwi.core.JoinWait
import io.github.derlocke_ng.kiwi.core.ControlApi
import io.github.derlocke_ng.kiwi.core.KiwiException
import io.github.derlocke_ng.kiwi.core.Lookup
import io.github.derlocke_ng.kiwi.core.Membership
import io.github.derlocke_ng.kiwi.core.PageAddress
import io.github.derlocke_ng.kiwi.core.Phone
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.Restart
import io.github.derlocke_ng.kiwi.core.Watch
import io.github.derlocke_ng.kiwi.core.replaceWith
import io.github.derlocke_ng.kiwi.lock.KeystoreVault
import io.github.derlocke_ng.kiwi.vpn.KiwiVpn
import kotlinx.coroutines.runBlocking
import java.io.File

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
    private const val SOON = 3
    private const val CHANNEL = "waits"
    private const val PREFS = "watch"

    /** What seals the watch token: Android's Keystore, but in a test. */
    @Volatile
    internal var sealer: () -> io.github.derlocke_ng.kiwi.Sealer = { KeystoreSealer("kiwi-watch") }

    /** Kiwi is on the screen: it shows a wait of the control node itself there, no note beside it. */
    @Volatile
    var inFront = false

    /**
     * Another look in a minute or three, not only in a quarter of an hour: a machine is restarting or the control node
     * silent, and may wait for a person. [first]: counted anew; at most [SOON_TIMES] in a row.
     */
    fun soon(context: Context, first: Boolean = false) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val n = if (first) 0 else prefs.getInt("soon", 0)
        if (n >= SOON_TIMES || WatchStore(context).read() == null) return
        prefs.edit().putInt("soon", n + 1).apply()
        context.getSystemService(JobScheduler::class.java)?.schedule(
            JobInfo.Builder(SOON, ComponentName(context, WatchJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(if (n < 3) 60_000L else 180_000L).build(),
        )
    }

    /** More notifications (More, Notifications): off, Kiwi tells only what needs a person (the owner, 20 Dec 2026). */
    fun more(context: Context): Boolean = context.getSharedPreferences(NOTES, Context.MODE_PRIVATE).getBoolean("more", false)

    fun setMore(context: Context, on: Boolean) = context.getSharedPreferences(NOTES, Context.MODE_PRIVATE).edit().putBoolean("more", on).apply()

    /** The control node's machine its owner waited for when Kiwi left the screen; null: it is back, or nobody waits. */
    fun waitedFor(context: Context, name: String?) {
        val edit = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (name == null) edit.remove("back") else edit.putString("back", name)
        edit.apply()
    }

    /** The control node answers: where its machine was waited for and more notifications are on, that it runs again. */
    private fun tellBack(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val name = prefs.getString("back", null) ?: return
        prefs.edit().remove("back").apply()
        if (inFront || !more(context)) return
        val notes = context.getSystemService(NotificationManager::class.java) ?: return
        // a quieter one than a wait, and its own in the phone's settings
        notes.createNotificationChannel(NotificationChannel(CHANNEL_MORE, context.getString(R.string.notes_more), NotificationManager.IMPORTANCE_DEFAULT))
        val tap = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(context, CHANNEL_MORE).setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.notice_back, name)).setContentIntent(tap).setAutoCancel(true).build()
        runCatching { notes.notify(BACK, 1, note) }
    }

    /** [name] was unlocked: its note goes. */
    fun done(context: Context, name: String) {
        context.getSystemService(NotificationManager::class.java)?.cancel(TAG + name, 1)
    }

    /** After a login: the watch token kept for [membership]'s control node, and the looks begun. */
    fun keep(context: Context, membership: Membership, token: String) {
        WatchStore(context).write(membership.url, token)
        schedule(context)
    }

    /**
     * The looks begun, whether or not there is a token yet: without one a look still follows the network's CA and the page's address, by which
     * a phone comes back at all. Only a login can ask for a token, as the phone's key is behind Kiwi's lock. Whoever joined and put the phone
     * away within seconds had no look until Kiwi was opened again (30 Dec 2026).
     */
    fun begin(context: Context) {
        context.getSystemService(JobScheduler::class.java)?.let { every(it, ComponentName(context, WatchJob::class.java)) }
    }

    /** The control page is at another address: the watch token goes along. */
    fun moved(context: Context, from: Membership, to: Membership) {
        val store = WatchStore(context)
        store.read()?.takeIf { it.first == from.url }?.let { store.write(to.url, it.second) }
    }

    /**
     * Whether a watch token is kept for [membership]'s control node; where it is, its looks are begun again where the phone
     * dropped them (Kiwi stopped by hand ends them, the token stays).
     */
    fun has(context: Context, membership: Membership): Boolean =
        (WatchStore(context).read()?.first == membership.url).also { if (it) schedule(context) }

    /** Leaving the network: the token, the looks and the notes go. */
    fun forget(context: Context) {
        WatchStore(context).forget()
        context.getSystemService(JobScheduler::class.java)?.run {
            cancel(EVERY)
            cancel(NOW)
            cancel(SOON)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        context.getSystemService(NotificationManager::class.java)?.activeNotifications?.filter { it.tag?.let { t -> t.startsWith(TAG) || t.startsWith("e ") || t.startsWith("o") || t.startsWith(JOIN) } == true }
            ?.forEach { context.getSystemService(NotificationManager::class.java)?.cancel(it.tag, it.id) }
    }

    private fun schedule(context: Context) {
        val jobs = context.getSystemService(JobScheduler::class.java) ?: return
        val service = ComponentName(context, WatchJob::class.java)
        every(jobs, service)
        jobs.schedule(JobInfo.Builder(NOW, service).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
    }

    private fun every(jobs: JobScheduler, service: ComponentName) {
        if (jobs.getPendingJob(EVERY) == null) {
            jobs.schedule(
                JobInfo.Builder(EVERY, service)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(15 * 60_000L)
                    .setPersisted(true)
                    .build(),
            )
        }
    }

    /** The page is silent at the address kept: looked for at the names it may have by now, and the phone goes there. An open Kiwi does that itself. */
    private fun foundElsewhere(context: Context, phone: io.github.derlocke_ng.kiwi.core.Phone, me: Membership, lookup: Lookup): Boolean {
        if (inFront) return false
        val to = PageAddress.find(me, lookup) ?: return false
        if (!phone.pageMoved(me.url, to)) return false
        io.github.derlocke_ng.kiwi.PageMoved.keep(context, me, to)
        return true
    }

    /** The same look, at the page's new address: once, whatever is there. */
    private fun again(context: Context) {
        if (!moving) try {
            moving = true
            look(context)
        } finally {
            moving = false
        }
    }

    @Volatile
    private var moving = false

    /** The phone's own way to an address, but in a test. */
    @Volatile
    internal var names: (String) -> Array<java.net.InetAddress> = java.net.InetAddress::getAllByName

    /** One look: which machines wait, a note for each new wait, the notes of waits that ended taken away. Blocks. */
    internal fun look(context: Context) {
        val store = WatchStore(context)
        val kept = store.read()
        val phone = io.github.derlocke_ng.kiwi.lock.phoneOf(context)
        // (what cannot be read at this moment is no phone that left its network, nor one that could be read again a moment later)
        val membership = phone.membership() ?: if (phone.unread()) return else phone.membership()
        if (membership == null || kept != null && membership.url != kept.first) {
            forget(context)
            return
        }
        val url = membership.url
        val lookup = Lookup(own = { names(it) }, servers = { dnsServers(context) })
        lookup.beside.sockets = LanSockets(context, lookup.beside)
        val host = runCatching { java.net.URI(url).host }.getOrNull()
        if (host != null) {
            val lan = context.getSharedPreferences("control-lan", Context.MODE_PRIVATE).getString(url, "").orEmpty()
            lookup.beside.set(host, lan.split(',').filter { it.isNotBlank() })
        }
        val api = ControlApi(url, membership.caPem, kept?.second, lookup, pin = membership.pinBytes)
        // asked with little patience first: a control node that is down costs no long waits
        if (!api.answers()) {
            // the page may have another name by now, and the one kept here be gone (the owner's phone stood outside, 30 Dec 2026)
            if (foundElsewhere(context, phone, membership, lookup)) return again(context)
            lookAtBoots(context, (context.applicationContext as? KiwiApplication)?.vpn)
            return
        }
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
        // the page's address, heard while the one before still answers: whoever does not open Kiwi for weeks is not left behind
        if (!inFront) {
            val me = phone.membership()?.takeIf { it.url == url } ?: return
            PageAddress.heard(me, lookup)?.let { to ->
                if (phone.pageMoved(url, to) && to.url != url) {
                    io.github.derlocke_ng.kiwi.PageMoved.keep(context, me, to)
                    return again(context)
                }
            }
        }
        // who waits is told to a token only
        if (kept == null) return
        // this phone's VPN by its device name: a master's key rotation followed while Kiwi is closed (backlog 33)
        val vpn = (context.applicationContext as? KiwiApplication)?.vpn
        val looked = try {
            Watch.look(api, vpn?.let { runBlocking { it.deviceName() } }.orEmpty())
        } catch (e: KiwiException) {
            // (another certificate: the address leads to another machine of the network since)
            if (e.problem == Problem.NotTrusted && foundElsewhere(context, phone, membership, lookup)) return again(context)
            if (e.problem !in setOf(Problem.NoAnswer, Problem.NoName, Problem.BlankAddress)) throw e
            lookAtBoots(context, vpn)
            return
        }
        if (looked != null && looked.down.none { it.control }) tellBack(context)
        if (looked?.down.orEmpty().any { it.goesOn(System.currentTimeMillis() / 1000) }) soon(context) else context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("soon", 0).apply()
        // kept before the look ends: the phone may stop Kiwi right after, and the control node counts it as told
        looked?.next?.let { next -> runCatching { runBlocking { vpn?.learnNext(next) } } }
        looked?.alerts?.let { tellAlerts(context, it) }
        looked?.joining?.let { tellJoining(context, it) }
        looked?.restarted?.let { tellRestarted(context, it) }
        val waiting = looked?.waiting
        if (waiting == null) {
            // withdrawn (the controller removed or the store rekeyed): the next login asks for a new one
            forget(context)
            return
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val notes = context.getSystemService(NotificationManager::class.java) ?: return
        if (!mayTell(notes)) return
        val (news, told) = Watch.news(waiting, prefs.getStringSet("told", emptySet()).orEmpty())
        prefs.edit().putStringSet("told", told).apply()
        val names = waiting.map { it.who }.toSet()
        notes.activeNotifications.filter { it.tag?.startsWith(TAG) == true && it.tag.removePrefix(TAG) !in names }
            .forEach { notes.cancel(it.tag, it.id) }
        if (news.isEmpty()) return
        news.forEach { tell(context, notes, it.name, wait = it) }
    }

    /**
     * The control node says nothing: it may be the one that waits, and nobody can tell. The kit's boot systems are asked
     * themselves, on this Wi-Fi or through a master, whether they wait with the key on record; nothing is sent to them.
     */
    private fun lookAtBoots(context: Context, vpn: KiwiVpn?) {
        if (inFront) return
        val machines = BootPlaces(context.filesDir).read()
        if (machines.isEmpty()) return
        val boot = BootLook(context) { vpn?.sourceTo(it) }
        val lan = boot.lan()
        val shown = java.util.concurrent.ConcurrentHashMap<String, Shows>()
        machines.map { m -> Thread { runCatching { shown[m.name] = boot.showsOf(m, lan) } }.apply { start() } }.let { all ->
            // so long for all of them together
            val until = System.nanoTime() + LOOK_FOR_MS * 1_000_000
            all.forEach { t -> ((until - System.nanoTime()) / 1_000_000).let { if (it > 0) t.join(it) } }
        }
        val waiting = shown.filterValues { it == Shows.Waits }.keys.toList()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val notes = context.getSystemService(NotificationManager::class.java) ?: return
        if (mayTell(notes)) {
            val (news, told) = Watch.newsByItself(waiting, prefs.getStringSet("told", emptySet()).orEmpty())
            prefs.edit().putStringSet("told", told).apply()
            news.forEach { tell(context, notes, it) }
            lookAtDials(context, boot, notes)
        }
        // it may still be on its way down, or up to where it waits
        if (waiting.isEmpty()) soon(context)
    }

    /**
     * The control node says nothing, and a machine may wait behind an address no master knows: the master the VPN goes
     * through is asked, with this phone's key for the boot systems. Each that a person may allow is told of once.
     */
    private fun lookAtDials(context: Context, boot: BootLook, notes: NotificationManager) {
        val allow = BootPlaces(context.filesDir).allow() ?: return
        val dials = runCatching { KitStore(context.filesDir).kept()?.let { boot.loginAt(allow, it) }?.dials() }.getOrNull() ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val before = prefs.getStringSet("dialed", emptySet()).orEmpty()
        val now = dials.addresses.filter { it.may }
        prefs.edit().putStringSet("dialed", now.map { "${it.machine}@${it.address}" }.toSet()).apply()
        now.filter { "${it.machine}@${it.address}" !in before }.distinctBy { it.machine }.forEach { tell(context, notes, it.machine, newAddress = true) }
    }

    /**
     * Emergencies and what is odd, one note each, its words changed quietly where the control node's change; an emergency
     * that is taken or over takes its note with it. More than [ODD_AT_ONCE] odd ones at once are one note.
     */
    private fun tellAlerts(context: Context, now: List<Alert>) {
        if (context.getSystemService(NotificationManager::class.java)?.let(::mayTell) != true) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val before = prefs.getString("alerts", null)?.let { kept ->
            runCatching { org.json.JSONObject(kept).let { j -> j.keys().asSequence().associateWith { k -> j.getString(k) } } }.getOrNull()
        }
        val news = AlertNews.of(now, before)
        prefs.edit().putString("alerts", org.json.JSONObject(news.told as Map<*, *>).toString()).apply()
        val notes = context.getSystemService(NotificationManager::class.java) ?: return
        val there = notes.activeNotifications.mapNotNull { it.tag }.toSet()
        news.gone.filter { it.startsWith("e ") }.forEach { notes.cancel(it, 1) }
        val (urgent, odd) = news.tell.partition { it.emergency }
        urgent.forEach { show(context, notes, it.id, it.text, emergency = true) }
        if (odd.size > ODD_AT_ONCE) {
            show(context, notes, "o", context.resources.getQuantityString(R.plurals.odd_many, odd.size, odd.size), emergency = false)
        } else {
            odd.forEach { show(context, notes, it.id, it.text, emergency = false, link = it.resetLink) }
        }
        // only a note still there: one that was put away is not brought back for a word
        news.change.filter { it.id in there }.forEach { show(context, notes, it.id, it.text, it.emergency, it.resetLink) }
    }

    /**
     * New controllers that wait for a yes (kiwi-server 953): a person is needed within fifteen minutes, so each is a note
     * of its own; one answered or run out takes its note with it. The tap opens Kiwi, which asks once it is open.
     */
    private fun tellJoining(context: Context, now: List<JoinWait>) {
        val notes = context.getSystemService(NotificationManager::class.java) ?: return
        if (!mayTell(notes)) return
        val keys = now.map { JOIN + it.key }.toSet()
        notes.activeNotifications.filter { it.tag?.startsWith(JOIN) == true && it.tag !in keys }.forEach { notes.cancel(it.tag, it.id) }
        val there = notes.activeNotifications.mapNotNull { it.tag }.toSet()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val told = prefs.getStringSet("joining", emptySet()).orEmpty()
        prefs.edit().putStringSet("joining", keys).apply()
        now.filter { JOIN + it.key !in told && JOIN + it.key !in there }.forEach { ask ->
            val title = context.getString(R.string.join_asks, ask.name)
            notes.createNotificationChannel(NotificationChannel(CHANNEL_JOIN, context.getString(R.string.join_channel), NotificationManager.IMPORTANCE_HIGH))
            val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val tap = PendingIntent.getActivity(context, 3, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val note = Notification.Builder(context, CHANNEL_JOIN)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title)
                .setContentText(context.getString(R.string.join_note_text))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_STATUS)
                .build()
            runCatching { notes.notify(JOIN + ask.key, 1, note) }
        }
    }

    /**
     * Machines back from a restart nobody planned that unlocked themselves (kiwi-server 2.439): nobody is needed, so only
     * with More notifications on, in that channel, one note per restart. The tap opens the machine.
     */
    private fun tellRestarted(context: Context, now: List<Restart>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val (news, told) = Watch.restartNews(now, prefs.getStringSet("restarted", emptySet()).orEmpty())
        val notes = context.getSystemService(NotificationManager::class.java) ?: return
        if (!mayTell(notes)) return
        prefs.edit().putStringSet("restarted", told).apply()
        if (inFront || !more(context)) return
        notes.createNotificationChannel(NotificationChannel(CHANNEL_MORE, context.getString(R.string.notes_more), NotificationManager.IMPORTANCE_DEFAULT))
        news.take(ODD_AT_ONCE).forEach { r ->
            val open = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.OPEN, MainActivity.OPEN_MACHINE)
                .putExtra(MainActivity.MACHINE, r.host)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val tap = PendingIntent.getActivity(context, ("r" + r.host).hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val how = when (r.how) {
                "tang" -> R.string.restart_by_tang
                "tpm" -> R.string.restart_by_tpm
                else -> R.string.restart_by_itself
            }
            val note = Notification.Builder(context, CHANNEL_MORE).setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(context.getString(R.string.restart_title, r.host))
                .setContentText(context.getString(how))
                .setContentIntent(tap).setAutoCancel(true).setCategory(Notification.CATEGORY_STATUS).build()
            runCatching { notes.notify(RESTART + r.host, 1, note) }
        }
    }

    /**
     * Whether Android lets Kiwi show notifications at all. Where it does not, nothing counts as told: allowed later, what
     * still waits is told then. (A channel the owner turned off is their answer: it counts.)
     */
    private fun mayTell(notes: NotificationManager): Boolean = notes.areNotificationsEnabled()

    private fun show(context: Context, notes: NotificationManager, tag: String, text: String, emergency: Boolean, link: Boolean = false) {
        val channel = if (emergency) CHANNEL_EMERGENCY else CHANNEL_ODD
        val title = context.getString(if (emergency) R.string.alert_emergency else R.string.alert_odd)
        notes.createNotificationChannel(NotificationChannel(channel, title, if (emergency) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // an emergency stands on Home with Acknowledge, a reset link for this person too; what is odd in the audit log
        if (!emergency && !link) open.putExtra(MainActivity.OPEN, MainActivity.OPEN_LOG)
        val tap = PendingIntent.getActivity(context, if (emergency || link) 1 else 2, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(if (link) context.getString(R.string.account_link) else title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { notes.notify(tag, 1, note) }
    }

    private fun tell(context: Context, notes: NotificationManager, name: String, newAddress: Boolean = false, wait: io.github.derlocke_ng.kiwi.core.Wait? = null) {
        notes.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.watch_channel), NotificationManager.IMPORTANCE_HIGH))
        val who = wait?.who ?: name
        val open = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.OPEN, if (wait?.pc == true) MainActivity.OPEN_DESKTOP else MainActivity.OPEN_MACHINE)
            .putExtra(MainActivity.MACHINE, name)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, who.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(if (newAddress) R.string.dials_asks else R.string.watch_title, name))
            .setContentText(context.getString(if (newAddress) R.string.dials_note else if (wait?.away == true) R.string.watch_away else R.string.watch_text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .build()
        runCatching { notes.notify(TAG + who, 1, note) }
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
    private const val SOON_TIMES = 10
    private const val CHANNEL_MORE = "more"
    private const val CHANNEL_EMERGENCY = "emergencies"
    private const val CHANNEL_ODD = "odd"
    private const val CHANNEL_JOIN = "joining"
    private const val JOIN = "j "
    private const val RESTART = "r "
    private const val ODD_AT_ONCE = 3
    private const val NOTES = "notifications"
    private const val BACK = "back"
    private const val LOOK_FOR_MS = 40_000L
}

/** The look, run by the phone's job scheduler. */
class WatchJob : JobService() {
    private val looks = java.util.concurrent.ConcurrentHashMap<Int, Thread>()

    override fun onStartJob(params: JobParameters): Boolean {
        val look = Thread {
            // no answer (away from every network, the control node restarting): the next look asks again
            runCatching { Watcher.look(applicationContext) }
            looks.remove(params.jobId, Thread.currentThread())
            jobFinished(params, false)
        }
        looks[params.jobId] = look
        look.start()
        return true
    }

    /** The phone wants it to end now: what it waits for is given up. The next look comes by itself. */
    override fun onStopJob(params: JobParameters): Boolean {
        looks.remove(params.jobId)?.interrupt()
        return false
    }
}

/** The watch token and the control node it is for, sealed by a Keystore key no lock guards (it reads only who waits). */
private class WatchStore(context: Context) {
    private val file = File(context.filesDir, "watch.bin")
    private val sealer = Watcher.sealer()

    /** Null where there is none, or it cannot be read: the next login asks for another. */
    fun read(): Pair<String, String>? = runCatching {
        if (!file.isFile) return null
        val text = sealer.open(file.readBytes()).decodeToString()
        text.substringBefore('\n') to text.substringAfter('\n')
    }.getOrNull()

    fun write(url: String, token: String) = file.replaceWith(sealer.seal("$url\n$token".toByteArray()))

    fun forget() {
        file.delete()
        sealer.forget()
    }
}
