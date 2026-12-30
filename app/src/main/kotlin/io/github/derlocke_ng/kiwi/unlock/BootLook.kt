package io.github.derlocke_ng.kiwi.unlock

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.Network
import android.net.NetworkCapabilities
import io.github.derlocke_ng.kiwi.KeystoreSealer
import io.github.derlocke_ng.kiwi.Sealer
import io.github.derlocke_ng.kiwi.core.AllowOnce
import io.github.derlocke_ng.kiwi.core.BootShows
import io.github.derlocke_ng.kiwi.core.DiskUnlock
import io.github.derlocke_ng.kiwi.core.KitAllow
import io.github.derlocke_ng.kiwi.core.KitMachine
import io.github.derlocke_ng.kiwi.core.SshKey
import io.github.derlocke_ng.kiwi.core.UnlockKit
import io.github.derlocke_ng.kiwi.core.replaceWith
import java.io.File
import java.net.InetAddress

/** A machine of the unlock kit as this phone sees it now. */
enum class Shows { Looking, Waits, Silent, SilentFar, OtherKey, OldKex, Elsewhere, NeedsVpn, NoKey, Opened }

/**
 * Whether a machine's boot system waits for its password, seen from this phone: on the Wi-Fi it is on, or through a
 * master over the VPN ([sourceTo]: the phone's own address to reach one from, null where the VPN does not lead there).
 * For Kiwi opened and, without any password, for the look while it is locked.
 */
class BootLook(private val context: Context, private val sourceTo: (String) -> String?) {
    /** The Wi-Fi (or cable) under any VPN, and its own ranges: a boot system has no VPN. */
    fun lan(): Pair<Network, List<LinkAddress>>? {
        val networks = context.getSystemService(ConnectivityManager::class.java) ?: return null
        @Suppress("DEPRECATION")
        val lan = networks.allNetworks.firstOrNull { n ->
            networks.getNetworkCapabilities(n)?.let {
                !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                    (it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            } == true
        } ?: return null
        return lan to networks.getLinkProperties(lan)?.linkAddresses.orEmpty()
    }

    /** [machine]'s addresses inside the LAN's own ranges: literal ones only, nothing is looked up. */
    private fun addressesHere(machine: KitMachine, ranges: List<LinkAddress>): List<InetAddress> =
        machine.addresses.filter { LITERAL.matches(it) || ':' in it }
            .mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
            .filter { a -> ranges.any { r -> inRange(a, r.address, r.prefixLength) } }

    private fun inRange(a: InetAddress, base: InetAddress, prefix: Int): Boolean {
        val x = a.address
        val y = base.address
        if (x.size != y.size) return false
        for (i in 0 until prefix) {
            val bit = 7 - i % 8
            if ((x[i / 8].toInt() shr bit and 1) != (y[i / 8].toInt() shr bit and 1)) return false
        }
        return true
    }

    /** The ways to [machine]'s boot system from here: on its LAN first, then through each master over the VPN. */
    fun waysTo(machine: KitMachine, lan: Pair<Network, List<LinkAddress>>?): List<DiskUnlock.Way> {
        val here = lan?.let { (wifi, ranges) ->
            addressesHere(machine, ranges).map { DiskUnlock.Way(it, machine.port) { wifi.socketFactory.createSocket() } }
        }.orEmpty()
        val through = machine.tunnels.mapNotNull { t ->
            // from the phone's address in that master's range: Android would take the first one, which another master drops
            val own = sourceTo(t.address) ?: return@mapNotNull null
            DiskUnlock.Way(InetAddress.getByName(t.address), t.port) {
                java.net.Socket().apply { if (own.isNotEmpty()) bind(java.net.InetSocketAddress(InetAddress.getByName(own), 0)) }
            }
        }
        return here + through
    }

    /** The masters' login for Allow once, over the VPN with [key]; null while the VPN does not lead there. */
    fun loginAt(allow: KitAllow, key: SshKey): AllowOnce? {
        val own = sourceTo(allow.address) ?: return null
        return AllowOnce(allow, key) {
            java.net.Socket().apply { if (own.isNotEmpty()) bind(java.net.InetSocketAddress(InetAddress.getByName(own), 0)) }
        }
    }

    /** What [m]'s boot system shows by the ways there are from here. Blocks. */
    fun showsOf(m: KitMachine, lan: Pair<Network, List<LinkAddress>>?): Shows {
        if (m.hostKey.isEmpty()) return Shows.NoKey
        // its dropbear has no hybrid key exchange, as the control node saw at its last apply
        if (m.pq == false) return Shows.OldKex
        val ways = waysTo(m, lan)
        if (ways.isEmpty()) return if (m.tunnels.isEmpty()) Shows.Elsewhere else Shows.NeedsVpn
        val met = mutableSetOf<BootShows>()
        for (way in ways) {
            val b = DiskUnlock.shows(m, way)
            if (b == BootShows.Waits) return Shows.Waits
            met += b
        }
        return when {
            BootShows.OtherKey in met -> Shows.OtherKey
            BootShows.OldKex in met -> Shows.OldKex
            lan == null || addressesHere(m, lan.second).isEmpty() -> Shows.SilentFar
            else -> Shows.Silent
        }
    }

    private companion object {
        val LITERAL = Regex("\\d{1,3}(\\.\\d{1,3}){3}")
    }
}

/**
 * Where the kit's boot systems answer and the keys they show, kept beside the kit for the look while Kiwi is locked:
 * no password in it, sealed by a Keystore key no lock guards.
 */
class BootPlaces(dir: File, private val sealer: Sealer = KeystoreSealer("kiwi-boot")) {
    private val file = File(dir, "boot-places.bin")

    /** Empty where there are none, or they cannot be read now: the next login writes them again where they are gone. */
    fun read(): List<KitMachine> = runCatching { UnlockKit.whereFrom(sealer.open(file.readBytes()).decodeToString()) }.getOrDefault(emptyList())

    /** The masters' login for Allow once; null: none, or not read now. */
    fun allow(): KitAllow? = runCatching { UnlockKit.allowFrom(sealer.open(file.readBytes()).decodeToString()) }.getOrNull()

    fun write(machines: List<KitMachine>, allow: KitAllow? = null) = file.replaceWith(sealer.seal(UnlockKit.where(machines, allow).toByteArray()))

    /** Gone until the next [write]: another kit is taken. */
    fun drop() {
        file.delete()
    }

    fun forget() {
        file.delete()
        sealer.forget()
    }
}
