package io.github.derlocke_ng.kiwi.core

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.Identity
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64

/** What a machine's boot system shows at an address. */
enum class BootShows {
    /** Its boot system answers with the key on record: it waits for its password. */
    Waits,

    /** Something answers with another key: never sent the password (reinstalled, or not that machine). */
    OtherKey,

    /** Nothing answers there: it is up already, off, or not on this LAN. */
    Silent,

    /** Its boot system has no post-quantum key exchange: the password is not sent (an older dropbear). */
    OldKex,
}

/** How an unlock ended. */
sealed interface Unlocked {
    /** The password taken: its boot system went away, the machine boots on. */
    data object Opened : Unlocked

    /** Another key than the one on record: the password was not sent. */
    data object OtherKey : Unlocked

    /** Nothing answers at its addresses on this LAN. */
    data object Silent : Unlocked

    /** Its boot system does not take this phone's key (not written there yet). */
    data object NotLetIn : Unlocked

    /** What the phone keeps for it (its key, the kit) could not be read now: nothing was sent. */
    data object KeyUnread : Unlocked

    /** It took the password and still waits: the password was refused. [said] is what it said. */
    data class Refused(val said: String) : Unlocked

    /** The key on record is unknown: the machine was never applied with its boot system's key seen. */
    data object NoKeyOnRecord : Unlocked

    /** Its boot system has no post-quantum key exchange: the password was not sent. */
    data object OldKex : Unlocked
}

/**
 * Open a machine that waits at boot, as `kiwi-server unlock` does for a Debian or Armbian one (kiwi-server's
 * docs/design/unlock-kit.md): SSH to its boot system, its host key checked against the one on record (another:
 * stop, the password is never sent), logged in as root with this phone's key, the command `unlock`, the LUKS
 * password on its standard input without a line end. Done when its boot system goes away.
 *
 * Every socket comes from its [Way]: at home tied to the Wi-Fi, since a boot system has no VPN; from elsewhere into
 * the VPN, to a master that passes the bytes on to the tunnel the boot system opened there. Either way this is the
 * same SSH session with the boot system itself, its host key the one on record.
 */
object DiskUnlock {
    /** A way to a boot system: an address, its port there, and sockets that go that way. */
    class Way(val address: InetAddress, val port: Int, val socket: () -> Socket = { Socket() })

    /** Whether [machine]'s boot system waits at the end of [way]. Logs in to nothing. */
    fun shows(machine: KitMachine, way: Way): BootShows = shows(machine.copy(port = way.port), way.address, way.socket)

    /**
     * Send [password] to [machine]'s boot system by the first of [ways] where it waits. One that shows another key
     * gets nothing, and the next is tried. [onSent]: the way the password went.
     */
    fun unlock(machine: KitMachine, ways: List<Way>, key: SshKey, password: String, goneWithinMs: Long = GONE_MS, onSent: (Way) -> Unit = {}): Unlocked {
        val met = mutableListOf<Unlocked>()
        for (way in ways) {
            val ended = unlock(machine.copy(port = way.port), listOf(way.address), key, password, way.socket, goneWithinMs)
            if (ended !in NOT_SENT) {
                onSent(way)
                return ended
            }
            met += ended
        }
        return NOT_SENT.firstOrNull { it in met } ?: Unlocked.Silent
    }

    /** What ends a way before anything was sent, the weightiest first. */
    private val NOT_SENT = listOf(Unlocked.NoKeyOnRecord, Unlocked.OtherKey, Unlocked.OldKex, Unlocked.Silent)

    /** Whether [machine]'s boot system waits at [address]. Logs in to nothing. */
    fun shows(machine: KitMachine, address: InetAddress, socket: () -> Socket = { Socket() }): BootShows {
        val onRecord = blobOf(machine.hostKey) ?: return BootShows.Silent
        val seen = Seen()
        val session = session(machine, address, socket, seen, onRecord, null)
        try {
            session.connect(CONNECT_MS)
        } catch (e: JSchException) {
            // no key of ours offered: the login fails once the key exchange told what it is
            if (seen.key == null && isOldKex(e)) return BootShows.OldKex
        } finally {
            session.disconnect()
        }
        val shown = seen.key ?: return BootShows.Silent
        return if (shown.contentEquals(onRecord)) BootShows.Waits else BootShows.OtherKey
    }

    /**
     * Send [password] to [machine]'s boot system at the first of [addresses] where it waits. [goneWithinMs]: how
     * long its boot system may take to go away after the password was taken.
     */
    fun unlock(
        machine: KitMachine,
        addresses: List<InetAddress>,
        key: SshKey,
        password: String,
        socket: () -> Socket = { Socket() },
        goneWithinMs: Long = GONE_MS,
    ): Unlocked {
        val onRecord = blobOf(machine.hostKey) ?: return Unlocked.NoKeyOnRecord
        var other = false
        var old = false
        for (address in addresses) {
            when (shows(machine, address, socket)) {
                BootShows.Silent -> continue
                BootShows.OtherKey -> { other = true; continue }
                BootShows.OldKex -> { old = true; continue }
                BootShows.Waits -> return send(machine, address, onRecord, key, password, socket, goneWithinMs)
            }
        }
        return when {
            other -> Unlocked.OtherKey
            old -> Unlocked.OldKex
            else -> Unlocked.Silent
        }
    }

    /** JSch's words when the two sides share no key exchange. */
    private fun isOldKex(e: JSchException): Boolean = (e.message.orEmpty() + (e.cause?.message ?: "")).let { "negotiation fail" in it && "kex" in it }

    private fun send(machine: KitMachine, address: InetAddress, onRecord: ByteArray, key: SshKey, password: String, socket: () -> Socket, goneWithinMs: Long): Unlocked {
        val seen = Seen()
        val session = session(machine, address, socket, seen, onRecord, key)
        try {
            try {
                session.connect(CONNECT_MS)
            } catch (e: JSchException) {
                // the key exchange checks the key before anything is sent: another one ends it there
                if (seen.key != null && !seen.key.contentEquals(onRecord)) return Unlocked.OtherKey
                if (seen.key == null) return Unlocked.Silent
                return Unlocked.NotLetIn
            }
            val said = StringBuilder()
            val channel = session.openChannel("exec") as ChannelExec
            channel.setCommand("unlock")
            channel.setPty(false)
            val input = channel.inputStream
            channel.setErrStream(object : OutputStream() {
                override fun write(b: Int) { if (said.length < SAID_MAX) said.append(b.toChar()) }
            })
            val out = channel.outputStream
            channel.connect(CONNECT_MS)
            // the password and nothing after it: cryptroot-unlock reads it to the end of its input
            out.write(password.toByteArray())
            out.flush()
            out.close()
            // what it says until it ends (or the connection does, as the disk opens), for so long at most
            val deadline = System.currentTimeMillis() + EXIT_MS
            val buf = ByteArray(1024)
            while (System.currentTimeMillis() < deadline) {
                while (input.available() > 0) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (said.length < SAID_MAX) said.append(String(buf, 0, n))
                }
                if (channel.isClosed || !session.isConnected) break
                Thread.sleep(100)
            }
            val exit = channel.exitStatus
            channel.disconnect()
            session.disconnect()
            // its boot system goes away once the disk is open; one that still answers refused the password
            if (gone(address, machine.port, socket, goneWithinMs)) return Unlocked.Opened
            return if (exit == 0) Unlocked.Opened else Unlocked.Refused(said.toString().lines().map { it.trim() }.lastOrNull { it.isNotEmpty() }.orEmpty().take(200))
        } catch (e: JSchException) {
            // the connection ended while the password was taken: its boot system went away
            return if (gone(address, machine.port, socket, goneWithinMs)) Unlocked.Opened else Unlocked.Refused(e.message.orEmpty().take(200))
        } catch (e: java.io.IOException) {
            return if (gone(address, machine.port, socket, goneWithinMs)) Unlocked.Opened else Unlocked.Refused(e.message.orEmpty().take(200))
        } finally {
            session.disconnect()
        }
    }

    /**
     * Whether no SSH server greets at [address] [port] any longer, within [withinMs]. A greeting, not a connection
     * alone: a master may take one for a tunnel whose boot system is gone. Twice in a row: one try may get lost.
     */
    private fun gone(address: InetAddress, port: Int, socket: () -> Socket, withinMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + withinMs
        var silent = 0
        while (true) {
            val greets = runCatching {
                socket().use { s ->
                    s.connect(InetSocketAddress(address, port), PROBE_MS)
                    s.soTimeout = PROBE_MS
                    s.getInputStream().read() >= 0
                }
            }.getOrDefault(false)
            silent = if (greets) 0 else silent + 1
            if (silent >= 2) return true
            if (silent == 0 && System.currentTimeMillis() >= deadline) return false
            Thread.sleep(GONE_STEP_MS)
        }
    }

    /** The key's blob from `ssh-ed25519 AAAA…`, or null where none is on record. */
    private fun blobOf(line: String): ByteArray? {
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 2 || parts[0] != SshKey.ALG) return null
        return runCatching { Base64.getDecoder().decode(parts[1]) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private class Seen {
        @Volatile var key: ByteArray? = null
    }

    private fun session(machine: KitMachine, address: InetAddress, socket: () -> Socket, seen: Seen, onRecord: ByteArray, key: SshKey?): Session {
        val jsch = JSch()
        if (key != null) jsch.addIdentity(identityOf(key), null)
        val session = jsch.getSession("root", address.hostAddress, machine.port)
        session.setConfig("StrictHostKeyChecking", "yes")
        // a boot system's own key is Ed25519 (dropbear's, as kiwi-server pins it)
        session.setConfig("server_host_key", SshKey.ALG)
        session.setConfig("PreferredAuthentications", "publickey")
        // the key exchange post-quantum and classic at once, and nothing else: what a LUKS password travels in
        // must not be opened later by a quantum computer that recorded it (the owner, 13 Dec 2026)
        session.setConfig("kex", HYBRID_KEX)
        // Ed25519 and X25519 by BouncyCastle, as on a phone that has neither of its own (before Android 13)
        session.setConfig("xdh", "com.jcraft.jsch.bc.XDH")
        session.setConfig(SshKey.ALG, "com.jcraft.jsch.bc.SignatureEd25519")
        session.setConfig("keypairgen.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
        session.setHostKeyRepository(Pinned(seen, onRecord))
        session.setUserInfo(Silent)
        session.setSocketFactory(object : com.jcraft.jsch.SocketFactory {
            override fun createSocket(host: String, port: Int): Socket =
                socket().apply { connect(InetSocketAddress(address, port), CONNECT_MS); soTimeout = READ_MS }
            override fun getInputStream(s: Socket): InputStream = s.getInputStream()
            override fun getOutputStream(s: Socket): OutputStream = s.getOutputStream()
        })
        session.timeout = READ_MS
        return session
    }

    /** The one key on record, and nothing else: what the boot system showed is noted either way. */
    private class Pinned(private val seen: Seen, private val onRecord: ByteArray) : HostKeyRepository {
        override fun check(host: String?, key: ByteArray?): Int {
            seen.key = key
            return if (key != null && key.contentEquals(onRecord)) HostKeyRepository.OK else HostKeyRepository.CHANGED
        }
        override fun add(hostkey: HostKey?, ui: UserInfo?) {}
        override fun remove(host: String?, type: String?) {}
        override fun remove(host: String?, type: String?, key: ByteArray?) {}
        override fun getKnownHostsRepositoryID(): String = "kiwi-unlock-kit"
        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    }

    /** Nobody to ask: a key that is not on record is refused, never taken. */
    private object Silent : UserInfo {
        override fun getPassphrase(): String? = null
        override fun getPassword(): String? = null
        override fun promptPassword(message: String?): Boolean = false
        override fun promptPassphrase(message: String?): Boolean = false
        override fun promptYesNo(message: String?): Boolean = false
        override fun showMessage(message: String?) {}
    }

    private fun identityOf(key: SshKey): Identity = object : Identity {
        override fun setPassphrase(passphrase: ByteArray?): Boolean = true
        override fun getPublicKeyBlob(): ByteArray = key.blob
        override fun getSignature(data: ByteArray): ByteArray = key.sign(data)
        override fun getAlgName(): String = SshKey.ALG
        override fun getName(): String = "kiwi"
        override fun isEncrypted(): Boolean = false
        override fun clear() {}
    }

    /** ML-KEM-768 with X25519 (dropbear 2025.88), else sntrup761 with X25519 (dropbear 2022.83). */
    internal const val HYBRID_KEX = "mlkem768x25519-sha256,sntrup761x25519-sha512,sntrup761x25519-sha512@openssh.com"

    private const val CONNECT_MS = 5_000
    private const val READ_MS = 20_000
    private const val PROBE_MS = 2_000
    private const val EXIT_MS = 60_000L
    private const val GONE_MS = 60_000L
    private const val GONE_STEP_MS = 1_000L
    private const val SAID_MAX = 4_000
}
