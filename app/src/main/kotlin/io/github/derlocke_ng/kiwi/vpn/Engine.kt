package io.github.derlocke_ng.kiwi.vpn

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.system.OsConstants
import com.wireguard.android.backend.BackendException
import com.wireguard.android.backend.BackendException.Reason
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.util.SharedLibraryLoader
import com.wireguard.config.Config
import io.github.derlocke_ng.kiwi.core.PeerStats
import io.github.derlocke_ng.kiwi.core.Wire
import io.github.derlocke_ng.kiwi.core.WireStats
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The phone's tunnel: wireguard-go, the WireGuard library's own, behind Android's VPN. It does what the library's
 * `GoBackend` does (Apache 2.0, WireGuard LLC), but for one thing: that one takes a tunnel down before it starts it
 * with another config, and whatever the phone sends in between goes out beside the VPN (the owner, 18 Dec 2026).
 * Here the new tunnel is there first, Android hands over to it, then the old one goes. Where the new one cannot be
 * started, the old one stays.
 *
 * Not quite without a gap: Android takes the old interface out of its network some milliseconds before the new one's
 * routes are set (emulator, Android 16, 18 Dec 2026, 50 packets a second: one to four in six handovers, where the
 * library's way let out six in one; started twice in a row, its service could end on its way down and take the new
 * tunnel with it: the VPN stayed off). Having it make a second network instead (it does when the apps left out change) was far
 * worse. Only Android's "Block connections without VPN" holds those back.
 *
 * Where nothing changes that Android sees (its addresses, name servers and routes: the move to another master with one
 * address for the phone, a master's new key), the interface stays and only the tunnel behind it is a new one ([again]).
 * Android ends every connection of an interface it replaces, even where the new one has the same address (netd,
 * "Destroyed 5 sockets", emulator, Android 16, 22 Dec 2026); so they live on, and nothing gets past.
 */
/** What [KiwiVpn] asks of the tunnel: [Engine] on a phone, another in a test. */
interface Tunnels {
    /** Whether the handshakes still wait for the first thing sent (no keepalive set). */
    val unasked: Boolean
    fun up(text: String)
    fun down()
    fun stats(): Map<String, PeerStats>
    fun blocks(): Boolean?
    fun alwaysOn(): Boolean?
    fun dialled(host: String): String?
    fun moved(host: String, address: String): Boolean
    fun anew(): Boolean
}

class Engine(private val app: Context, private val onChange: (up: Boolean) -> Unit) : Tunnels {
    private var handle = NONE

    /** Android's interface of the tunnel up now, held here too: it is there until this is closed. */
    private var tun: ParcelFileDescriptor? = null

    /** The tunnel up now has no keepalives ([held]): whoever watches it asks each master now and then. */
    @Volatile
    override var unasked = false
        private set

    /** What Android was told of it ([shape]). */
    private var told = ""

    /** The config up now, as it was asked for: asked for again, nothing happens. */
    private var now = ""

    /** The service the tunnel up now was made with. */
    private var serving: Service? = null

    private val start = ServiceStart(app, Intent(app, Service::class.java))

    /**
     * Where each master's name led the last time: asked again for a tunnel that starts from nothing, or by [moved]. Empty:
     * not found when it started (a phone just started, without its network yet); that master waits for [moved].
     */
    private val known = mutableMapOf<String, String>()

    init {
        SharedLibraryLoader.loadSharedLibrary(app, "wg-go")
    }

    /**
     * The tunnel as [text] says (wg-quick's form), in place of one that is up.
     * At home the only peer is a node (`Wire.athome`), and what Android is told must not change with it. Blocks.
     */
    @Synchronized
    override fun up(text: String) {
        if (handle != NONE && text == now && running.getNow(null) === serving) return
        if (VpnService.prepare(app) != null) throw BackendException(Reason.VPN_NOT_AUTHORIZED)
        val service = service()
        val config = resolved(text, fresh = handle == NONE)
        val go = config.toWgUserspaceString()
        val seen = shape(config)
        if (handle != NONE && tun != null && seen == told && running.getNow(null) === serving && again(go, config)) {
            now = text
            return
        }
        val old = handle
        val oldTun = tun
        val before = if (old == NONE) emptySet() else interfaces()
        // in place of a tunnel that is up: no keepalive, as in [again]; its first handshake would run into the old
        // one before its socket is let past the VPN, and the next comes 5 s later (a join's switch, 26 Dec 2026)
        val quiet = old != NONE
        val mine = service.builder(config).establish() ?: throw BackendException(Reason.TUN_CREATION_ERROR)
        val made = Native.turnOn(NAME, mine.dup().detachFd(), if (quiet) held(go) else go)
        if (made < 0) {
            // Android's side already is the new one, with nobody behind it: the old one cannot be had back
            if (old != NONE) Native.turnOff(old)
            mine.close()
            oldTun?.close()
            tun = null
            handle = NONE
            serving = null
            onChange(false)
            throw BackendException(Reason.GO_ACTIVATION_ERROR_CODE, made)
        }
        handle = made
        tun = mine
        unasked = quiet
        told = seen
        now = text
        serving = service
        service.owner = this
        service.protect(Native.socketV4(made))
        service.protect(Native.socketV6(made))
        start.carried()
        onChange(true)
        if (old != NONE) {
            handedOver(before)
            Native.turnOff(old)
        }
        oldTun?.close()
    }

    /**
     * Another tunnel behind the interface that is there; for some milliseconds both read from it. False where the new
     * one cannot be started: the way with a new interface is left.
     *
     * wireguard-go shakes hands the moment it is up where a keepalive is set, before its socket is let past the VPN
     * ([VpnService.protect]). That first word is lost, with a full tunnel (it runs into the tunnel itself, whichever
     * master it is for) and with a split one, and the next comes five seconds later (emulator, 22 Dec 2026). So no
     * master has a keepalive here ([held], [unasked]): a handshake comes with the first thing sent, and the old tunnel
     * reads what is sent until the socket is let through. In the millisecond between, with much sent, it can still be
     * lost: where no answer comes at once, once more ([SOON]).
     */
    private fun again(go: String, config: Config): Boolean {
        val quiet = held(go)
        val asked = config.`interface`.dnsServers.firstOrNull()
        val out = asked?.let { leads(config, it) }
        for (wait in SOON) {
            if (!behind(quiet)) return false
            if (asked == null || Ping.answers(asked.hostAddress!!, wait) || stats()[out]?.heard != null) return true
        }
        return behind(quiet)
    }

    /** One start of a tunnel behind the interface that is there, with the settings [go]. */
    private fun behind(go: String): Boolean {
        val service = serving ?: return false
        val end = tun?.dup() ?: return false
        val old = handle
        val made = Native.turnOn(NAME, end.detachFd(), go)
        if (made < 0) return false
        service.protect(Native.socketV4(made))
        service.protect(Native.socketV6(made))
        handle = made
        unasked = true
        Native.turnOff(old)
        onChange(true)
        return true
    }

    /** The VPN's interfaces as Android routes to them now. */
    private fun interfaces(): Set<String> {
        val networks = app.getSystemService(ConnectivityManager::class.java) ?: return emptySet()
        @Suppress("DEPRECATION")
        return networks.allNetworks.filter { networks.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
            .mapNotNull { networks.getLinkProperties(it)?.interfaceName }.toSet()
    }

    /**
     * Until Android leads everything into the new interface and none into those of [before]. It does so a moment
     * after it gave the new one out, and an interface that goes earlier lets out what is still led to it.
     */
    private fun handedOver(before: Set<String>) {
        val end = SystemClock.elapsedRealtime() + HANDOVER_MS
        while (SystemClock.elapsedRealtime() < end) {
            val now = interfaces()
            if (now.isNotEmpty() && now.none { it in before }) break
            Thread.sleep(20)
        }
        Thread.sleep(SETTLE_MS)
    }

    /** The tunnel gone, where there is one. */
    @Synchronized
    override fun down() {
        if (handle == NONE) return
        Native.turnOff(handle)
        tun?.close()
        tun = null
        handle = NONE
        // a tunnel started right after gets a service that stays, not this one on its way out
        serving?.let { leaves(it); it.stopSelf() }
        start.letGo()
        serving = null
        onChange(false)
    }

    /** What passed so far, by each master's public key; empty while it is down. */
    @Synchronized
    override fun stats(): Map<String, PeerStats> = if (handle == NONE) emptyMap() else WireStats.parse(Native.config(handle).orEmpty())

    /** Whether the phone blocks every connection without a VPN; null while there is no tunnel to ask with, or before Android 10. */
    override fun blocks(): Boolean? = if (Build.VERSION.SDK_INT >= 29) running.getNow(null)?.isLockdownEnabled else null

    /** Whether Android starts and holds the VPN by itself (Always-on); null as [blocks]. */
    override fun alwaysOn(): Boolean? = if (Build.VERSION.SDK_INT >= 29) running.getNow(null)?.isAlwaysOn else null

    /** Android ended the service: another app's VPN, or the owner in the phone's settings. */
    @Synchronized
    private fun ended(service: Service) {
        if (handle == NONE || serving !== service) return
        Native.turnOff(handle)
        tun?.close()
        tun = null
        handle = NONE
        serving = null
        onChange(false)
    }

    /** The address the tunnel up now dials for the master named [host] (lower case); null where it dials none by that name. */
    @Synchronized
    override fun dialled(host: String): String? = known.entries.firstOrNull { it.key.lowercase().trimEnd('.') == host }?.value.takeIf { handle != NONE }

    /**
     * The master named [host] is at [address] now (`Follow`): the tunnel up now goes there, behind the interface that is there
     * where it can, so Android ends no connection. False where no tunnel is up or nothing changed. Blocks.
     */
    @Synchronized
    override fun moved(host: String, address: String): Boolean {
        val key = known.keys.firstOrNull { it.lowercase().trimEnd('.') == host } ?: return false
        if (handle == NONE || known[key] == address) return false
        known[key] = address
        val text = now
        // the same config asked for again: up() would leave it as it is
        now = ""
        up(text)
        return true
    }

    /**
     * The same tunnel once more behind the interface that is there, which shakes hands at once: wireguard-go has no way to ask
     * a running one for that. The old one goes only when the new one is up. False where it cannot, and all stays. Blocks.
     */
    @Synchronized
    override fun anew(): Boolean {
        if (handle == NONE || tun == null || running.getNow(null) !== serving) return false
        val config = resolved(now, fresh = false)
        return shape(config) == told && again(config.toWgUserspaceString(), config)
    }

    private fun service(): Service {
        if (!running.isDone) start.begin()
        return try {
            running.get(2, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            throw BackendException(Reason.UNABLE_TO_START_VPN).apply { initCause(e) }
        }
    }

    /**
     * The config with each master's name as an address. While a tunnel is up, names are asked through it, perhaps of
     * a master that is gone: the address a name had is used then, and only a name not known yet is asked for. A name not
     * found leaves its master without an address: the tunnel comes up all the same, and `Follow` finds it later.
     */
    private fun resolved(text: String, fresh: Boolean): Config {
        fun hostOf(line: String) = line.substringAfter("Endpoint = ", "").substringBeforeLast(':').takeIf { it.isNotEmpty() && !it.startsWith("[") }
        val asked = text.lines().mapNotNull(::hostOf).filter { fresh || it !in known }.toSet()
        known += found(asked, NAMES_MS) { java.net.InetAddress.getAllByName(it).toList() }
        val lines = text.lines().map { line ->
            val at = known[hostOf(line) ?: return@map line].orEmpty()
            if (at.isEmpty()) "" else "Endpoint = $at:${line.substringAfterLast(':')}"
        }
        return Config.parse(lines.joinToString("\n").byteInputStream())
    }

    /** Android's side of the VPN; the system starts it by itself where the owner set Always-on. */
    class Service : VpnService() {
        internal var owner: Engine? = null

        override fun onCreate() {
            super.onCreate()
            running.complete(this)
        }

        override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
            running.complete(this)
            // not started by Kiwi itself: always-on, or the system after it had ended Kiwi
            if (intent?.component?.packageName != packageName || intent.action == SERVICE_INTERFACE) alwaysOn?.invoke()
            return super.onStartCommand(intent, flags, startId)
        }

        override fun onRevoke() {
            // (bound to still, stopSelf alone would not end it)
            owner?.start?.letGo()
            super.onRevoke()
        }

        override fun onDestroy() {
            leaves(this)
            // not on the app's main thread: a tunnel being started may hold the engine for some seconds
            owner?.let { o -> Thread { o.ended(this) }.start() }
            super.onDestroy()
        }

        internal fun builder(config: Config): Builder = Builder().apply {
            val own = config.`interface`
            setSession(NAME)
            own.addresses.forEach { addAddress(it.address, it.mask) }
            own.dnsServers.forEach { addDnsServer(it.hostAddress!!) }
            own.dnsSearchDomains.forEach { addSearchDomain(it) }
            val routes = routes(config).map { com.wireguard.config.InetNetwork.parse(it) }
            routes.forEach { addRoute(it.address, it.mask) }
            // a family the tunnel has no address in goes its own way, unless everything is to go through the tunnel
            if (goesBeside(routes(config))) {
                allowFamily(OsConstants.AF_INET)
                allowFamily(OsConstants.AF_INET6)
            }
            setMtu(own.mtu.orElse(1280))
            if (Build.VERSION.SDK_INT >= 29) setMetered(false)
            setUnderlyingNetworks(null)
            setBlocking(true)
        }
    }

    /**
     * wireguard-go's functions: the library keeps them to `GoBackend`, whose name is in their native names, so they
     * are called as its own. `EngineTest` says so when a new version of the library has others.
     */
    internal object Native {
        private fun method(name: String, vararg types: Class<*>) =
            GoBackend::class.java.getDeclaredMethod(name, *types).apply { isAccessible = true }

        private val int = Int::class.javaPrimitiveType!!
        private val on = method("wgTurnOn", String::class.java, int, String::class.java)
        private val off = method("wgTurnOff", int)
        private val v4 = method("wgGetSocketV4", int)
        private val v6 = method("wgGetSocketV6", int)
        private val config = method("wgGetConfig", int)

        private fun call(m: java.lang.reflect.Method, vararg args: Any): Any? = try {
            m.invoke(null, *args)
        } catch (e: InvocationTargetException) {
            throw e.targetException
        }

        fun turnOn(name: String, tun: Int, settings: String): Int = call(on, name, tun, settings) as Int
        fun turnOff(handle: Int) {
            call(off, handle)
        }
        fun socketV4(handle: Int): Int = call(v4, handle) as Int
        fun socketV6(handle: Int): Int = call(v6, handle) as Int
        fun config(handle: Int): String? = call(config, handle) as String?
    }

    companion object {
        private const val NONE = -1
        private const val NAME = "kiwi"

        /** How long the masters' names are looked for before a tunnel starts, all of them together. */
        private const val NAMES_MS = 10_000L

        /**
         * The address of each of [hosts], IPv4 first as the library takes it, "" where none was found within [ms]: all asked
         * at once, each again every second (a phone that just got its network). By the clock, not by tries: with a silent
         * name server one try takes many seconds, and a phone just started was 72 s without its VPN though the other
         * master was there (Android 16, 27 Dec 2026).
         */
        internal fun found(hosts: Set<String>, ms: Long, ask: (String) -> List<java.net.InetAddress>): Map<String, String> {
            val end = System.nanoTime() + ms * 1_000_000
            fun left() = ((end - System.nanoTime()) / 1_000_000).coerceAtLeast(0)
            val answers = hosts.associateWith { host ->
                FutureTask {
                    var at = ""
                    while (at.isEmpty() && left() > 0) {
                        val all = runCatching { ask(host) }.getOrDefault(emptyList())
                        val one = all.minByOrNull { if (it is java.net.Inet4Address) 0 else 1 }
                        at = if (one == null || one is java.net.Inet4Address) one?.hostAddress.orEmpty() else "[${one.hostAddress}]"
                        if (at.isEmpty()) Thread.sleep(minOf(1000L, left()))
                    }
                    at
                }.also { Thread(it, "kiwi-names").apply { isDaemon = true }.start() }
            }
            return answers.mapValues { (_, a) -> try { a.get(left(), TimeUnit.MILLISECONDS) } catch (e: TimeoutException) { "" } }
        }

        /** All that Android is told of a tunnel ([Service.builder]), whatever the order of the routes. */
        internal fun shape(config: Config): String {
            val own = config.`interface`
            return listOf(own.addresses, own.dnsServers.map { it.hostAddress }, own.dnsSearchDomains, own.mtu, routes(config)).joinToString("|")
        }

        /** Whether a family without a route in the tunnel goes beside it: with a split tunnel only. */
        internal fun goesBeside(routes: List<String>): Boolean = routes.none { it.endsWith("/0") }

        /** What leads into the interface. A range inside another one says nothing more: which peer has it is WireGuard's. */
        internal fun routes(config: Config): List<String> = Wire.outer(config.peers.flatMap { it.allowedIps }.map { it.toString() })

        /** wireguard-go's settings [go] without keepalives. */
        internal fun held(go: String): String =
            go.lines().filterNot { it.startsWith("persistent_keepalive_interval=") }.joinToString("\n")

        /** The public key of the master [address] is reached through: the narrowest range that holds it. */
        internal fun leads(config: Config, address: java.net.InetAddress): String? {
            val a = address.address
            fun holds(range: com.wireguard.config.InetNetwork): Boolean {
                val b = range.address.address
                return a.size == b.size && (0 until range.mask).all { n -> (a[n / 8].toInt() xor b[n / 8].toInt()) shr (7 - n % 8) and 1 == 0 }
            }
            return config.peers.flatMap { p -> p.allowedIps.filter(::holds).map { it.mask to p.publicKey.toBase64() } }.maxByOrNull { it.first }?.second
        }

        /** How long a new tunnel's first answer is waited for before it is started once more, in milliseconds. */
        private val SOON = listOf(400, 800)

        /** The longest a handover is waited for, and a moment after it. */
        private const val HANDOVER_MS = 3_000L
        private const val SETTLE_MS = 200L

        /** The service while it runs. */
        @Volatile
        private var running = CompletableFuture<Service>()

        /** [service] is no more the one to use; another that came meanwhile stays. */
        @Synchronized
        private fun leaves(service: Service) {
            if (running.getNow(null) === service) running = CompletableFuture()
        }

        /** What to do when the system starts the VPN by itself. */
        @Volatile
        var alwaysOn: (() -> Unit)? = null
    }
}
