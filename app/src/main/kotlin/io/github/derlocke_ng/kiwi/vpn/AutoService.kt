package io.github.derlocke_ng.kiwi.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import io.github.derlocke_ng.kiwi.KiwiApplication
import io.github.derlocke_ng.kiwi.MainActivity
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.Site
import io.github.derlocke_ng.kiwi.core.Where
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The VPN on by itself: watches the networks the phone is on and tells the VPN where it is
 * (core's ByItself decides what that means). It runs while the owner has "On by itself" set,
 * with the VPN off as well: at home nothing else of the app is alive to notice the phone
 * leaving. That is why it is a foreground service with a note of its own.
 */
class AutoService : Service() {
    /** Where Auto-connect stands: watching the networks, on its way, or refused by the phone. */
    enum class State { Off, Starting, Watching, Refused }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nets = HashMap<Network, NetworkCapabilities>()
    private var looking: Job? = null

    /** The last Wi-Fi asked whether it is a site, what it said, and when: asked again only when it changed or after a while. */
    private var asked: Triple<String, Boolean, Long>? = null

    private val watch = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            scope.launch { nets[network] = capabilities; look() }
        }

        override fun onLinkPropertiesChanged(network: Network, link: LinkProperties) {
            scope.launch { look() }
        }

        override fun onLost(network: Network) {
            scope.launch { nets.remove(network); look() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // not allowed at this moment (started from the background), or no way to watch the networks: stopped, and said
        // on the VPN's screen; the next time Kiwi is opened starts it again ([KiwiVpn.inSight])
        val watching = runCatching {
            inFront()
            // every network that is not a VPN: the phone's own way out, whatever the tunnel does
            getSystemService(ConnectivityManager::class.java)!!
                .registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), watch)
        }
        if (watching.isSuccess) {
            stands(State.Watching)
        } else {
            registered = false
            stands(State.Refused)
            stopSelf()
        }
    }

    /** Whether the networks are watched by this one, to be let go of. */
    private var registered = true

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        if (registered) runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(watch) }
        if (state == State.Watching) stands(State.Off)
        scope.cancel()
        super.onDestroy()
    }

    private fun inFront() {
        val notes = getSystemService(NotificationManager::class.java)
        notes?.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.vpn_auto), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.vpn_auto))
            .setContentText(getString(R.string.vpn_auto_note))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTE, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTE, note)
        }
    }

    /** A moment after the last change (networks come and go in bursts): where is the phone now? */
    private fun look(after: Long = SETTLE_MS) {
        looking?.cancel()
        looking = scope.launch {
            delay(after)
            val vpn = (application as? KiwiApplication)?.vpn ?: return@launch
            val snapshot = HashMap(nets)
            val where = withContext(Dispatchers.IO) { where(snapshot, vpn) }
            vpn.at(where)
            // a site whose machine did not answer just now is asked again
            if (where == Where.Elsewhere) {
                delay(AGAIN_MS)
                look(0)
            }
        }
    }

    private fun where(nets: Map<Network, NetworkCapabilities>, vpn: KiwiVpn): Where {
        fun has(transport: Int) = nets.entries.firstOrNull { it.value.hasTransport(transport) }?.key
        val wifi = has(NetworkCapabilities.TRANSPORT_WIFI) ?: has(NetworkCapabilities.TRANSPORT_ETHERNET)
            ?: return if (has(NetworkCapabilities.TRANSPORT_CELLULAR) != null) Where.Mobile else Where.Nowhere
        // a Wi-Fi that wants its own page answered first has no Internet yet: the VPN stays as it is until it has
        if (nets[wifi]?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true) return Where.Nowhere
        val home = vpn.home ?: return Where.Elsewhere
        val link = getSystemService(ConnectivityManager::class.java)?.getLinkProperties(wifi) ?: return Where.Elsewhere
        val servers = link.dnsServers
        val gateways = link.routes.filter { it.isDefaultRoute }.mapNotNull { it.gateway }.filterNot { it.isAnyLocalAddress }
        val key = "${wifi.networkHandle} $servers $gateways ${home.name}"
        val now = System.currentTimeMillis()
        asked?.let { (which, site, at) -> if (which == key && (site || now - at < AGAIN_MS)) return if (site) Where.Site else Where.Elsewhere }
        // every question over that Wi-Fi itself, not through the VPN it is about
        val site = runCatching {
            Site.isHere(home, servers, gateways, socket = { wifi.socketFactory.createSocket() }, bind = { wifi.bindSocket(it) })
        }.getOrDefault(false)
        asked = Triple(key, site, now)
        return if (site) Where.Site else Where.Elsewhere
    }

    companion object {
        private const val CHANNEL = "vpn-by-itself"
        private const val NOTE = 1
        private const val SETTLE_MS = 2_000L
        private const val AGAIN_MS = 5 * 60_000L

        @Volatile
        var state: State = State.Off
            private set

        /** Told of every change of [state] (the VPN shows it). */
        @Volatile
        var told: () -> Unit = {}

        private fun stands(now: State) {
            if (state == now) return
            state = now
            told()
        }

        fun start(context: Context) {
            if (state == State.Watching) return
            // from the background the phone may say no: said, and the next time Kiwi is opened starts it
            stands(if (runCatching { context.startForegroundService(Intent(context, AutoService::class.java)) }.isSuccess) State.Starting else State.Refused)
        }

        fun stop(context: Context) {
            stands(State.Off)
            runCatching { context.stopService(Intent(context, AutoService::class.java)) }
        }
    }
}

/** After the phone started: the app is woken, and its VPN comes back as it was left (KiwiVpn's start). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // after a start of the phone, and after an update of Kiwi (which ended its process and the tunnel)
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        // creating the app's process starts the VPN's part (KiwiApplication); the process is held until it did, as the
        // phone may end one that has nothing running the moment this returns
        val vpn = (context.applicationContext as? KiwiApplication)?.vpn ?: return
        val done = goAsync()
        Thread {
            // no fingerprint opens Kiwi after this until its password was given: what one opened goes from the phone now
            if (intent.action == Intent.ACTION_BOOT_COMPLETED) runCatching { io.github.derlocke_ng.kiwi.lock.phoneOf(context).restarted() }
            // a phone in a network looks after it, also where Kiwi ended before it had begun to
            runCatching { if (io.github.derlocke_ng.kiwi.lock.phoneOf(context).membership() != null) io.github.derlocke_ng.kiwi.unlock.Watcher.begin(context) }
            runCatching { kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(SETTLE_MS) { vpn.settled.await() } } }
            done.finish()
        }.start()
    }

    private companion object {
        /** Within Android's limit for a receiver in the background, a minute. */
        const val SETTLE_MS = 40_000L
    }
}
