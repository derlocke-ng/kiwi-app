package io.github.derlocke_ng.kiwi.core

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSchException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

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

    /** The master does not say that its tunnel comes from where it should ([said], why): the password was not sent. */
    data class NotSafe(val said: String) : Unlocked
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
     * gets nothing, and the next is tried. [onSent]: the way the password went. [whyNot]: asked right before the password
     * goes a way; a reason keeps it from there.
     */
    fun unlock(machine: KitMachine, ways: List<Way>, key: SshKey, password: String, goneWithinMs: Long = GONE_MS, whyNot: (Way) -> String? = { null }, onSent: (Way) -> Unit = {}): Unlocked {
        val met = mutableListOf<Unlocked>()
        for (way in ways) {
            val ended = unlock(machine.copy(port = way.port), listOf(way.address), key, password, way.socket, goneWithinMs) { whyNot(way) }
            if (ended !in NOT_SENT && ended !is Unlocked.NotSafe) {
                onSent(way)
                return ended
            }
            met += ended
        }
        return met.firstOrNull { it is Unlocked.NotSafe } ?: NOT_SENT.firstOrNull { it in met } ?: Unlocked.Silent
    }

    /** What ends a way before anything was sent, the weightiest first. */
    private val NOT_SENT = listOf(Unlocked.NoKeyOnRecord, Unlocked.OtherKey, Unlocked.OldKex, Unlocked.Silent)

    /** Whether [machine]'s boot system waits at [address]. Logs in to nothing. */
    fun shows(machine: KitMachine, address: InetAddress, socket: () -> Socket = { Socket() }): BootShows {
        val onRecord = Ssh.blobOf(machine.hostKey) ?: return BootShows.Silent
        val seen = Ssh.Seen()
        val session = Ssh.session("root", address, machine.port, socket, seen, listOf(onRecord), null)
        try {
            session.connect(Ssh.CONNECT_MS)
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
        whyNot: () -> String? = { null },
    ): Unlocked {
        val onRecord = Ssh.blobOf(machine.hostKey) ?: return Unlocked.NoKeyOnRecord
        var other = false
        var old = false
        for (address in addresses) {
            when (shows(machine, address, socket)) {
                BootShows.Silent -> continue
                BootShows.OtherKey -> { other = true; continue }
                BootShows.OldKex -> { old = true; continue }
                BootShows.Waits -> return whyNot()?.let { Unlocked.NotSafe(it) } ?: send(machine, address, onRecord, key, password, socket, goneWithinMs)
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
        val seen = Ssh.Seen()
        val session = Ssh.session("root", address, machine.port, socket, seen, listOf(onRecord), key)
        try {
            try {
                session.connect(Ssh.CONNECT_MS)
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
            channel.connect(Ssh.CONNECT_MS)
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

    private const val PROBE_MS = 2_000
    private const val EXIT_MS = 60_000L
    private const val GONE_MS = 60_000L
    private const val GONE_STEP_MS = 1_000L
    private const val SAID_MAX = 4_000
}
