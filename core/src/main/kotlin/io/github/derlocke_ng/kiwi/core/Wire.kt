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

/** A WireGuard config: the phone's key, its addresses and name servers, and the masters. */
data class Wire(
    val privateKey: String,
    val addresses: List<String>,
    val dns: List<String>,
    val mtu: Int?,
    val peers: List<WirePeer>,
) {
    /** Never the key, wherever this is written out. */
    override fun toString(): String = "Wire(${addresses.joinToString()}; ${peers.joinToString { it.endpoint }})"

    /** What the config sends through the tunnel: everything when a master takes all that no range names. */
    val through: Through
        get() = if (peers.any { p -> p.allowed.any { it in EVERYTHING } }) Through.Everything else Through.Network

    /** The master the config sends everything through; the first where it sends only the network. */
    val exit: Int
        get() = peers.indexOfFirst { p -> p.allowed.any { it in EVERYTHING } }.coerceAtLeast(0)

    /**
     * The config the tunnel is started with: as the control node made it. Only where everything
     * goes through the tunnel and the master it leaves through is gone, "everything" is moved
     * to the master at [out]; the ranges each master leads to stay as they are.
     */
    fun text(out: Int = exit): String {
        val home = exit
        val to = if (out in peers.indices && through == Through.Everything) out else home
        val allowed = peers.mapIndexed { i, peer ->
            when {
                to == home -> peer.allowed
                i == home -> peer.allowed.filterNot { it in EVERYTHING }
                i == to -> peer.allowed + peers[home].allowed.filter { it in EVERYTHING }
                else -> peer.allowed
            }
        }
        return buildString {
            append("[Interface]\nPrivateKey = ").append(privateKey).append('\n')
            append("Address = ").append(addresses.joinToString(", ")).append('\n')
            if (dns.isNotEmpty()) append("DNS = ").append(dns.joinToString(", ")).append('\n')
            if (mtu != null) append("MTU = ").append(mtu).append('\n')
            peers.forEachIndexed { i, peer ->
                append("\n[Peer]\nPublicKey = ").append(peer.publicKey).append('\n')
                if (peer.presharedKey != null) append("PresharedKey = ").append(peer.presharedKey).append('\n')
                append("Endpoint = ").append(peer.endpoint).append('\n')
                if (allowed[i].isNotEmpty()) append("AllowedIPs = ").append(allowed[i].distinct().joinToString(", ")).append('\n')
                // so that a master is known to be there, or gone, without anything being sent
                append("PersistentKeepalive = ").append(peer.keepalive?.takeIf { it > 0 } ?: KEEPALIVE_SECONDS).append('\n')
            }
        }
    }

    companion object {
        private val EVERYTHING = listOf("0.0.0.0/0", "::/0")
        private const val KEEPALIVE_SECONDS = 25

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
        private fun isKey(text: String): Boolean = try {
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
) {
    override fun toString(): String = "VpnKept($name, sum $sum, exit $exit, on $on, by itself ${home != null})"

    fun wire(): Wire = Wire.parse(config)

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
        ).toMap(),
    ).toString()

    companion object {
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
            ).also { it.wire() }
        } catch (e: Exception) {
            null
        }
    }
}
