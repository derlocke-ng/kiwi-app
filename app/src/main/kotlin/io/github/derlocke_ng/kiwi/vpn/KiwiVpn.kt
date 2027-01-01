package io.github.derlocke_ng.kiwi.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wireguard.android.backend.BackendException
import io.github.derlocke_ng.kiwi.core.Answers
import io.github.derlocke_ng.kiwi.core.AtHome
import io.github.derlocke_ng.kiwi.core.ControlApi
import io.github.derlocke_ng.kiwi.core.Follow
import io.github.derlocke_ng.kiwi.core.HomeNode
import io.github.derlocke_ng.kiwi.core.HomeSilence
import io.github.derlocke_ng.kiwi.core.HomeWays
import io.github.derlocke_ng.kiwi.core.Homing
import io.github.derlocke_ng.kiwi.core.Lookup
import io.github.derlocke_ng.kiwi.core.NearAsk
import io.github.derlocke_ng.kiwi.core.NearSaid
import io.github.derlocke_ng.kiwi.core.Ticket
import io.github.derlocke_ng.kiwi.core.Leaving
import io.github.derlocke_ng.kiwi.core.ByItself
import io.github.derlocke_ng.kiwi.core.Home
import io.github.derlocke_ng.kiwi.core.KiwiException
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.Through
import io.github.derlocke_ng.kiwi.core.VpnKept
import io.github.derlocke_ng.kiwi.core.Where
import io.github.derlocke_ng.kiwi.core.Wire
import io.github.derlocke_ng.kiwi.core.NextKey
import io.github.derlocke_ng.kiwi.core.OneAddress
import io.github.derlocke_ng.kiwi.core.Silence
import io.github.derlocke_ng.kiwi.core.WireKey
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** A master as the VPN's screen shows it: where it is, and when it was last heard of (ms since 1970). */
data class MasterSeen(val endpoint: String, val heard: Long? = null, val name: String = "") {
    /** Its machine's name where the control node says it, else the address the phone dials. */
    val called: String get() = name.ifEmpty { endpoint.substringBeforeLast(':') }
}

/** What the screens show of the phone's VPN. */
data class VpnSeen(
    /** Whether the phone has a place on the VPN at all, and under which device name. */
    val has: Boolean = false,
    val name: String = "",
    val on: Boolean = false,
    val busy: Boolean = false,
    val through: Through = Through.Network,
    val addresses: List<String> = emptyList(),
    val masters: List<MasterSeen> = emptyList(),
    /** The master everything leaves through. */
    val exit: Int = 0,
    /** On by itself, by where the phone is; and where that is, once it was looked at. */
    val auto: Boolean = false,
    val where: Where? = null,
    /** One is kept on the phone and cannot be read now ([KiwiVpn.unread]). */
    val unread: Boolean = false,
    /** On at a site as well, for as long as Kiwi is open ([KiwiVpn.hold]). */
    val held: Boolean = false,
    /** Auto-connect is set, and the phone did not let it start ([AutoService.State.Refused]). */
    val autoRefused: Boolean = false,
    /**
     * The phone blocks every connection without a VPN ("Block connections without VPN", on by
     * default on GrapheneOS): with Kiwi's VPN off or failing, the phone has no network at all.
     * Known once the tunnel was up (only a running VPN may ask), and remembered.
     */
    val blocks: Boolean = false,
    /** What the phone sends into the tunnel stays unanswered now, by every master. */
    val quiet: Boolean = false,
    /** The control node said that it has this device no more: no master will answer it again. */
    val removed: Boolean = false,
    /** At home: the site's gateway node, which carries the phone in place of the masters. */
    val atHome: MasterSeen? = null,
    /** A gateway node is known that carries the phone at its site: the VPN stays on there. */
    val hasHome: Boolean = false,
    val problem: Problem? = null,
    val detail: String? = null,
)

/**
 * The phone's VPN, carried by the app itself: WireGuard (wireguard-go, as the WireGuard app has
 * it) on one interface with an address in every master's range and every master as a peer. It
 * belongs to neither part of the app: it needs no controller and asks the control node nothing.
 * A config is handed in ([take]) by whoever got one, and it works on with the app locked.
 * What goes through the tunnel is the config's word, which is the control node's; the app only
 * moves "everything" to another master while the config's own is gone.
 */
class KiwiVpn(
    private val app: Context,
    private val store: VpnStore = VpnStore(File(app.filesDir, "vpn.bin")),
    /** The tunnel, told when it went up or down; [Engine] but in a test. */
    private val tunnels: (onChange: (up: Boolean) -> Unit) -> Tunnels = { Engine(app, it) },
) {
    private var shown: VpnSeen by mutableStateOf(VpnSeen())

    /** What the VPN's screen and the tile show. A change the tile shows refreshes it, where the shade is open. */
    var seen: VpnSeen
        get() = shown
        private set(value) {
            val tile = value.has != shown.has || value.on != shown.on || value.auto != shown.auto || value.busy != shown.busy
            shown = value
            if (tile) VpnTile.refresh(app)
        }

    /** Whether what is kept was read yet: before, "no config" is not known (the tile waits for it). */
    var loaded: Boolean by mutableStateOf(false)
        private set

    private val prefs = app.getSharedPreferences("vpn", Context.MODE_PRIVATE)
    private var blocks: Boolean = prefs.getBoolean("blocks", false)
    // what goes wrong in here is said on the VPN's screen; nothing of it stops the app
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, e -> seen = seen.copy(busy = false, problem = Problem.VpnFailed, detail = e.toString().take(300)) },
    )
    private val oneAtATime = Mutex()
    @Volatile
    private var kept: VpnKept? = null

    /**
     * What the tunnel up now was made from: [kept] but after a change that could not start, where the tunnel before
     * runs on. What is shown is this one then, with why the change waits ([failed]).
     */
    @Volatile
    private var applied: VpnKept? = null

    /** Why the last change could not start while the tunnel before runs on; gone once one fits. */
    @Volatile
    private var failed: KiwiException? = null

    /** What the tunnel runs with while it is up: [kept], or the one before where a change could not start. */
    private val running: VpnKept? get() = applied.takeIf { failed != null } ?: kept

    /** Whether the tunnel is up now, as the backend last said: the owner's wish ([VpnKept.on]) is not that. */
    @Volatile
    private var up = false
    private var watching: Job? = null

    /** Android held the VPN on by itself (Always-on) when the phone was last asked. */
    @Volatile
    private var always = false

    /**
     * Its owner turned Always-on off in the phone's settings, and Android takes the tunnel away with it. That is no wish
     * to be off (the switch here says that): it comes back, unless another app's VPN took over, which Always-on had
     * kept from happening (tried on the emulator, 22 Dec 2026: it stayed away until Kiwi or the phone started again).
     */
    private fun backFromAlwaysOn() {
        always = false
        scope.launch {
            delay(BACK_AFTER_MS)
            oneAtATime.withLock { }
            if (kept?.on == true && !up && !anotherVpn() && consent() == null) switch(true)
        }
    }

    /** Whether a VPN is up on the phone; asked while Kiwi's own is not. */
    private fun anotherVpn(): Boolean = runCatching {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == true }
    }.getOrDefault(true)

    private val engine by lazy {
        tunnels { now ->
            up = now
            if (!now && always) backFromAlwaysOn()
            if (now) VpnNote.up(app)
            scope.launch {
                // what is shown is the tunnel as it is (down when the phone took it away), not only the wish
                show()
                VpnTile.refresh(app)
                if (now) lookWhetherItBlocks()
            }
        }
    }

    /** The start after the app's process began is over: tried, or nothing to start (a receiver waits for it). */
    val settled = kotlinx.coroutines.CompletableDeferred<Unit>()

    init {
        AutoService.told = { scope.launch { seen = seen.copy(autoRefused = seen.auto && AutoService.state == AutoService.State.Refused) } }
        scope.launch(io.github.derlocke_ng.kiwi.AFTER_MADE) {
            oneAtATime.withLock {
                load()
                loaded = true
                VpnTile.refresh(app)
            }
            // the Keystore did not answer: asked again for some minutes, the VPN is not just gone
            for (wait in LOAD_AGAIN_MS) {
                if (!unread) break
                delay(wait)
                oneAtATime.withLock { if (store.unreadable) load() }
            }
            // the app was stopped with the VPN on: on again, where the owner once allowed it
            if (kept?.on == true) {
                if (consent() == null) change { it?.copy(on = true) } else notAllowed()
            }
            // on by itself: the service that watches the phone's networks takes it from there
            if (kept?.home != null) AutoService.start(app)
            settled.complete(Unit)
        }
    }

    /** Under the lock: what is kept, read and shown. */
    private suspend fun load() {
        kept = withContext(Dispatchers.IO) { store.read() }
        show()
        VpnTile.refresh(app)
    }

    /** A VPN is kept on the phone and could not be read so far: nothing takes its place. */
    val unread: Boolean get() = store.unreadable

    /** What the system wants to ask the owner before this app may be the phone's VPN, or null when it may. */
    fun consent(): Intent? = try {
        VpnService.prepare(app)
    } catch (e: Exception) {
        null
    }

    /** The system starts the VPN by itself (always-on, or after the app was stopped): bring it up. */
    fun alwaysOn() {
        scope.launch {
            // what is kept is read first (init holds the lock while it reads): at the app's start it is not yet
            oneAtATime.withLock { }
            // with Auto-connect too: Android may not let the service that watches the networks start from behind, and a phone
            // that Android wants on the VPN would have none. Where that service runs it goes on deciding ([at])
            if (kept != null) switch(true)
        }
    }

    /**
     * Take a config as the phone's place on the VPN, under the device's [name] and with the
     * [sum] the control node gave with it. What was there is replaced; a tunnel that was up
     * comes up again with the new config. Says whether it was a config.
     */
    fun take(config: String, name: String, sum: String = "", next: List<NextKey>? = null, one: OneAddress? = null, then: (taken: Boolean) -> Unit = {}) {
        scope.launch {
            removedName = null
            val taken = change {
                // the control node keeps no private key of a phone that made its own: this phone fills it in
                val full = mine(config, it)
                val wire = Wire.parse(full)
                // a new config keeps what the owner set: on or off, and on by itself; a master's key being rotated
                // (as the control node says it now, else as known) and one followed, where it still is one
                val rotating = next ?: it?.next.orEmpty()
                VpnKept(full, name = name, sum = sum, on = it?.on == true, home = it?.home, next = rotating, keys = Wire.keysFor(wire, rotating, it?.keys.orEmpty()), one = one ?: it?.one, domain = it?.domain.orEmpty())
            }
            // the key it was made with is in the config now
            if (taken) withContext(Dispatchers.IO) { runCatching { if (store.readPending()?.first == name) store.clearPending() } }
            then(taken)
        }
    }

    /**
     * [config] as the phone's place on the VPN under [name], on at once; says whether it is up.
     * For joining with a phone's one code: first its one-time place, then its own. The owner
     * allowed the app to be the phone's VPN before ([consent]).
     */
    suspend fun use(config: String, name: String, sum: String = "", next: List<NextKey> = emptyList(), one: OneAddress? = null, keepKey: Boolean = false): Boolean {
        removedName = null
        // on by itself only where it was for this same place: another network's sites are not this one's;
        // [one] at once, as the login's look would bring it, else the interface is made again a few seconds later
        val up = change {
            val full = mine(config, it)
            val keys = runCatching { Wire.keysFor(Wire.parse(full), next, emptyMap()) }.getOrDefault(emptyMap())
            VpnKept(full, name = name, sum = sum, on = true, home = it?.home?.takeIf { _ -> it.name == name }, next = next, keys = keys, one = one)
        }
        // [keepKey]: kept until a master answered it (a join's own key), else a place made with it could not be taken again
        if (up && !keepKey) withContext(Dispatchers.IO) { runCatching { if (store.readPending()?.first == name) store.clearPending() } }
        return up && seen.problem == null
    }

    /**
     * What is kept now: put back with [restore] where a join through a one-time place does not come through. Read
     * first where it was not yet; null with [unread]: there is one, and no one-time place may take its place.
     */
    suspend fun keptNow(): VpnKept? = withContext(Dispatchers.Main.immediate) {
        oneAtATime.withLock {
            if (store.unreadable) load()
            kept
        }
    }

    /**
     * Whether a master shook hands with the tunnel that runs within [ms]: a join's own key, which the masters take some
     * seconds after the control node made the place (its one-time place still works meanwhile).
     */
    suspend fun answeredWithin(ms: Long): Boolean = withContext(Dispatchers.IO) {
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) {
            if (runCatching { engine.stats().values.any { it.heard != null } }.getOrDefault(false)) return@withContext true
            kotlinx.coroutines.delay(250)
        }
        false
    }

    /** [previous] back as it was (the phone's own key in it), or the one-time place gone where one was taken. */
    suspend fun restore(previous: VpnKept?) {
        if (previous != null) {
            change { previous }
        } else if (oneAtATime.withLock { kept } != null) {
            // only what was written since goes: with nothing written, what rests there is not this join's
            drop()
        }
    }

    /** The device the control node said it has no more, until it is there again. */
    private var removedName: String? = null

    /** The control node has no device [name] any more. */
    fun removedThere(name: String) {
        if (name.isEmpty() || kept?.name != name) return
        removedName = name
        seen = seen.copy(removed = true)
    }

    /**
     * What the control node has for this device now. A config that changed there (what goes
     * through the VPN, a second master) is taken; one that did not leaves the tunnel alone.
     */
    fun follow(config: String, sum: String, next: List<NextKey> = emptyList(), one: OneAddress? = null) {
        val now = kept ?: return
        if (removedName != null) {
            removedName = null
            seen = seen.copy(removed = false)
        }
        val full = mine(config, now)
        // a master's key being rotated: both kept, ahead of its switch (the tunnel may be the only way to the
        // control node once it switched); a key followed stays only while that master is still rotated
        val keys = runCatching { Wire.keysFor(Wire.parse(full), next, now.keys) }.getOrDefault(emptyMap())
        if (now.sum == sum && now.config == full && now.next == next && now.keys == keys && now.one == one) return
        if (now.config == full) {
            scope.launch {
                // what is kept then, not now: a key changed by the watch meanwhile is not lost
                var refit = false
                change(refit = false) { k ->
                    k ?: return@change null
                    val fresh = Wire.keysFor(Wire.parse(k.config), next, k.keys)
                    refit = fresh != k.keys || one != k.one
                    k.copy(sum = sum, next = next, keys = fresh, one = one)
                }
                if (refit) change { it }
            }
        } else {
            take(config, now.name, sum, next, one)
        }
    }

    /**
     * The key to send for the device [name]: one made before for it and not used yet (its answer
     * was lost, say), or a new one, kept before it leaves for its public half. Blocks.
     */
    fun keyFor(name: String): String {
        store.readPending()?.let { (forName, key) -> if (forName == name) return key }
        return WireKey.newPrivate().also { store.writePending(name, it) }
    }

    /** The key made for [name] is not for a place after all (one with another key was there): gone. Blocks. */
    fun forgetPending(name: String) {
        if (store.readPending()?.first == name) store.clearPending()
    }

    /** The key made for [name] and not used yet, or null. Blocks. */
    fun pendingFor(name: String): String? = store.readPending()?.takeIf { it.first == name }?.second

    /** [config] with this phone's own private key where it has none, from what is kept. */
    private fun mine(config: String, kept: VpnKept?): String =
        kept?.let { WireKey.privateOf(it.config) }?.let { WireKey.fill(config, it) } ?: config

    /** The device this VPN is on the control node, once what is kept was read (the app may have just started); else "". */
    suspend fun deviceName(): String = withContext(Dispatchers.Main.immediate) {
        oneAtATime.withLock { kept?.name.orEmpty() }
    }

    /**
     * The masters whose key is being rotated, as the watch [said] with Kiwi closed: added to those known
     * ([Wire.learnt]), none taken away. Kept once this returns: the control node counts this phone as told.
     */
    suspend fun learnNext(said: List<NextKey>) = withContext(Dispatchers.Main.immediate) {
        val now = oneAtATime.withLock { kept } ?: return@withContext
        if (Wire.learnt(Wire.parse(now.config), now.next, said) == now.next) return@withContext
        var refit = false
        change(refit = false) { k ->
            k ?: return@change null
            val config = Wire.parse(k.config)
            val next = Wire.learnt(config, k.next, said)
            val keys = Wire.keysFor(config, next, k.keys)
            refit = keys != k.keys
            k.copy(next = next, keys = keys)
        }
        if (refit) change { it }
    }

    /** The device this VPN is on the control node, found after it was taken without one (a scanned code). */
    fun named(name: String) {
        if (!io.github.derlocke_ng.kiwi.core.isDeviceName(name)) return
        scope.launch { change(refit = false) { k -> k?.takeIf { it.name.isEmpty() }?.copy(name = name) } }
    }

    /** The phone's address to reach [address] from through the VPN ("": any); null while it does not lead there, or is off. */
    fun sourceTo(address: String): String? {
        val now = running?.takeIf { up } ?: return null
        return runCatching { now.wire().let { it.source(address, now.exit ?: it.exit) } }.getOrNull()
    }

    /** The network whose sites the VPN is off at, while it is on by itself; else null. */
    val home: Home? get() = kept?.home

    /**
     * On by itself from now on, by where the phone is, with [home] to know the network's sites
     * by; or with null no longer. A service then watches the phone's networks.
     */
    fun byItself(home: Home?) {
        scope.launch {
            if (change(refit = false) { it?.copy(home = home) }) {
                if (home != null) AutoService.start(app) else AutoService.stop(app)
            }
        }
    }

    /**
     * The network's CA as it is now (a rotation's bundle, or its end), for the network at [name]:
     * the sites are told by it from now on, or Auto-connect would stop knowing them after Finish.
     */
    fun homeCa(name: String, caPem: String) {
        val now = kept?.home ?: return
        if (now.name != name || now.caPem == caPem) return
        scope.launch { change(refit = false) { k -> k?.home?.takeIf { it.name == name }?.let { k.copy(home = it.copy(caPem = caPem)) } } }
    }

    /** The control page's name is [to] now, [from] before: the sites are told by it. In another domain, that one is learnt anew. */
    fun homeMoved(from: String, to: String) {
        if (kept?.home?.name != from) return
        scope.launch {
            change(refit = false) { k ->
                k?.home?.takeIf { it.name == from }?.let { h -> k.copy(home = h.copy(name = to, domain = h.domain.takeIf { to.endsWith(".$it") }.orEmpty())) } ?: k
            }
        }
    }

    /** The network's [domain], as a login said it: kept beside the config, the tunnel left alone. */
    fun domainIs(domain: String) {
        val now = kept ?: return
        if (domain.isEmpty() || now.domain == domain) return
        scope.launch { change(refit = false) { it?.copy(domain = domain) } }
    }

    /** On at a site too, against what Auto-connect says there: only while something open needs it, never kept. */
    private var held = false

    /**
     * What is open now is refused from where the phone is, and opens on the VPN: with Auto-connect the VPN comes on
     * and stays on at the site, until [release] or the phone leaves. True where it came up by this; false where it
     * was up already, the owner switches it by hand, or the phone has to ask first.
     */
    suspend fun hold(): Boolean = withContext(scope.coroutineContext.minusKey(Job)) {
        val now = kept
        if (now?.home == null || (now.on && up) || consent() != null) return@withContext false
        held = true
        val came = change { it?.copy(on = true) } && up
        // the phone's own lookups and routes take a moment to go through it
        if (came) delay(SETTLES_MS) else release()
        came
    }

    /** Nothing open needs it any more: off again where Auto-connect wants it off. */
    fun release() {
        if (!held) return
        held = false
        seen = seen.copy(held = false)
        seen.where?.takeIf { it == Where.Site }?.let { at(it) }
    }

    /** Where the phone is now, from the service that watches its networks: the VPN follows. */
    fun at(where: Where) {
        if (where == Where.Mobile || where == Where.Elsewhere) held = false
        seen = seen.copy(where = where, held = held)
        val now = kept ?: return
        if (now.home == null) return
        // where a gateway node may carry the phone the VPN stays on: all that changes at home is its other end
        val wanted = ByItself.wanted(where, held || nodeMayBeHere()) ?: return
        // wanted and up, or not wanted and off: nothing to do; wanted, on, but down (it failed): tried again
        if (wanted == now.on && (!wanted || up)) return
        // off at a site would leave a phone that blocks everything without a VPN with no network at all; and Android holds
        // it on by itself (Always-on): the owner wants it on everywhere, and both would only fight over it
        if (!wanted && (blocks || always)) return
        if (wanted && consent() != null) {
            // it cannot ask from behind the scenes: the owner allows it on the VPN's screen
            notAllowed()
            return
        }
        switch(wanted)
    }

    /** The VPN is to be on and Android would have to ask its owner first: said on its screen, and by a note. */
    private fun notAllowed() {
        seen = seen.copy(busy = false, problem = Problem.VpnNotAllowed, detail = null)
        VpnNote.notAllowed(app)
    }

    /** The owner said no when the system asked. */
    fun declined() {
        seen = seen.copy(busy = false, problem = Problem.VpnNotAllowed, detail = null)
    }

    /** Kiwi came to the screen: Auto-connect that the phone stopped or refused is started again from here, where it may. */
    fun inSight() {
        if (kept?.home != null && AutoService.state != AutoService.State.Watching) AutoService.start(app)
        used()
    }

    /** The phone is in use again: the master is asked at once whether it still knows the phone ([watch]). */
    fun used() {
        if (!up) return
        anewAt = null
        woken.trySend(Unit)
    }

    private val woken = Channel<Unit>(Channel.CONFLATED)

    /** When the handshake was last made anew (uptime); null: not since the phone was taken up. */
    @Volatile
    private var anewAt: Long? = null

    fun switch(on: Boolean) {
        scope.launch { change { it?.copy(on = on) } }
    }

    /** Take the VPN off this phone: down, and its key deleted. */
    fun forget() {
        scope.launch { drop() }
    }

    private suspend fun drop() = withContext(Dispatchers.Main.immediate) {
        oneAtATime.withLock {
            seen = seen.copy(busy = true, problem = null, detail = null)
            withContext(Dispatchers.IO) {
                runCatching { engine.down() }
                store.forget()
                // where the gateways of its homes are
                prefs.edit().remove("homes").apply()
            }
            AutoService.stop(app)
            kept = null
            watching?.cancel()
            show()
        }
    }

    /**
     * One change of what is kept, then the tunnel made to fit it. A tunnel that does not come
     * up is kept as off, with what the phone said.
     */
    private suspend fun change(refit: Boolean = true, what: (VpnKept?) -> VpnKept?): Boolean = oneAtATime.withLock {
        seen = seen.copy(busy = true, problem = null, detail = null)
        try {
            val next = withContext(Dispatchers.IO) {
                // first what it is to be: a config that is none leaves everything as it was
                val next = what(kept) ?: return@withContext null
                store.write(next)
                kept = next
                try {
                    if (refit) fit(next)
                } catch (e: Exception) {
                    // the owner said no: off. Anything else (the phone would not start it now, after a
                    // restart say): the owner's wish stays, and the next start of the app tries again
                    if (told(e).problem == Problem.VpnNotAllowed) kept = next.copy(on = false).also { store.write(it) }
                    throw e
                }
                next
            }
            show()
            next != null
        } catch (e: Exception) {
            // one that was up before may still be: only a new one that started takes its place, and is shown
            failed = told(e).takeIf { up && applied != null }
            show(told(e))
            if (!up) seen = seen.copy(on = false)
            false
        }
    }

    // ---- at home (docs/design/pc-at-home.md of kiwi-server) --------------------------------------------------------------

    /** The gateway node that carries the phone now, and the masters that gave its address to it ([Homing]). */
    @Volatile
    private var carried: HomeNode? = null
    @Volatile
    private var took: Set<Int> = emptySet()

    /** What the control node said last of the nodes and the tickets. */
    @Volatile
    private var near: NearSaid? = null
    private var homing: Job? = null

    /** Something changed for the way home: a network, or what carries the phone. */
    private val turn = Channel<Unit>(Channel.CONFLATED)

    /** When a node is tried next (elapsed time): one that failed is left alone for a while. */
    private var tryAt = 0L

    /** On its way home: the masters' own watch would take the change for a silence. */
    @Volatile
    private var arriving = false

    /** Where the gateway nodes listen in their LANs, kept: a phone started at home keeps its VPN on there. */
    private var homes: Set<String>
        get() = prefs.getStringSet("homes", emptySet()).orEmpty()
        set(value) = prefs.edit().putStringSet("homes", value).apply()

    private fun waysHome(wire: Wire) = object : HomeWays {
        override fun up(text: String) = engine.up(text)
        override fun there(address: String, full: Boolean) = Ping.answers(address, HOME_PING_MS, if (full) (wire.mtu ?: 1280) - PING_HEAD else 0)
        override fun hand(server: String, ticket: Ticket, node: HomeNode) = AtHome.hand(server, wire.phone, ticket, node)
    }

    /** The phone's addresses in the LANs it is on, with their prefix; none of a VPN's or of mobile data. */
    private fun cards(): List<String> = runCatching {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        cm.allNetworks.filter { n ->
            cm.getNetworkCapabilities(n)?.let { c ->
                !c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) &&
                    (c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))
            } == true
        }.flatMap { n -> cm.getLinkProperties(n)?.linkAddresses.orEmpty().map { "${it.address.hostAddress}/${it.prefixLength}" } }
    }.getOrDefault(emptyList())

    /** Whether the phone is in the LAN of a gateway node, as last known: Auto-connect leaves the VPN on there. */
    private fun nodeMayBeHere(): Boolean = runCatching { kept?.wire()?.goesHome == true && AtHome.anyNear(homes, cards()) }.getOrDefault(false)

    /**
     * While the tunnel is up: the nodes and tickets asked for every ten minutes, away too; the node of the LAN the phone
     * is on takes over from the masters, and gives back once the phone left or the node is silent.
     */
    private suspend fun homeLoop() {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        val watch = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(n: android.net.Network, p: android.net.LinkProperties) { turn.trySend(Unit) }
            override fun onLost(n: android.net.Network) { turn.trySend(Unit) }
        }
        fun clock() = android.os.SystemClock.elapsedRealtime()
        var askAt = 0L
        var here = emptyList<String>()
        // the wait for a node that failed, longer each time, until the phone comes to a LAN anew
        var pause = HOME_PAUSE_MS
        tryAt = 0L
        try {
            runCatching { cm.registerNetworkCallback(android.net.NetworkRequest.Builder().removeCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), watch) }
            while (true) {
                val now = kept ?: return
                val wire = now.wire()
                if (!wire.goesHome) return
                val cards = cards()
                if (cards != here) {
                    here = cards
                    tryAt = 0L
                    pause = HOME_PAUSE_MS
                }
                carried?.let { if (AtHome.near(listOf(it), cards).isEmpty()) goAway() }
                if (now.domain.isNotEmpty() && clock() >= askAt) {
                    val lookup = Lookup(servers = { listOfNotNull(wire.one?.dns?.let { java.net.InetAddress.getByName(it) }) })
                    val asked = withContext(Dispatchers.IO) {
                        runCatching { NearAsk.of(wire)?.ask(NearAsk.urls(now.domain)) { url, headers -> ControlApi(url, caPem = null, lookup = lookup).signed("/api/device/near", headers) } }.getOrNull()
                    }
                    // (none: a config without a pre-shared key, which can prove nothing)
                    askAt = clock() + (asked?.againMs ?: NearAsk.EVERY_MS)
                    val fresh = asked?.said
                    if (fresh != null) {
                        near = fresh
                        fresh.nodes.map { it.lan }.toSet().let { if (it != homes) homes = it }
                        seen = seen.copy(hasHome = homes.isNotEmpty())
                        val node = carried
                        if (node != null) {
                            val fine = withContext(Dispatchers.IO) { Homing(waysHome(wire)).renew(wire, node, fresh.tickets, took, System.currentTimeMillis() / 1000) }
                            if (!fine) goAway()
                        }
                    }
                }
                val said = near
                // (with every master silent there is nobody to take a ticket, and a try would only start the tunnel anew)
                if (carried == null && said != null && !seen.quiet && clock() >= tryAt) {
                    val node = AtHome.near(said.nodes, cards).firstOrNull { comeHome(it, said.tickets) }
                    if (node == null) {
                        tryAt = clock() + pause
                        pause = (pause * 2).coerceAtMost(HOME_PAUSE_MOST_MS)
                    }
                }
                // a node is only worth the wait for the next try where one may be here
                val next = if (carried == null && said != null && !seen.quiet && AtHome.near(said.nodes, cards).isNotEmpty()) minOf(askAt, tryAt) else askAt
                withTimeoutOrNull((next - clock()).coerceIn(1_000L, NearAsk.EVERY_MS)) { turn.receive() }?.let { delay(HOME_SETTLES_MS) }
            }
        } finally {
            runCatching { cm.unregisterNetworkCallback(watch) }
        }
    }

    private suspend fun comeHome(node: HomeNode, tickets: List<Ticket>): Boolean = oneAtATime.withLock {
        val now = kept?.takeIf { it.on && up } ?: return@withLock false
        val wire = now.wire()
        arriving = true
        watching?.cancel()
        try {
            val by = withContext(NonCancellable + Dispatchers.IO) { runCatching { Homing(waysHome(wire)).arrive(wire, now.exit ?: wire.exit, node, tickets, System.currentTimeMillis() / 1000) }.getOrNull() }
            carried = node.takeIf { by != null }
            took = by.orEmpty()
            by != null
        } finally {
            arriving = false
            show()
        }
    }

    /** From the node back to the masters. */
    private suspend fun goAway() = oneAtATime.withLock {
        if (carried == null) return@withLock
        carried = null
        took = emptySet()
        val now = kept?.takeIf { it.on && up }
        if (now != null) withContext(NonCancellable + Dispatchers.IO) { runCatching { now.wire().let { Homing(waysHome(it)).leave(it, now.exit ?: it.exit) } } }
        show()
    }

    /** At home: is the node still there, and do the masters that gave the phone to it still answer through it? */
    private suspend fun watchHome(wire: Wire, node: HomeNode) {
        val silence = HomeSilence()
        val power = app.getSystemService(android.os.PowerManager::class.java)
        val ways = waysHome(wire)
        var askedMasters = android.os.SystemClock.uptimeMillis()
        var asking = false
        while (true) {
            delay(if (asking || power?.isInteractive == true) WATCH_ASKING_MS else WATCH_SEVERAL_MS)
            val at = withContext(Dispatchers.IO) { runCatching { engine.stats()[node.publicKey] }.getOrNull() } ?: continue
            seen = seen.copy(atHome = seen.atHome?.copy(heard = at.heard))
            val awake = android.os.SystemClock.uptimeMillis()
            val said = silence.note(at.sent, at.got, awake)
            asking = said != HomeSilence.Said.Fine
            if (asking) scope.launch(Dispatchers.IO) { runCatching { ways.there(node.address) } }
            // one that started anew knows no ticket and drops the phone's packets: it is come to again, with one
            val lost = power?.isInteractive == true && awake - askedMasters >= HOME_MASTERS_MS && withContext(Dispatchers.IO) {
                askedMasters = awake
                took.mapNotNull { wire.one?.masters?.getOrNull(it)?.address }.any { m -> !ways.there(m) && !ways.there(m) }
            }
            // ("lost" is known already; a node in doubt has the last word itself)
            val gone = !lost && said == HomeSilence.Said.Doubt && withContext(Dispatchers.IO) { silence.gone { Ping.answers(node.address, HOME_LAST_MS) } }
            if (gone || lost) {
                // a silent node is given a moment; a master that started anew is come to at once
                tryAt = android.os.SystemClock.elapsedRealtime() + if (lost) 0 else HOME_PAUSE_MS
                // (not from this job, which ends with the change)
                scope.launch { goAway(); turn.trySend(Unit) }
                return
            }
        }
    }

    /** Bring the tunnel up as [now] says, or down. Blocks. */
    private fun fit(now: VpnKept) {
        // whatever changed, the masters have the phone first: the way home is gone again from there
        carried = null
        took = emptySet()
        turn.trySend(Unit)
        if (!now.on) {
            engine.down()
        } else {
            val wire = now.wire()
            // one that is up is handed over to the new one, with nothing sent beside the VPN in between
            engine.up(wire.text(now.exit ?: wire.exit))
        }
        applied = now.takeIf { it.on }
        failed = null
    }

    private fun told(e: Exception): KiwiException = when {
        e is KiwiException -> e
        e is BackendException && e.reason == BackendException.Reason.VPN_NOT_AUTHORIZED -> KiwiException(Problem.VpnNotAllowed)
        e is BackendException -> KiwiException(Problem.VpnFailed, said = (listOf(e.reason.name) + e.format.map { it.toString() }).joinToString(" "))
        else -> KiwiException(Problem.VpnFailed, e)
    }

    /** While the tunnel is up, the phone says whether it blocks everything without a VPN; kept for when it is down. */
    private suspend fun lookWhetherItBlocks() {
        withContext(Dispatchers.IO) { runCatching { engine.alwaysOn() }.getOrNull() }?.let { always = it }
        val now = withContext(Dispatchers.IO) { runCatching { engine.blocks() }.getOrNull() } ?: return
        if (now != blocks) {
            blocks = now
            prefs.edit().putBoolean("blocks", now).apply()
        }
        seen = seen.copy(blocks = now)
    }

    /** Whether the phone blocks, asked again: its owner may have changed it in the phone's settings meanwhile. */
    fun lookAgain() {
        if (up) scope.launch { lookWhetherItBlocks() }
    }

    /** Show what is kept; and while the tunnel is up, watch its masters. */
    private fun show(said: KiwiException? = null) {
        val now = kept
        val trouble = said ?: failed.takeIf { up }
        // what runs, where a change could not start: its masters, its addresses, its exit
        val runs = if (up) running else now
        val wire = runs?.let { runCatching { it.wire() }.getOrNull() }
        seen = if (now == null || wire == null) {
            VpnSeen(problem = trouble?.problem ?: Problem.KeptUnread.takeIf { store.unreadable }, detail = trouble?.detail, blocks = blocks, unread = store.unreadable)
        } else {
            VpnSeen(
                has = true,
                name = now.name,
                removed = now.name.isNotEmpty() && now.name == removedName,
                on = now.on && up,
                through = wire.through,
                addresses = wire.addresses.map { it.substringBefore('/') },
                masters = wire.peers.mapIndexed { i, peer -> MasterSeen(peer.endpoint, seen.masters.getOrNull(i)?.heard.takeIf { now.on }, wire.one?.masters?.getOrNull(i)?.name.orEmpty()) },
                exit = runs?.exit?.takeIf { it in wire.peers.indices } ?: wire.exit,
                atHome = carried?.takeIf { now.on && up }?.let { MasterSeen(it.lan, seen.atHome?.heard ?: System.currentTimeMillis(), it.name) },
                // (known until a master answers: another look at the same thing changes nothing of it)
                quiet = now.on && up && carried == null && seen.quiet && seen.name == now.name,
                hasHome = wire.goesHome && homes.isNotEmpty(),
                auto = now.home != null,
                autoRefused = now.home != null && AutoService.state == AutoService.State.Refused,
                where = seen.where,
                held = held,
                blocks = blocks,
                problem = trouble?.problem,
                detail = trouble?.detail,
            )
        }
        watching?.cancel()
        // its masters are watched only while the tunnel is up; at home the node is
        val node = carried
        watching = if (now?.on != true || !up || wire == null || arriving) null else scope.launch { if (node != null) watchHome(wire, node) else watch(wire) }
        if (now?.on == true && up && wire?.goesHome == true) {
            if (homing?.isActive != true) homing = scope.launch { homeLoop() }
        } else {
            homing?.cancel()
        }
    }

    /** How long each master whose key is rotated has been silent: kept across the tunnel's restarts. */
    private val silence = Silence()

    /** Masters by a DNS name, followed to a new address while silent ([Follow]): over watches, as a move starts a new one. */
    private val follow = Follow()
    private var following: Job? = null

    /**
     * Each silent master by a name: its name asked again (through a master that answers, else on the phone's own networks), and
     * a new address taken. The watch ends with a move: the tunnel goes on behind the same interface and is watched anew.
     */
    private fun lookAtNames(wire: Wire, current: Int, quiet: Boolean, heard: List<Long?>, started: Long) {
        if (following?.isActive == true) return
        val now = System.currentTimeMillis()
        // one whose name was not found when the tunnel started has no address at all: asked at once
        val silent = wire.peers.indices.filter {
            Follow.silent(it, current, quiet, heard, now, started) || Follow.nameOf(wire.peers[it].endpoint).let { n -> n.isNotEmpty() && engine.dialled(n) == "" }
        }
        val names = silent.mapNotNull { i -> Follow.nameOf(wire.peers[i].endpoint).takeIf { it.isNotEmpty() }?.let { i to it } }
        if (names.isEmpty() || !online()) return
        val due = names.filter { (_, name) -> follow.due(name, now) }
        if (due.isEmpty()) return
        following = scope.launch(Dispatchers.IO) {
            val asked = wire.askable(current)
            for ((i, name) in due) {
                // through a master that answers: its name server, asked inside the tunnel
                val through = asked.indices.filter { it != i && it !in silent }.mapNotNull { j -> asked[j] }.map { a ->
                    { n: String -> Follow.ask(n, java.net.InetAddress.getByName(a.server), a.from?.let { java.net.InetAddress.getByName(it) }) }
                }
                val found = Follow.first(name, through + outside())
                val inUse = engine.dialled(name)
                val to = follow.take(name, inUse, found, System.currentTimeMillis()) ?: continue
                oneAtATime.withLock { runCatching { engine.moved(name, to) } }
                return@launch
            }
        }
    }

    /** Ways to ask a name on each of the phone's own networks, under the VPN: at that network's DNS servers. */
    private fun outside(): List<(String) -> List<String>> = runCatching {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        cm.allNetworks.filter { n ->
            cm.getNetworkCapabilities(n)?.let { c ->
                !c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) && c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } == true
        }.flatMap { n ->
            cm.getLinkProperties(n)?.dnsServers.orEmpty().map { server -> { name: String -> Follow.ask(name, server, bind = { n.bindSocket(it) }) } }
        }
    }.getOrDefault(emptyList())

    /** Whether the phone has a network that reaches the Internet, besides this VPN (Android checked it). */
    private fun online(): Boolean = runCatching {
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        cm.allNetworks.any { n ->
            cm.getNetworkCapabilities(n)?.let { c ->
                !c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) &&
                    c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            } == true
        }
    }.getOrDefault(true)

    /**
     * While the tunnel is up: when each master was last heard of. With the master the config names first
     * gone while another answers, the exit and the name server asked first move to that one: within a few
     * seconds where the phone is in use ([Answers]), else once its handshake is too old. A master
     * whose WireGuard key is being rotated and that is silent long enough ([Silence]) takes its
     * other key, as the machines' agents do. Both in one change: the tunnel starts again with it.
     */
    private suspend fun watch(wire: Wire) {
        val started = System.currentTimeMillis()
        val several = wire.peers.size >= 2
        // a move that ends no connection (a name server that is the same with every master): decided sooner
        val light = wire.one?.dns != null
        val answers = if (light) Answers(wait = Answers.SOON_MS) else Answers()
        val leaving = Leaving()
        var asking = 0
        var settled = android.os.SystemClock.uptimeMillis()
        val power = app.getSystemService(android.os.PowerManager::class.java)
        // a tunnel without keepalives: every master is asked at once, which has them shake hands, then as often
        var pinged = settled
        fun ping(out: Int) {
            if (engine.unasked) wire.askable(out).filterNotNull().forEach { a -> scope.launch(Dispatchers.IO) { runCatching { Ping.answers(a.server) } } }
        }
        ping(kept?.exit ?: wire.exit)
        var muted = seen.quiet
        while (true) {
            val wait =
                when {
                    // something is unanswered: at once again, and no more often than usual where nobody answers
                    asking in 1..ASK_FAST -> WATCH_ASKING_MS
                    asking == 0 && power?.isInteractive == true -> if (light) WATCH_ASKING_MS else WATCH_USED_MS
                    !several && power?.isInteractive != true -> WATCH_MS
                    else -> WATCH_SEVERAL_MS
                }
            if (withTimeoutOrNull(wait) { woken.receive() } != null) {
                // one ping, no more: unanswered, it is what [Answers] goes by
                val out = (kept?.exit ?: wire.exit)
                wire.askable(out).getOrNull(out)?.let { a -> scope.launch(Dispatchers.IO) { runCatching { Ping.answers(a.server) } } }
            }
            val stats = withContext(Dispatchers.IO) {
                runCatching {
                    val all = engine.stats()
                    wire.peers.map { all[it.publicKey] }
                }.getOrNull()
            } ?: continue
            val heard = stats.map { it?.heard }
            seen = seen.copy(masters = seen.masters.mapIndexed { i, m -> m.copy(heard = heard.getOrNull(i)) })
            val now = kept ?: return
            // the keys to change: masters rotated and silent, on a clock that stands still while the phone sleeps
            val awake = android.os.SystemClock.uptimeMillis()
            val due = if (now.next.isEmpty()) emptyList() else silence.note(wire.peers.map { it.publicKey }, heard, now.next, awake, online())
            val swaps = due.mapNotNull { (i, to) -> runCatching { Wire.parse(now.config).peers[i].publicKey to (wire.peers[i].publicKey to to) }.getOrNull() }
            val current = now.exit ?: wire.exit
            // what is sent stays unanswered: every master is asked, and one that answers takes over
            // (a single master is asked too: there is none to move to, but the page says that it does not answer)
            val asked = wire.askable(current)
            val look = answers.note(stats.map { it?.sent ?: 0L }, stats.map { it?.got ?: 0L }, current, wire.exit, awake, canAsk = asked.getOrNull(current) != null)
                .also { if (it.ask) withContext(Dispatchers.IO) { asked.filterNotNull().forEach { a -> runCatching { Answers.ask(a) } } } }
            asking = if (look.ask) asking + 1 else 0
            // a tunnel started anew under silent masters has heard of nobody yet: that is no answer
            if (muted && stats.any { (it?.got ?: 0L) > 0L }) muted = false
            val quiet = muted || asking >= QUIET
            if (seen.quiet != quiet) {
                seen = seen.copy(quiet = quiet)
                // somebody answers again: the way home is open again, too
                if (!quiet) turn.trySend(Unit)
            }
            if (awake - pinged >= KEEP_MS) { pinged = awake; ping(current) }
            // Always-on and the block may be changed in the phone's settings meanwhile
            if (awake - settled >= SETTINGS_MS && power?.isInteractive == true) { settled = awake; lookWhetherItBlocks() }
            // the master says that it stops soon: through the other one before it does, while the phone is in use
            val ahead = if (several && now.domain.isNotEmpty() && look == Answers.Look() && power?.isInteractive == true && leaving.due(awake)) {
                val ask = wire.askable(current)
                withContext(Dispatchers.IO) {
                    leaving.look(awake, current, ask, { a -> runCatching { Ping.answers(a.server, unknown = true) }.getOrDefault(true) }) { a -> Leaving.says(a, now.domain) }
                }
            } else {
                null
            }
            // nobody answers, and there was a session: the master may have started anew and lost it (made anew, there is none: no second try)
            if (look.anew && power?.isInteractive == true && heard.getOrNull(current) != null && awake - (anewAt ?: -ANEW_PAUSE_MS) >= ANEW_PAUSE_MS && online()) {
                anewAt = awake
                // this watch ends with it: the next one starts with the tunnel
                scope.launch { if (!oneAtATime.withLock { withContext(Dispatchers.IO) { runCatching { engine.anew() }.getOrDefault(false) } }) show() }
                return
            }
            // its master gone by the handshakes, or back: through another (not in the first minutes of a start)
            val exit = look.to ?: ahead ?: if (several && System.currentTimeMillis() - started >= Wire.STALE_MS) {
                Wire.exitFor(current, wire.exit, heard, System.currentTimeMillis())
            } else {
                current
            }
            if (swaps.isEmpty() && exit == current) {
                lookAtNames(wire, current, quiet, heard, started)
                continue
            }
            swaps.forEach { (_, used) -> silence.swapped(used.first, used.second, awake) }
            // this watch ends with the change: the next one starts with the tunnel
            scope.launch {
                change { k ->
                    k?.copy(
                        exit = exit.takeIf { e -> e != wire.exit },
                        keys = Wire.keysFor(Wire.parse(k.config), k.next, k.keys + swaps.associate { (from, used) -> from to used.second }),
                    )
                }
            }
            return
        }
    }

    private companion object {
        const val WATCH_MS = 20_000L

        /** At home: a ping's wait, how often the masters are asked through the node, and how long a node that failed is left alone. */
        const val HOME_PING_MS = 700
        const val HOME_LAST_MS = 1_000
        const val HOME_MASTERS_MS = 30_000L
        const val HOME_PAUSE_MS = 10_000L
        const val HOME_PAUSE_MOST_MS = 5 * 60_000L

        /** Networks come and go in bursts. */
        const val HOME_SETTLES_MS = 300L

        /** The heads of a ping's packet, which count for the tunnel's MTU. */
        const val PING_HEAD = 28

        /** WireGuard's usual keepalive: a router on the way remembers the phone that long. */
        const val KEEP_MS = 25_000L

        /** When a VPN kept that could not be read is read again. */
        val LOAD_AGAIN_MS = listOf(500L, 2_000L, 5_000L, 15_000L, 60_000L, 120_000L)

        /** With more than one master: a look is a few numbers read, and none while the phone sleeps. */
        const val WATCH_SEVERAL_MS = 5_000L

        /** The same while the phone's screen is on: somebody waits for an answer. */
        const val WATCH_USED_MS = 1_000L

        /** While a master owes an answer, for the first ten seconds. */
        const val WATCH_ASKING_MS = 500L
        const val ASK_FAST = 20

        /** So many questions unanswered, about five seconds: the page says that no master answers. */
        const val QUIET = 10

        /** So long between two handshakes made anew: a slow line is not made slower. */
        const val ANEW_PAUSE_MS = 60_000L

        /** How often the phone is asked for its own VPN settings while it is used. */
        const val SETTINGS_MS = 10_000L

        /** Until Android has put an end to an always-on tunnel, and another app's VPN would be there. */
        const val BACK_AFTER_MS = 1_500L
        const val SETTLES_MS = 1_500L
    }
}
