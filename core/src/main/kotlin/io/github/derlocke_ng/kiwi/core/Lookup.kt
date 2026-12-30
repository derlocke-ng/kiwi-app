package io.github.derlocke_ng.kiwi.core

import okhttp3.Dns
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.UnknownHostException
import java.security.SecureRandom
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The phone's resolver answered, but with no address at all (0.0.0.0), and nobody else knew the name. */
class BlankAddressException(host: String) : IOException("the phone's resolver gave a blank address for $host")

/**
 * Finds the address of a name. First the phone's own resolver ([own]). Where that gives nothing, or
 * the blank address, the DNS servers of the networks the phone is on ([servers]) are asked directly, as a
 * browser does: on some phones the resolver does not answer apps for names of the network.
 *
 * Whatever address comes out, the connection is still checked against the fleet's CA and the
 * name, so a wrong answer leads nowhere.
 *
 * With [networkFirst], for the pages of the network: a name outside its private domain has an
 * address inside the network (which its own DNS and the VPN's give) and one on the Internet
 * (which every other DNS server gives). All the DNS servers and the phone's resolver are
 * asked, and the addresses inside a network come first: they are the network's own word.
 */
class Lookup(
    private val own: (String) -> Array<InetAddress> = InetAddress::getAllByName,
    private val servers: () -> List<InetAddress> = { emptyList() },
    private val networkFirst: Boolean = false,
    private val ask: (name: String, server: InetAddress) -> List<InetAddress> = { name, server -> DnsQuery.addresses(name, server) },
    /** Where a name is also reached: the control node at its LAN address (kiwi-server 711). */
    val beside: Beside = Beside(),
    private val noSuch: (name: String, server: InetAddress) -> Boolean = { name, server -> DnsQuery.noSuch(name, server) },
) : Dns {
    /** The same lookup for the control page's possible new name [name]: at home it is reached where [was], its name before, is. */
    internal fun alsoFor(was: String, name: String): Lookup {
        val there = beside.addresses[was.lowercase().trimEnd('.')].orEmpty()
        val also = Beside().apply { sockets = beside.sockets; addresses = if (there.isEmpty()) emptyMap() else mapOf(name.lowercase().trimEnd('.') to there) }
        return Lookup(own, servers, networkFirst, ask, also, noSuch)
    }

    /**
     * Whether a DNS server inside a network says that there is no [name] ("no such name", not: no answer). Only for a phone that is on the
     * network: any other DNS server says so of every private name. Blocks, a few seconds at most.
     */
    fun gone(name: String): Boolean = servers().filter { it.isInside() }.any { server -> runCatching { noSuch(name, server) }.getOrDefault(false) }

    /** The same lookup, asking the networks' DNS servers first. */
    fun networkFirst(): Lookup = Lookup(own, servers, true, ask, beside, noSuch)

    /**
     * The name's addresses, then those it is also reached at: OkHttp tries them in order, so the LAN address
     * comes in where the VPN's path gives no connection; alone where the name gives no address at all.
     * The connection is checked against the network's CA and the name the same, whatever the address.
     *
     * Where such an address is known the name is not waited for: with every master silent the VPN's own name server is
     * too, and the phone's resolver asks it for longer than whoever wants to know has patience. Kiwi stood at home, over
     * the Wi-Fi of a control node that answered, and said it did not (27 Dec 2026). The name's last answer stands in.
     */
    override fun lookup(hostname: String): List<InetAddress> {
        val also = beside.addresses[hostname.lowercase().trimEnd('.')].orEmpty()
        if (also.isEmpty()) return found(hostname)
        val asked = java.util.concurrent.FutureTask { found(hostname).also { beside.last = hostname to it } }
        Thread(asked, "kiwi-lookup").apply { isDaemon = true }.start()
        val names = try {
            asked.get(NAME_WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            // (it goes on, and its answer is there for the next time)
            beside.last?.takeIf { it.first == hostname }?.second.orEmpty()
        } catch (e: java.util.concurrent.ExecutionException) {
            if (e.cause !is IOException) throw e
            emptyList()
        } catch (e: InterruptedException) {
            // (who asked no longer waits: said as the network's own faults are, which every caller knows)
            Thread.currentThread().interrupt()
            throw java.io.InterruptedIOException("the lookup was given up")
        }
        return (names + also).distinct()
    }

    private fun found(hostname: String): List<InetAddress> {
        // an address is no name to ask anyone about
        val name = !Regex("[0-9.]+").matches(hostname) && ':' !in hostname
        if (networkFirst && name) return everyAnswer(hostname)
        var blank = false
        try {
            val all = own(hostname)
            val real = all.filterNot { it.isAnyLocalAddress }
            if (real.isNotEmpty()) return real
            blank = all.isNotEmpty()
        } catch (e: UnknownHostException) {
            // ask the servers
        }
        if (!networkFirst && name) asked(hostname)?.let { return it }
        if (blank) throw BlankAddressException(hostname)
        throw UnknownHostException(hostname)
    }

    /** What every DNS server and the phone's resolver say, the addresses inside a network first. */
    private fun everyAnswer(hostname: String): List<InetAddress> {
        val asking = Executors.newCachedThreadPool { work -> Thread(work, "kiwi-lookup").apply { isDaemon = true } }
        val found = try {
            val questions = servers().map { server -> Callable { ask(hostname, server) } } + Callable { own(hostname).toList() }
            asking.invokeAll(questions, ALL_ANSWERS_MS, TimeUnit.MILLISECONDS).flatMap { answer ->
                try {
                    answer.get()
                } catch (e: Exception) {
                    emptyList() // this one did not know, or was too slow
                }
            }
        } finally {
            asking.shutdownNow()
        }
        val real = found.filterNot { it.isAnyLocalAddress }.distinct()
        if (real.isEmpty()) throw if (found.isEmpty()) UnknownHostException(hostname) else BlankAddressException(hostname)
        return real.sortedBy { if (it.isInside()) 0 else 1 }
    }

    /** What the first DNS server that knows the name says, or null. */
    private fun asked(hostname: String): List<InetAddress>? {
        for (server in servers()) {
            val found = try {
                ask(hostname, server)
            } catch (e: IOException) {
                emptyList()
            }
            if (found.isNotEmpty()) return found
        }
        return null
    }
}

/**
 * Addresses a name is also reached at, beside what the name gives: the control node's static LAN address
 * (`GET /api/control/where`), for when the VPN's path fails at home. [sockets] makes a socket for one of them:
 * on a phone, bound to its Wi-Fi, since a VPN may carry the LAN's own range too.
 */
class Beside {
    @Volatile
    var addresses: Map<String, List<InetAddress>> = emptyMap()

    @Volatile
    var sockets: javax.net.SocketFactory? = null

    /** What the name gave the last time it was found, for a name server that takes long. */
    @Volatile
    internal var last: Pair<String, List<InetAddress>>? = null

    /** Whether [address] is one of them. */
    fun has(address: InetAddress?): Boolean = address != null && addresses.values.any { address in it }

    /** [lan] for [name], literal addresses only: nothing here is ever looked up. */
    fun set(name: String, lan: List<String>) {
        val found = lan.filter { LITERAL.matches(it) || (':' in it && IPV6.matches(it)) }
            .mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
        addresses = if (found.isEmpty()) emptyMap() else mapOf(name.lowercase().trimEnd('.') to found)
    }

    private companion object {
        val LITERAL = Regex("\\d{1,3}(\\.\\d{1,3}){3}")
        val IPV6 = Regex("[0-9A-Fa-f:.]+")
    }
}

/** An address inside a network and not on the Internet: 10/8, 172.16/12, 192.168/16, 100.64/10, fc00::/7. */
internal fun InetAddress.isInside(): Boolean {
    val b = address
    return isSiteLocalAddress ||
        (b.size == 4 && b[0] == 100.toByte() && (b[1].toInt() and 0xc0) == 64) ||
        (b.size == 16 && (b[0].toInt() and 0xfe) == 0xfc)
}

private const val ALL_ANSWERS_MS = 4000L

/** How long the control node's name is waited for where its LAN address is known. */
private const val NAME_WAIT_MS = 2000L

/** One question to one DNS server over UDP: the IPv4 addresses of a name. */
internal object DnsQuery {
    private const val A = 1
    private const val IN = 1
    private const val TIMEOUT_MS = 3000

    /** [bind] ties the socket to one of the phone's networks before anything is sent. */
    fun addresses(
        name: String,
        server: InetAddress,
        port: Int = 53,
        /** The phone's own address to ask from; null: the system's choice. */
        from: InetAddress? = null,
        timeout: Int = TIMEOUT_MS,
        bind: (DatagramSocket) -> Unit = {},
    ): List<InetAddress> = asked(name, server, port, from, timeout, bind) { id, packet -> answers(id, name, packet) } ?: emptyList()

    /** Whether [server] says that the name does not exist (NXDOMAIN); any other answer, or none, is no such word. */
    fun noSuch(name: String, server: InetAddress, port: Int = 53): Boolean =
        asked(name, server, port, null, TIMEOUT_MS, {}) { id, packet ->
            packet.size >= 4 && (packet[0].toInt() and 0xff shl 8 or (packet[1].toInt() and 0xff)) == id && packet[2].toInt() and 0x80 != 0 && packet[3].toInt() and 0x0f == 3
        } ?: false

    private fun <T> asked(
        name: String, server: InetAddress, port: Int, from: InetAddress?, timeout: Int, bind: (DatagramSocket) -> Unit, read: (id: Int, packet: ByteArray) -> T,
    ): T? {
        val id = SecureRandom().nextInt(0x10000)
        val question = question(id, name)
        (if (from != null) DatagramSocket(0, from) else DatagramSocket()).use { socket ->
            bind(socket)
            socket.soTimeout = timeout
            socket.send(DatagramPacket(question, question.size, server, port))
            val packet = DatagramPacket(ByteArray(1500), 1500)
            socket.receive(packet)
            // only what the server we asked sent counts
            if (packet.address != server || packet.port != port) return null
            return read(id, packet.data.copyOf(packet.length))
        }
    }

    fun question(id: Int, name: String): ByteArray {
        val out = ByteArrayOutputStream()
        fun short(v: Int) {
            out.write(v shr 8 and 0xff)
            out.write(v and 0xff)
        }
        short(id)
        short(0x0100)   // a question, recursion wanted
        short(1)        // one question
        short(0)
        short(0)
        short(0)
        for (label in name.trimEnd('.').split('.')) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            if (bytes.isEmpty() || bytes.size > 63) throw IOException("not a name: $name")
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0)
        short(A)
        short(IN)
        return out.toByteArray()
    }

    /** The addresses in an answer to question [id], named [name] or what it is an alias of. Nothing when it is no such answer. */
    fun answers(id: Int, name: String, packet: ByteArray): List<InetAddress> = try {
        val data = DataInputStream(packet.inputStream())
        val gotId = data.readUnsignedShort()
        val flags = data.readUnsignedShort()
        val questions = data.readUnsignedShort()
        val answers = data.readUnsignedShort()
        data.skipBytes(4)
        val isAnswer = flags and 0x8000 != 0
        val failed = flags and 0x000f != 0
        if (gotId != id || !isAnswer || failed) {
            emptyList()
        } else {
            repeat(questions) {
                skipName(data)
                data.skipBytes(4)
            }
            val found = mutableListOf<InetAddress>()
            repeat(answers) {
                skipName(data)
                val type = data.readUnsignedShort()
                val kind = data.readUnsignedShort()
                data.skipBytes(4)
                val length = data.readUnsignedShort()
                val value = ByteArray(length).also(data::readFully)
                if (type == A && kind == IN && length == 4) found += InetAddress.getByAddress(name, value)
            }
            found.filterNot { it.isAnyLocalAddress }
        }
    } catch (e: IOException) {
        // cut short, or not DNS at all
        emptyList()
    }

    /** A name in a packet: labels up to an empty one, or up to a pointer to the rest. */
    private fun skipName(data: DataInputStream) {
        while (true) {
            val length = data.readUnsignedByte()
            if (length == 0) return
            if (length and 0xc0 == 0xc0) {
                data.skipBytes(1)
                return
            }
            if (data.skipBytes(length) != length) throw IOException("a name runs past the packet")
        }
    }
}
