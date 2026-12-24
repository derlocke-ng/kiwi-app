package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.net.InetAddress
import java.util.Base64

/*
 * The phone's place on the network's VPN (WireGuard), without Android. One interface carries
 * it all, because a phone has only one VPN at a time: an address in every master's mesh range,
 * and every master as a peer (kiwi-server, docs/design/two-masters.md). Nothing here knows of a
 * controller: a config is a config, whoever handed it over.
 */

/**
 * What goes through the VPN. It is the device's setting on the control node, which makes the
 * config to fit: the phone reads it from the config and does not decide it.
 */
enum class Through {
    /** The network's ranges and its name servers: everything else leaves as it did. */
    Network,

    /** Everything: the phone reaches the Internet through a master, its exit. */
    Everything,
}

/** A master as the phone's WireGuard sees it. [allowed] is what the config said leads through it. */
data class WirePeer(
    val publicKey: String,
    val presharedKey: String?,
    val endpoint: String,
    val allowed: List<String>,
    val keepalive: Int?,
) {
    override fun toString(): String = "WirePeer($endpoint)"
}

/**
 * A master whose WireGuard key is being rotated (kiwi-server 591, `vpn_next` of
 * `GET /api/devices/{name}`): its VPN address and both public keys. Public keys only.
 */
data class NextKey(val address: String, val old: String, val new: String)

/**
 * What the control node says beside a config with one address for the phone (kiwi-server 1066, `vpn_subnet` and `masters`
 * of `GET /api/devices/{name}`): every master takes the phone at that address and leads to all of [subnet]. So whichever
 * master answers can carry the network, and a connection outlives the move from one to another.
 * [dns]: an address in the subnet where every master answers names (`vpn_dns`), or null: with it nothing Android sees of
 * the VPN changes when the phone moves to another master, so its interface stays and its connections live on.
 */
data class OneAddress(val subnet: String, val masters: List<MasterAt>, val dns: String? = null)

/** A master by its WireGuard [key] in the config: its own [address] in the subnet, where the config asks it for names, and its machine's [name] ("" where nothing says it). */
data class MasterAt(val key: String, val address: String, val dns: String, val name: String = "")

/** A WireGuard config: the phone's key, its addresses and name servers, and the masters. */
data class Wire(
    val privateKey: String,
    val addresses: List<String>,
    val dns: List<String>,
    val mtu: Int?,
    val peers: List<WirePeer>,
    /** Where the phone has one address with every master: the masters in the order of [peers]. Only [with] sets it. */
    val one: OneAddress? = null,
) {
    /** Never the key, wherever this is written out. */
    override fun toString(): String = "Wire(${addresses.joinToString()}; ${peers.joinToString { it.endpoint }})"

    /** The same with each master's public key as [keys] says (the config's key to the one used now); the others as they are. */
    fun withKeys(keys: Map<String, String>): Wire =
        if (keys.isEmpty()) this else copy(peers = peers.map { p -> keys[p.publicKey]?.let { p.copy(publicKey = it) } ?: p })

    /** The same, with what the control node said beside it ([OneAddress]) where that fits this very config; else without. */
    fun with(said: OneAddress?): Wire = copy(one = said?.let(::fitting))

    private fun fitting(said: OneAddress): OneAddress? {
        val subnet = Range.parse(said.subnet) ?: return null
        val own = Range.parse(addresses.singleOrNull() ?: return null) ?: return null
        val inOrder = peers.map { p -> said.masters.firstOrNull { it.key == p.publicKey } ?: return null }
        val at = inOrder.map { m -> m.address.takeIf { '/' !in it }?.let { Range.parse(it) } ?: return null }
        if (!subnet.holds(own) || at.any { !subnet.holds(it) } || at.map { it.toString() }.toSet().size != at.size) return null
        return OneAddress(subnet.network(), inOrder, said.dns?.takeIf { d -> '/' !in d && Range.parse(d)?.let { subnet.holds(it) } == true })
    }

    private val me: String get() = addresses.first().substringBefore('/')

    /** The phone's VPN address, the first of them. */
    val phone: String get() = me

    /**
     * What leads through each master while the phone leaves through [out]. With one address ([one]) the master in use has
     * the whole subnet, and each its own address, by which it is asked whether it answers.
     */
    private fun allowedAt(out: Int): List<List<String>> {
        val home = exit
        val all = peers.getOrNull(home)?.allowed.orEmpty().filter { it in EVERYTHING }
        return peers.mapIndexed { i, peer ->
            val named = peer.allowed.filterNot { it in EVERYTHING }
            when {
                one != null -> named.filterNot { it == one.subnet } + Range.parse(one.masters[i].address).toString() +
                    if (i == out) listOf(one.subnet) + all else emptyList()
                out == home -> peer.allowed
                i == out -> peer.allowed + all
                i == home -> named
                else -> peer.allowed
            }
        }
    }

    /** What the config sends through the tunnel: everything when a master takes all that no range names. */
    val through: Through
        get() = if (peers.any { p -> p.allowed.any { it in EVERYTHING } }) Through.Everything else Through.Network

    /** The master the config sends everything through; the first where it sends only the network. */
    val exit: Int
        get() = peers.indexOfFirst { p -> p.allowed.any { it in EVERYTHING } }.coerceAtLeast(0)

    /** A name server behind a master, and the phone's address in that master's range to ask it from (null: any). */
    data class Ask(val server: String, val from: String?)

    /**
     * What to ask each master by whether it answers ([Answers]), while the phone leaves through [out]: its name
     * server; null where the config names none that leads there. Asked from the phone's address in its range:
     * Android sends all that goes into a VPN from the first address, and a master drops what comes from another
     * one's range (seen in the emulator, 18 Dec 2026: only WireGuard's own answer came, after ten seconds).
     */
    fun askable(out: Int): List<Ask?> = one?.masters?.map { m -> Ask(m.address, me).takeIf { m.dns in dns } } ?: peers.indices.map { i ->
        val server = dns.behind(i, out) ?: return@map null
        Ask(server, ownFor(server, i, out))
    }

    /**
     * The phone's address to reach [address] from while it leaves through [out]: the one in the range of the master
     * that leads there, "" where it has none; null where nothing leads there.
     */
    fun source(address: String, out: Int): String? {
        if (one != null) {
            val a = Range.parse(address) ?: return null
            return me.takeIf { allowedAt(out).any { ranges -> ranges.any { Range.parse(it)?.holds(a) == true } } }
        }
        val i = peers.indices.firstOrNull { holds(it, address) } ?: peers.indices.firstOrNull { leads(it, address, out) } ?: return null
        return ownFor(address, i, out).orEmpty()
    }

    private fun ownFor(address: String, i: Int, out: Int): String? =
        addresses.filter { (':' in it) == (':' in address) }.behind(i, out)?.substringBefore('/')

    /** Whether [a] is in a range the master [i] is named for. */
    private fun holds(i: Int, a: String): Boolean {
        val r = Range.parse(a) ?: return false
        return peers[i].allowed.any { it !in EVERYTHING && Range.parse(it)?.holds(r) == true }
    }

    /** The same, and for the exit what no other one's range has: its own may be in "everything" only. */
    private fun leads(i: Int, a: String, out: Int): Boolean =
        holds(i, a) || i == out && through == Through.Everything && Range.parse(a) != null && peers.indices.none { holds(it, a) }

    /** The first of these behind the master [i], what is in its own range before anything else. */
    private fun List<String>.behind(i: Int, out: Int): String? = firstOrNull { holds(i, it) } ?: firstOrNull { leads(i, it, out) }

    /**
     * The config the tunnel is started with: as the control node made it. Only where the master it names first is
     * gone, "everything" is moved to the master at [out] (with a full tunnel); the ranges each master leads to stay
     * as they are. The address in that master's range then comes first, as kiwi-server's `exit_first` puts it: what
     * leaves for the Internet leaves from there, since a master drops what comes from another one's range. Names are
     * asked of that master only (with a split tunnel too): Android goes on asking one that is gone, and waits for it
     * some seconds each time (the owner's phone, 18 Dec 2026).
     */
    fun text(out: Int = exit): String {
        val home = exit
        val to = if (out in peers.indices) out else home
        val own = peers.getOrNull(to)?.allowed.orEmpty().filterNot { it in EVERYTHING }.mapNotNull { Range.parse(it) }
        fun inside(a: String) = Range.parse(a)?.let { r -> own.any { it.holds(r) } } == true
        val addresses = if (to == home) addresses else addresses.sortedBy { !inside(it) }
        val dns = when {
            one?.dns != null -> listOf(one.dns)
            // each master at its own address in the subnet: a name then has the same address whichever is asked
            one != null -> dns.map { d -> one.masters.indexOfFirst { it.dns == d }.let { i -> i to if (i < 0) d else one.masters[i].address } }
                .let { all -> if (to == home) all else all.filter { it.first == to }.ifEmpty { all } }.map { it.second }
            to == home -> dns
            else -> dns.filter { inside(it) }.ifEmpty { dns }
        }
        val allowed = allowedAt(to)
        return written(addresses, dns, peers.mapIndexed { i, peer -> peer.copy(allowed = allowed[i]) })
    }

    private fun written(addresses: List<String>, dns: List<String>, peers: List<WirePeer>): String = buildString {
        append("[Interface]\nPrivateKey = ").append(privateKey).append('\n')
        append("Address = ").append(addresses.joinToString(", ")).append('\n')
        if (dns.isNotEmpty()) append("DNS = ").append(dns.joinToString(", ")).append('\n')
        if (mtu != null) append("MTU = ").append(mtu).append('\n')
        peers.forEach { peer ->
            append("\n[Peer]\nPublicKey = ").append(peer.publicKey).append('\n')
            if (peer.presharedKey != null) append("PresharedKey = ").append(peer.presharedKey).append('\n')
            append("Endpoint = ").append(peer.endpoint).append('\n')
            if (peer.allowed.isNotEmpty()) append("AllowedIPs = ").append(peer.allowed.distinct().joinToString(", ")).append('\n')
            // so that a master is known to be there, or gone, without anything being sent
            append("PersistentKeepalive = ").append(peer.keepalive?.takeIf { it > 0 } ?: KEEPALIVE_SECONDS).append('\n')
        }
    }

    /**
     * Whether a gateway node can carry this phone at home ([HomeNode]): only with one address, and one for the names,
     * with every master. Without them Android would see another VPN there and end every connection.
     */
    val goesHome: Boolean get() = one?.dns != null

    /** The masters as they are at [out], and [node] at its own address alone: it is tried before anything goes through it. */
    fun trying(node: HomeNode, out: Int): String {
        check(goesHome)
        val allowed = allowedAt(out)
        return written(addresses, listOfNotNull(one?.dns), peers.mapIndexed { i, p -> p.copy(allowed = allowed[i]) } + peerOf(node, listOf(node.address + "/32")))
    }

    /**
     * At home: [node] carries all that the masters carry elsewhere, and no master is a peer. So nothing reaches one
     * past the node: a handshake of the phone's key tells it that the phone left.
     */
    fun athome(node: HomeNode): String {
        check(goesHome)
        return written(addresses, listOfNotNull(one?.dns), listOf(peerOf(node, outer(allowedAt(exit).flatten()))))
    }

    private fun peerOf(node: HomeNode, allowed: List<String>) = WirePeer(node.publicKey, node.presharedKey, node.lan, allowed, null)

    companion object {
        private val EVERYTHING = listOf("0.0.0.0/0", "::/0")
        private const val KEEPALIVE_SECONDS = 25

        /**
         * [ranges] without those that lie in another one of them, sorted: where they lead to one interface, that says the
         * same. Which of them a peer has changes at home, what Android is told does not.
         */
        fun outer(ranges: List<String>): List<String> {
            val all = ranges.mapNotNull { Range.parse(it) }.distinctBy { it.network() }
            return all.filter { a -> all.none { it !== a && it.covers(a) } }.map { it.network() }.sorted()
        }

        /**
         * Read a config as the control node or its QR code gives it (wg-quick's form). Only
         * what a tunnel is made of is taken: a line that would run a command is not even read.
         */
        fun parse(text: String): Wire {
            fun bad(): Nothing = throw KiwiException(Problem.NotAVpnConfig)
            var section = ""
            val own = mutableMapOf<String, MutableList<String>>()
            val peers = mutableListOf<MutableMap<String, MutableList<String>>>()
            for (raw in text.lineSequence()) {
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) continue
                if (line.startsWith("[")) {
                    section = line.lowercase()
                    if (section == "[peer]") peers += mutableMapOf<String, MutableList<String>>()
                    continue
                }
                val key = line.substringBefore('=', "").trim().lowercase()
                val values = line.substringAfter('=', "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (key.isEmpty() || values.isEmpty()) continue
                when (section) {
                    "[interface]" -> own.getOrPut(key) { mutableListOf() } += values
                    "[peer]" -> peers.last().getOrPut(key) { mutableListOf() } += values
                }
            }
            fun key(of: Map<String, List<String>>, name: String): String? = of[name]?.singleOrNull()?.also { if (!isKey(it)) bad() }
            val addresses = own["address"].orEmpty()
            if (addresses.isEmpty() || addresses.any { Range.parse(it) == null } || peers.isEmpty()) bad()
            return Wire(
                privateKey = key(own, "privatekey") ?: bad(),
                addresses = addresses,
                // a name among the name servers is a search domain: not for a phone
                dns = own["dns"].orEmpty().filter { Range.parse(it) != null },
                mtu = own["mtu"]?.singleOrNull()?.toIntOrNull()?.takeIf { it in 576..65535 },
                peers = peers.map { p ->
                    val endpoint = p["endpoint"]?.singleOrNull() ?: bad()
                    if (!Regex("(\\[[0-9a-fA-F:]+]|[A-Za-z0-9.-]+):[0-9]{1,5}").matches(endpoint)) bad()
                    val allowed = p["allowedips"].orEmpty()
                    if (allowed.any { Range.parse(it) == null }) bad()
                    WirePeer(
                        publicKey = key(p, "publickey") ?: bad(),
                        presharedKey = key(p, "presharedkey"),
                        endpoint = endpoint,
                        allowed = allowed.map { Range.parse(it)!!.network() },
                        keepalive = p["persistentkeepalive"]?.singleOrNull()?.toIntOrNull(),
                    )
                },
            )
        }

        /** A WireGuard key: 32 bytes in base64. */
        internal fun isKey(text: String): Boolean = try {
            Base64.getDecoder().decode(text).size == 32
        } catch (e: IllegalArgumentException) {
            false
        }

        /**
         * The master everything leaves through. [home] is the one the config names: it is used
         * whenever it answers. While it has not been heard of for [stale], another that has been
         * takes its place, and stays until [home] is back. [heard] is when each master last shook
         * hands, in milliseconds since 1970, or null.
         */
        fun exitFor(current: Int, home: Int, heard: List<Long?>, now: Long, stale: Long = STALE_MS): Int {
            fun there(i: Int) = heard.getOrNull(i)?.let { now - it <= stale } == true
            if (there(home)) return home
            if (there(current)) return current
            return heard.indices.firstOrNull { there(it) } ?: current
        }

        /** A master shakes hands at least every two minutes while anything is sent, the keepalive included. */
        const val STALE_MS = 180_000L

        /** The keys still to use beside [config]: only for masters [next] names, and only where they differ from the config's. */
        fun keysFor(config: Wire, next: List<NextKey>, keys: Map<String, String>): Map<String, String> =
            keys.filter { (from, to) ->
                from != to && config.peers.any { it.publicKey == from } &&
                    next.any { e -> setOf(e.old, e.new) == setOf(from, to) }
            }

        /**
         * The rotations known after the watch [said] some, where no config came with them: they are added, or take
         * the place of the one [known] of the same master, and none goes. A rotation that ended looks the same as one
         * cancelled, and [config] still has the old key: without the pair the phone could not reach that master any
         * more. The next login's look brings the config and clears them. One about no key of the config is no help.
         */
        fun learnt(config: Wire, known: List<NextKey>, said: List<NextKey>): List<NextKey> {
            val mine = config.peers.map { it.publicKey }.toSet()
            val fresh = said.filter { it.old in mine || it.new in mine }
            return known.filter { k -> fresh.none { it.address == k.address } } + fresh
        }

        /** `vpn_subnet` and `masters` as the device API gives them; null where one of them is missing or no address. */
        fun oneOf(subnet: String?, masters: List<Triple<String?, String?, String?>>, dns: String? = null, names: List<String?> = emptyList()): OneAddress? {
            if (subnet == null || Range.parse(subnet) == null || masters.isEmpty()) return null
            return OneAddress(
                subnet,
                masters.mapIndexed { i, (key, address, dns) ->
                    if (key == null || !isKey(key) || address == null || Range.parse(address) == null) return null
                    MasterAt(key, address, dns.orEmpty(), names.getOrNull(i).orEmpty())
                },
                dns?.takeIf { it.isNotEmpty() },
            )
        }

        /** [vpn_next] as the device API gives it: entries with an address and two WireGuard keys; anything else is left out. */
        fun nextOf(entries: List<Triple<String?, String?, String?>>): List<NextKey> = entries.mapNotNull { (address, old, new) ->
            if (address == null || old == null || new == null || old == new) return@mapNotNull null
            if (!isKey(old) || !isKey(new) || Range.parse(address) == null) return@mapNotNull null
            NextKey(address, old, new)
        }
    }
}

/** An address or a range of them (`10.8.0.0/16`), read without asking anyone for a name. */
internal class Range private constructor(private val bytes: ByteArray, private val bits: Int) {
    /** The range with its first address: `10.8.0.5/16` is `10.8.0.0/16`. */
    fun network(): String {
        if (bits == 0) return if (bytes.size == 4) "0.0.0.0/0" else "::/0"
        val first = bytes.copyOf()
        for (i in first.indices) {
            val keep = (bits - i * 8).coerceIn(0, 8)
            first[i] = (first[i].toInt() and (0xff shl (8 - keep))).toByte()
        }
        return InetAddress.getByAddress(first).hostAddress + "/" + bits
    }

    /** Whether [other]'s address lies in this range. */
    fun holds(other: Range): Boolean {
        if (other.bytes.size != bytes.size) return false
        for (i in bytes.indices) {
            val keep = (bits - i * 8).coerceIn(0, 8)
            val mask = 0xff shl (8 - keep) and 0xff
            if ((bytes[i].toInt() and mask) != (other.bytes[i].toInt() and mask)) return false
        }
        return true
    }

    /** Whether all of [other] lies in this range. */
    fun covers(other: Range): Boolean = bits <= other.bits && holds(other)

    /** The address alone as a range of one. */
    override fun toString(): String = InetAddress.getByAddress(bytes).hostAddress + "/" + bytes.size * 8

    companion object {
        fun parse(text: String): Range? {
            val address = text.substringBefore('/')
            // only an address as numbers: anything else would be asked of a name server
            val v4 = Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}").matches(address)
            if (!v4 && !(':' in address && Regex("[0-9a-fA-F:.]+").matches(address))) return null
            val bytes = try {
                InetAddress.getByName(address).address
            } catch (e: Exception) {
                return null
            }
            val bits = if ('/' in text) text.substringAfter('/').toIntOrNull() ?: return null else bytes.size * 8
            return if (bits in 0..bytes.size * 8) Range(bytes, bits) else null
        }
    }
}

/**
 * The phone's VPN as it rests on the phone: the config as the control node made it, the sum
 * the control node gave with it (a look there tells whether the config changed), the device's
 * name on the control node, whether the owner wants it on, and the master everything leaves
 * through while the config's own is gone (null: the config's own). With [home] the VPN is on by
 * itself, by where the phone is ([ByItself]), and [on] follows that. The config holds the
 * phone's WireGuard key: the app keeps this sealed.
 */
data class VpnKept(
    val config: String,
    val name: String = "",
    val sum: String = "",
    val on: Boolean = false,
    val exit: Int? = null,
    val home: Home? = null,
    /** The masters whose WireGuard key is being rotated, as the control node last said. */
    val next: List<NextKey> = emptyList(),
    /** A master's key taken in place of the config's while it is rotated: the config's key to the one used. */
    val keys: Map<String, String> = emptyMap(),
    /** What the control node said of the masters where the phone has one address with all of them ([OneAddress]). */
    val one: OneAddress? = null,
    /** The network's domain, once a login said it: a master is asked in it whether it stops ([Leaving]). */
    val domain: String = "",
) {
    override fun toString(): String = "VpnKept($name, sum $sum, exit $exit, on $on, by itself ${home != null}, ${keys.size} key(s) followed)"

    /** The config as the tunnel uses it: with the masters' keys followed through a rotation. */
    fun wire(): Wire = Wire.parse(config).with(one).withKeys(keys)

    fun json(): String = JsonObject(
        listOfNotNull(
            "config" to JsonPrimitive(config),
            "name" to JsonPrimitive(name),
            "sum" to JsonPrimitive(sum),
            "on" to JsonPrimitive(on),
            exit?.let { "exit" to JsonPrimitive(it) },
            home?.let { "home" to JsonPrimitive(it.name) },
            home?.let { "home_ca" to JsonPrimitive(it.caPem) },
            home?.takeIf { it.domain.isNotEmpty() }?.let { "home_domain" to JsonPrimitive(it.domain) },
            domain.takeIf { it.isNotEmpty() }?.let { "domain" to JsonPrimitive(it) },
            next.takeIf { it.isNotEmpty() }?.let { n ->
                "next" to kotlinx.serialization.json.JsonArray(n.map { e -> JsonObject(mapOf("address" to JsonPrimitive(e.address), "old" to JsonPrimitive(e.old), "new" to JsonPrimitive(e.new))) })
            },
            one?.let { o ->
                "one" to JsonObject(
                    mapOf(
                        "vpn_subnet" to JsonPrimitive(o.subnet),
                        "vpn_dns" to JsonPrimitive(o.dns),
                        "masters" to kotlinx.serialization.json.JsonArray(
                            o.masters.map { m -> JsonObject(mapOf("public_key" to JsonPrimitive(m.key), "address" to JsonPrimitive(m.address), "dns" to JsonPrimitive(m.dns), "name" to JsonPrimitive(m.name))) },
                        ),
                    ),
                )
            },
            keys.takeIf { it.isNotEmpty() }?.let { k -> "keys" to JsonObject(k.mapValues { JsonPrimitive(it.value) }) },
        ).toMap(),
    ).toString()

    companion object {
        /** The masters where the phone has one address with all of them, as `GET /api/devices/{name}` says them; null from an older control node. */
        fun oneOf(said: JsonObject): OneAddress? {
            val masters = (said["masters"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            return Wire.oneOf(
                said.text("vpn_subnet"),
                masters.map { Triple(it.text("public_key"), it.text("address"), it.text("dns")) },
                said.text("vpn_dns"),
                masters.map { it.text("name") },
            )
        }

        /** What was kept, or null when it cannot be read. */
        fun parse(json: String): VpnKept? = try {
            val kept = Json.parseToJsonElement(json).jsonObject
            VpnKept(
                config = kept.text("config")!!,
                name = kept.text("name").orEmpty(),
                sum = kept.text("sum").orEmpty(),
                on = (kept["on"] as? JsonPrimitive)?.content == "true",
                exit = (kept["exit"] as? JsonPrimitive)?.content?.toIntOrNull(),
                home = kept.text("home")?.let { name -> kept.text("home_ca")?.let { ca -> Home(name, ca, kept.text("home_domain").orEmpty()) } },
                next = Wire.nextOf(
                    (kept["next"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                        .map { Triple(it.text("address"), it.text("old"), it.text("new")) },
                ),
                keys = (kept["keys"] as? JsonObject).orEmpty().mapNotNull { (k, v) -> (v as? JsonPrimitive)?.content?.let { k to it } }.toMap(),
                one = (kept["one"] as? JsonObject)?.let(::oneOf),
                domain = kept.text("domain").orEmpty(),
            ).let { it.copy(keys = Wire.keysFor(Wire.parse(it.config), it.next, it.keys)) }.also { it.wire() }
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * Whether a master whose WireGuard key is being rotated has gone silent, as the machines' agents
 * tell it (kiwi-server 591): then its other key is tried. Measured on a clock that stands still
 * while the phone sleeps ([note]'s `now`: Android's uptime), and only while the phone has a
 * network: a handshake that did not come for [stale] of that, by the key in use. A key that did
 * not answer either waits twice as long before the next try (at most [most]); one that answers
 * starts over. Kept across the tunnel's restarts.
 */
class Silence(private val stale: Long = Wire.STALE_MS, private val most: Long = 15 * 60_000L) {
    private class Mark(val handshake: Long?, val since: Long, val wait: Long)

    private val marks = mutableMapOf<String, Mark>()

    /**
     * What each master ([keys] in use, [heard]: its last handshake) showed at [now]. The masters
     * [next] names that are silent long enough: their index and the key each takes.
     */
    @Synchronized
    fun note(keys: List<String>, heard: List<Long?>, next: List<NextKey>, now: Long, online: Boolean): List<Pair<Int, String>> {
        val due = mutableListOf<Pair<Int, String>>()
        keys.forEachIndexed { i, k ->
            val h = heard.getOrNull(i)
            val before = marks[k]
            val mark = when {
                // no network: nothing is heard from anyone, and that says nothing of the master
                !online -> Mark(h, now, before?.wait ?: stale)
                before == null -> Mark(h, now, stale)
                // it shook hands: it answers with this key
                before.handshake != h && h != null -> Mark(h, now, stale)
                else -> before
            }
            marks[k] = mark
            val e = next.firstOrNull { it.old == k || it.new == k } ?: return@forEachIndexed
            if (online && now - mark.since >= mark.wait) due += i to if (k == e.new) e.old else e.new
        }
        return due
    }

    /** [from] was given up for [to]: [to] is tried from [now] on, and if it stays silent, waits twice as long. */
    @Synchronized
    fun swapped(from: String, to: String, now: Long) {
        val wait = ((marks[from]?.wait ?: stale) * 2).coerceAtMost(most)
        marks.remove(from)
        marks[to] = Mark(null, now, wait)
    }
}
