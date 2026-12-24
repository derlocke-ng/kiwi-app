package io.github.derlocke_ng.kiwi.core

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/*
 * The phone at home (kiwi-server, docs/design/pc-at-home.md): the site's gateway node is the other end of its VPN, over
 * the LAN. The phone keeps its one address, so its connections go on. WireGuard takes an address from one peer only: each
 * master gives the phone's to that node, for a ticket the control node signed.
 */

/**
 * A gateway node of the network: its VPN [address], and where it listens in its LAN ([lan], `ADDRESS:PORT`). Its key is the
 * proof that it is there; which Wi-Fi it is, or whose router, counts for nothing.
 */
data class HomeNode(val name: String, val publicKey: String, val presharedKey: String, val address: String, val lan: String) {
    /** Never the key, wherever this is written out. */
    override fun toString(): String = "HomeNode($name at $lan)"
}

/** The control node's word to the master asked at [ask]: until [until] (seconds since 1970), [phone] may be at one of [nodes]. */
data class Ticket(val ask: String, val phone: String, val until: Long, val nodes: List<String>, val signature: String) {
    /** What the master is told: the node the phone goes to, and the ticket. */
    fun line(node: HomeNode): String = "${node.address} $phone $until ${nodes.joinToString(",")} $signature"

    override fun toString(): String = "Ticket($phone at $ask until $until)"
}

/** What a master said to a ticket: for how many [seconds] the phone's address is at the node, or [no], its word why not. */
data class Handed(val seconds: Long? = null, val no: String = "")

object AtHome {
    const val PORT = 51826

    // where a LAN's addresses lie: the phone is never told to connect to an address of the Internet as a node at home
    private val LANS = listOf("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "100.64.0.0/10").map { Range.parse(it)!! }
    private val IP = Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}")
    private val NAME = Regex("[A-Za-z0-9][A-Za-z0-9-]{0,62}")

    private fun address(text: String): Range? = text.takeIf { IP.matches(it) }?.let { Range.parse(it) }

    /**
     * The gateway nodes among the lines `NAME PUBLIC-KEY - VPN-ADDRESS[,OTHER] LAN-ADDRESS:PORT ROUTER`. The third field is
     * the place of the pre-shared key, which is never sent: both sides work it out ([psk], by the node's public key).
     * One without the sixth field is a node that carries nobody; a line that is none is left out.
     */
    fun nodes(text: String, psk: (publicKey: String) -> String): List<HomeNode> = text.lineSequence().mapNotNull { line ->
        val f = line.trim().split(Regex("\\s+"))
        if (f.size != 6 || !NAME.matches(f[0]) || !Wire.isKey(f[1]) || f[2] != "-") return@mapNotNull null
        val vpn = f[3].substringBefore(',')
        val lan = address(f[4].substringBeforeLast(':', "")) ?: return@mapNotNull null
        val port = f[4].substringAfterLast(':').toIntOrNull()
        if (address(vpn) == null || port == null || port !in 1..65535 || LANS.none { it.holds(lan) }) return@mapNotNull null
        HomeNode(f[0], f[1], psk(f[1]), vpn, f[4])
    }.distinctBy { it.name }.toList()

    /** The tickets among the lines `home ASK PHONE UNTIL NODES SIGNATURE`. */
    fun tickets(text: String): List<Ticket> = text.lineSequence().mapNotNull { line ->
        val f = line.trim().split(Regex("\\s+"))
        if (f.size != 6 || f[0] != "home" || !Regex("[1-9][0-9]{9}").matches(f[3]) || !Regex("[0-9a-f]{64}").matches(f[5])) return@mapNotNull null
        val nodes = f[4].split(',')
        if (address(f[1]) == null || address(f[2]) == null || nodes.any { address(it) == null }) return@mapNotNull null
        Ticket(f[1], f[2], f[3].toLong(), nodes, f[5])
    }.toList()

    /** The nodes that may be at the LAN the phone is on: [cards], its addresses there with their prefix (`192.168.1.23/24`). */
    fun near(nodes: List<HomeNode>, cards: List<String>): List<HomeNode> = nodes.filter { anyNear(listOf(it.lan), cards) }

    /** The same for where nodes listen, `ADDRESS:PORT` alone. */
    fun anyNear(lans: Collection<String>, cards: List<String>): Boolean {
        val here = cards.mapNotNull { c -> Range.parse(c)?.takeIf { r -> LANS.any { it.holds(r) } } }
        return lans.any { lan -> Range.parse(lan.substringBeforeLast(':'))?.let { at -> here.any { it.holds(at) } } == true }
    }

    /** The ticket for [master] that takes [phone] to [node] at [now] (seconds since 1970), the one that lasts longest; null: none. */
    fun ticketFor(tickets: List<Ticket>, master: MasterAt, node: HomeNode, phone: String, now: Long): Ticket? = tickets.filter {
        (it.ask == master.dns || it.ask == master.address) && it.phone == phone && node.address in it.nodes && it.until > now + SPARE
    }.maxByOrNull { it.until }

    /** So many seconds a ticket has left at least when it is handed over. */
    private const val SPARE = 30

    /** [ticket] handed to a master at its VPN address [server], from the phone's own ([Wire.Ask]); null where it does not answer. Blocks. */
    fun hand(server: String, from: String?, ticket: Ticket, node: HomeNode, port: Int = PORT, wait: Int = 3_000): Handed? = try {
        Socket().use { s ->
            if (from != null) s.bind(InetSocketAddress(InetAddress.getByName(from), 0))
            s.soTimeout = wait
            s.connect(InetSocketAddress(InetAddress.getByName(server), port), wait)
            s.getOutputStream().apply { write((ticket.line(node) + "\n").toByteArray()); flush() }
            answer(s.getInputStream())
        }
    } catch (e: IOException) {
        null
    }

    /** One short line, whatever else comes. */
    private fun answer(from: java.io.InputStream): Handed? {
        val line = StringBuilder()
        while (line.length < 64) {
            val c = from.read()
            if (c < 0 || c == '\n'.code) break
            line.append(c.toChar())
        }
        val said = line.toString().trim().split(' ')
        return when {
            said[0] == "ok" -> said.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0 }?.let { Handed(seconds = it) }
            said[0] == "no" -> Handed(no = said.drop(1).joinToString(" "))
            else -> null
        }
    }
}

/** What the control node says of home to this phone: every gateway node of the network, and the tickets for the masters. */
data class NearSaid(val nodes: List<HomeNode>, val tickets: List<Ticket>)

/**
 * The question for the nodes at home and the tickets (`GET /api/device/near`). The phone proves itself with a pre-shared
 * key of its config, so it can ask with Kiwi locked, and without being a controller. The answer is signed with the same
 * key and holds no secret: the connection need not be checked against the network's CA.
 */
class NearAsk(private val publicKey: String, presharedKey: String, private val now: () -> Long = { System.currentTimeMillis() / 1000 }) {
    private val shared = Base64.getDecoder().decode(presharedKey)
    private val key = hmac(shared, "kiwi-near")

    /** The headers of one question, by its [nonce]. */
    internal fun headers(nonce: String): Map<String, String> = now().toString().let { at ->
        mapOf(
            "X-Kiwi-Key" to publicKey, "X-Kiwi-Time" to at, "X-Kiwi-Nonce" to nonce,
            "X-Kiwi-Sign" to hex(hmac(key, "kiwi-near-ask\n$publicKey\n$at\n$nonce")),
        )
    }

    /** Whether [signature] is the control node's over this [body], for the question with this [nonce]. */
    internal fun signed(body: ByteArray, signature: String, nonce: String): Boolean {
        val own = hex(hmac(key, "kiwi-near-answer\n$nonce\n" + hex(MessageDigest.getInstance("SHA-256").digest(body))))
        return MessageDigest.isEqual(own.toByteArray(), signature.toByteArray())
    }

    /** The pre-shared key this phone has with the node of this public key. */
    internal fun psk(node: String): String = Base64.getEncoder().encodeToString(hmac(shared, "kiwi-near-psk\n$node"))

    /** Asked over [api]; null where the control node has no such answer for this phone. Blocks. [KiwiException] */
    fun ask(api: ControlApi): NearSaid? {
        val nonce = hex(ByteArray(16).also { SecureRandom().nextBytes(it) })
        val got = api.signed("/api/device/near", headers(nonce))
        if (got.status == 503 || got.status in 502..504) throw KiwiException(Problem.NoAnswer)
        // an older control node, a phone it does not take, or an answer nobody signed: the masters, as before
        if (got.status != 200 || !signed(got.body, got.signature, nonce)) return null
        val text = got.body.toString(Charsets.UTF_8)
        return NearSaid(AtHome.nodes(text, ::psk), AtHome.tickets(text))
    }

    companion object {
        /** So often the phone asks, at home and away: a ticket lasts an hour. */
        const val EVERY_MS = 10 * 60_000L

        /** For the phone of this config; null where no master has a pre-shared key with it. */
        fun of(wire: Wire): NearAsk? = wire.peers.firstNotNullOfOrNull { it.presharedKey }?.let { NearAsk(WireKey.publicOf(wire.privateKey), it) }

        private fun hmac(key: ByteArray, text: String): ByteArray =
            Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(text.toByteArray())

        private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    }
}
