package io.github.derlocke_ng.kiwi.core

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSchException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.Socket

/**
 * The masters' login for *Allow once* (`allow` in the unlock kit, kiwi-server's docs/design/unlock-kit.md): where it is
 * on the VPN, whichever master answers there, and the SSH host key of each. Nothing secret.
 */
data class KitAllow(val address: String, val port: Int, val user: String, val hostKeys: List<String>)

/** A machine that waits at boot behind an [address] no master knows, and what the master says for and against it ([words]). */
data class NewAddress(
    val machine: String,
    val address: String,
    /** The master's own sentences, to read before allowing it. */
    val words: List<String> = emptyList(),
    /** It can be allowed now, at the master that answered. */
    val may: Boolean = false,
    /** Until when (seconds since 1970) it is allowed there; null: it is not. */
    val until: Long? = null,
)

/** What a master says of the machines that wait: [master], the one that answered; [silent]: those whose state is not in it. */
data class Dials(val master: String, val control: String, val addresses: List<NewAddress>, val silent: List<String>)

/** Whether a machine's unlock tunnel may take its password now, or [why] not. */
data class TunnelSaid(val safe: Boolean, val why: String) {
    /** It has not dialed again yet: worth another question in a moment. */
    val soon: Boolean get() = !safe && why.startsWith("no master says")
}

/**
 * While the control node does not answer, the phone asks the master its VPN goes through which machines wait at a new
 * address, and allows one once. The master judges, Kiwi shows its words. One SSH connection for each question, with this
 * phone's key for the boot systems and no other; a host key that is not on record ends it before anything is asked.
 */
class AllowOnce(private val at: KitAllow, private val key: SshKey, private val waitMs: Long = LONGEST_MS, private val socket: () -> Socket = { Socket() }) {
    fun dials(): Dials = dialsOf(ask("dials"))

    /** [address] allowed for [machine] once; until when, in seconds since 1970. */
    fun allow(machine: String, address: String): Long {
        if (!NAME.matches(machine) || !ADDRESS.matches(address)) throw KiwiException(Problem.BadAnswer)
        val said = ask("allow $machine $address")["allowed"] as? JsonObject ?: throw KiwiException(Problem.BadAnswer)
        if (said.text("machine") != machine || said.text("address") != address) throw KiwiException(Problem.BadAnswer)
        return said.seconds("until") ?: throw KiwiException(Problem.BadAnswer)
    }

    /** Right before a password goes to [machine] through the master: may its tunnel have it? */
    fun tunnel(machine: String): TunnelSaid {
        if (!NAME.matches(machine)) throw KiwiException(Problem.BadAnswer)
        val said = ask("tunnel $machine")
        return TunnelSaid(said.flag("safe"), said.text("why").orEmpty())
    }

    /** One command, one line of JSON. Its `error` is [Problem.Refused] with the master's sentence. Blocks. */
    private fun ask(command: String): JsonObject {
        val onRecord = at.hostKeys.mapNotNull { Ssh.blobOf(it) }
        if (onRecord.isEmpty()) throw KiwiException(Problem.MasterOtherKey)
        val seen = Ssh.Seen()
        val session = Ssh.session(at.user, InetAddress.getByName(at.address), at.port, socket, seen, onRecord, key)
        try {
            try {
                session.connect(Ssh.CONNECT_MS)
            } catch (e: JSchException) {
                val shown = seen.key ?: throw KiwiException(Problem.MasterSilent, e)
                throw KiwiException(if (onRecord.none { it.contentEquals(shown) }) Problem.MasterOtherKey else Problem.MasterNotLetIn)
            }
            // a master that waits for a silent one says nothing for half a minute: it is asked whether it is still there
            session.serverAliveInterval = ALIVE_MS
            session.serverAliveCountMax = ALIVE_TIMES
            val channel = session.openChannel("exec") as ChannelExec
            channel.setCommand(command)
            channel.setPty(false)
            channel.setInputStream(null)
            channel.setErrStream(object : OutputStream() {
                override fun write(b: Int) {}
            })
            val input = channel.inputStream
            channel.connect(Ssh.CONNECT_MS)
            val said = java.io.ByteArrayOutputStream()
            val deadline = System.nanoTime() + waitMs * 1_000_000
            val buf = ByteArray(8192)
            while (true) {
                while (input.available() > 0) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (said.size() + n > SAID_MOST) throw KiwiException(Problem.BadAnswer)
                    said.write(buf, 0, n)
                }
                if (channel.isClosed && input.available() <= 0) break
                if (!session.isConnected || System.nanoTime() > deadline) throw KiwiException(Problem.MasterSilent)
                Thread.sleep(50)
            }
            // no JSON at all: the key is not let in there (any more)
            val json = runCatching { Json.parseToJsonElement(said.toString("UTF-8").trim()).jsonObject }.getOrNull() ?: throw KiwiException(Problem.MasterNotLetIn)
            json.text("error")?.let { throw KiwiException(Problem.Refused, said = it.filter { c -> !c.isISOControl() }.take(LINE_MOST)) }
            if (channel.exitStatus != 0) throw KiwiException(Problem.BadAnswer)
            return json
        } catch (e: JSchException) {
            throw KiwiException(Problem.MasterSilent, e)
        } catch (e: IOException) {
            throw KiwiException(Problem.MasterSilent, e)
        } finally {
            session.disconnect()
        }
    }

    companion object {
        private val NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,62}")
        private val ADDRESS = Regex("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}")
        private const val LONGEST_MS = 100_000L
        private const val ALIVE_MS = 15_000
        private const val ALIVE_TIMES = 7
        private const val SAID_MOST = 256 * 1024
        private const val LINE_MOST = 400
        private const val MOST = 40

        private fun JsonObject.seconds(key: String): Long? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()?.toLong()?.takeIf { it > 0 }

        /** What `dials` answered. What does not look right is left out; the sentences are shown as they are. */
        internal fun dialsOf(json: JsonObject): Dials {
            val master = json.text("master")?.takeIf { it.isNotEmpty() } ?: throw KiwiException(Problem.BadAnswer)
            // without this field nobody knows whether a control node is there, and it is the one that allows
            val control = json.text("control") ?: throw KiwiException(Problem.BadAnswer)
            val allowed = json.objects("allowed").filter { master in it.texts("masters") }
            fun line(s: String) = s.filter { !it.isISOControl() }.take(LINE_MOST)
            val addresses = json.objects("addresses").mapNotNull { a ->
                val machine = a.text("machine")?.takeIf { NAME.matches(it) } ?: return@mapNotNull null
                val address = a.text("address")?.takeIf { ADDRESS.matches(it) } ?: return@mapNotNull null
                val let = master in a.texts("let")
                // (`site` and `wait` missing: nothing is offered on a guess)
                val free = control.isEmpty() && (a["site"] as? kotlinx.serialization.json.JsonArray)?.isEmpty() == true && a["wait"] is kotlinx.serialization.json.JsonNull
                NewAddress(
                    machine, address, a.texts("words").map(::line), may = free && !let,
                    until = allowed.firstOrNull { it.text("machine") == machine && it.text("address") == address }?.seconds("until"),
                )
            }.take(MOST)
            return Dials(master, control, addresses, json.texts("silent").map(::line))
        }

        /** `allow` of a kit; null where this phone may not use it, or it does not look right. */
        internal fun of(json: JsonObject?): KitAllow? {
            val address = json?.text("address")?.takeIf { ADDRESS.matches(it) } ?: return null
            val port = (json["port"] as? JsonPrimitive)?.content?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            val user = json.text("user")?.takeIf { NAME.matches(it) } ?: return null
            val keys = json.objects("masters").mapNotNull { it.text("host_key") }.filter { Ssh.blobOf(it) != null }
            return KitAllow(address, port, user, keys).takeIf { keys.isNotEmpty() }
        }
    }
}
