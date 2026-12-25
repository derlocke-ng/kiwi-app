package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.apache.sshd.common.config.keys.PublicKeyEntry
import org.apache.sshd.common.kex.BuiltinDHFactories
import org.apache.sshd.common.keyprovider.KeyPairProvider
import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.ServerBuilder
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.security.KeyPair
import java.util.Collections

/** The masters' login for Allow once, as kiwi-server 2.432 has it (docs/design/unlock-kit.md). */
class AllowOnceTest {
    /** A master: one command for each connection, one line of JSON, 1 when it refuses. */
    private class MasterSsh(val phone: SshKey, val says: (String) -> Pair<Int, String>) : AutoCloseable {
        val hostKey: KeyPair = net.i2p.crypto.eddsa.KeyPairGenerator().generateKeyPair()
        val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val server: SshServer = SshServer.setUpDefaultServer().apply {
            host = "127.0.0.1"
            port = 0
            keyPairProvider = KeyPairProvider.wrap(hostKey)
            keyExchangeFactories = listOf(ServerBuilder.DH2KEX.apply(BuiltinDHFactories.mlkem768x25519))
            publickeyAuthenticator = org.apache.sshd.server.auth.pubkey.PublickeyAuthenticator { user, key, _ -> user == "kiwi-allow" && PublicKeyEntry.toString(key) == phone.public }
            commandFactory = org.apache.sshd.server.command.CommandFactory { _, command -> Answer(command) }
            start()
        }
        val line: String get() = PublicKeyEntry.toString(hostKey.public)
        fun at(vararg keys: String = arrayOf(line)) = KitAllow("127.0.0.1", server.port, "kiwi-allow", keys.toList())

        inner class Answer(private val command: String) : Command {
            private lateinit var out: OutputStream
            private lateinit var exit: ExitCallback
            override fun setInputStream(`in`: InputStream) {}
            override fun setOutputStream(o: OutputStream) { out = o }
            override fun setErrorStream(e: OutputStream) {}
            override fun setExitCallback(callback: ExitCallback) { exit = callback }
            override fun start(channel: ChannelSession, env: Environment) {
                Thread {
                    asked += command
                    val (code, text) = says(command)
                    out.write(text.toByteArray()); out.flush()
                    exit.onExit(code)
                }.start()
            }
            override fun destroy(channel: ChannelSession) {}
        }

        override fun close() { runCatching { server.stop(true) } }
    }

    private fun failed(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private val dials = """{"master": "sorbet", "control": "", "silent": ["sorbet-b"], "addresses": [
      {"machine": "damson", "address": "198.51.33.20", "site": [], "wait": null, "let": [], "masters": ["sorbet"], "words": ["Same range as before: 198.51.33.7."]},
      {"machine": "fig", "address": "198.51.33.21", "site": [], "wait": {"until": 1766600000}, "let": [], "words": ["fig was on the VPN a moment ago"]},
      {"machine": "nashi", "address": "198.51.33.22", "site": ["quince"], "wait": null, "let": [], "words": []},
      {"machine": "lime", "address": "198.51.33.23", "site": [], "wait": null, "let": ["sorbet"], "words": []},
      {"machine": "kumquat", "address": "198.51.33.24", "site": [], "wait": null, "let": ["sorbet-b"], "words": []},
      {"machine": "older", "address": "198.51.33.25", "words": []},
      {"machine": "x; reboot", "address": "198.51.33.26", "site": [], "wait": null, "let": []},
      {"machine": "yuzu", "address": "evil.example", "site": [], "wait": null, "let": []}],
     "allowed": [{"machine": "lime", "address": "198.51.33.23", "until": 1766600000, "masters": ["sorbet"]}, {"machine": "kumquat", "address": "198.51.33.24", "until": 1766600000, "masters": ["sorbet-b"]}]}"""

    @Test
    fun `who dials, with the master's words, and only what it may allow is offered`() {
        val phone = SshKey.new()
        MasterSsh(phone) { 0 to dials.replace("\n", "") + "\n" }.use { master ->
            val said = AllowOnce(master.at(), phone).dials()
            assertEquals(listOf("dials"), master.asked.toList())
            assertEquals("sorbet", said.master)
            assertEquals(listOf("sorbet-b"), said.silent)
            assertEquals(listOf("damson", "fig", "nashi", "lime", "kumquat", "older"), said.addresses.map { it.machine })
            // one allowed at another master alone is asked for here again
            assertEquals(listOf("damson", "kumquat"), said.addresses.filter { it.may }.map { it.machine })
            assertEquals(listOf("Same range as before: 198.51.33.7."), said.addresses[0].words)
            assertEquals(1766600000L, said.addresses[3].until)
            assertNull(said.addresses[4].until)
        }
        // a control node is there: it allows, not the master
        val there = AllowOnce.dialsOf(Json.parseToJsonElement(dials.replace("\"control\": \"\"", "\"control\": \"fig\"")).jsonObject)
        assertTrue(there.addresses.none { it.may })
    }

    @Test
    fun `an address is allowed once, its refusal said in the master's words`() {
        val phone = SshKey.new()
        MasterSsh(phone) { c ->
            if (c == "allow damson 198.51.33.20") 0 to """{"master": "sorbet", "allowed": {"machine": "damson", "address": "198.51.33.20", "until": 1766600000}, "silent": []}""" + "\n"
            else 1 to """{"error": "fig: its masters know this address already"}""" + "\n"
        }.use { master ->
            val login = AllowOnce(master.at(), phone)
            assertEquals(1766600000L, login.allow("damson", "198.51.33.20"))
            val no = failed { login.allow("fig", "198.51.33.21") }
            assertEquals(Problem.Refused, no.problem)
            assertEquals("fig: its masters know this address already", no.detail)
            // nothing but a name and an address ever goes into the command
            assertEquals(Problem.BadAnswer, failed { login.allow("fig; id", "198.51.33.21") }.problem)
            assertEquals(Problem.BadAnswer, failed { login.allow("fig", "198.51.33.21 x") }.problem)
            assertEquals(2, master.asked.size)
        }
    }

    @Test
    fun `another host key is asked nothing, a key not let in and a silent master are told apart`() {
        val phone = SshKey.new()
        MasterSsh(phone) { 0 to dials.replace("\n", "") }.use { master ->
            val other = PublicKeyEntry.toString(net.i2p.crypto.eddsa.KeyPairGenerator().generateKeyPair().public)
            assertEquals(Problem.MasterOtherKey, failed { AllowOnce(master.at(other), phone).dials() }.problem)
            assertEquals(Problem.MasterNotLetIn, failed { AllowOnce(master.at(), SshKey.new()).dials() }.problem)
            assertTrue(master.asked.isEmpty())
            // whichever of the masters on record answers there
            assertEquals("sorbet", AllowOnce(master.at(other, master.line), phone).dials().master)
        }
        val closed = java.net.ServerSocket(0).use { it.localPort }
        val key = PublicKeyEntry.toString(net.i2p.crypto.eddsa.KeyPairGenerator().generateKeyPair().public)
        assertEquals(Problem.MasterSilent, failed { AllowOnce(KitAllow("127.0.0.1", closed, "kiwi-allow", listOf(key)), phone).dials() }.problem)
        MasterSsh(phone) { Thread.sleep(3_000); 0 to "" }.use { assertEquals(Problem.MasterSilent, failed { AllowOnce(it.at(), phone, waitMs = 500).dials() }.problem) }
        MasterSsh(phone) { 0 to "This account is not available." }.use { assertEquals(Problem.MasterNotLetIn, failed { AllowOnce(it.at(), phone).dials() }.problem) }
    }

    @Test
    fun `a tunnel is safe only where the master says so`() {
        val phone = SshKey.new()
        var said = """{"master": "sorbet", "safe": true, "why": ""}"""
        MasterSsh(phone) { 0 to said + "\n" }.use { master ->
            val login = AllowOnce(master.at(), phone)
            assertTrue(login.tunnel("damson").safe)
            said = """{"master": "sorbet", "safe": false, "why": "no master says where its unlock tunnel comes from"}"""
            assertTrue(login.tunnel("damson").soon)
            said = """{"master": "sorbet", "safe": false, "why": "its unlock tunnel at sorbet comes from an address that is not allowed"}"""
            login.tunnel("damson").let { assertFalse(it.safe); assertFalse(it.soon) }
            said = """{"master": "sorbet"}"""
            assertFalse(login.tunnel("damson").safe)
            assertEquals(List(4) { "tunnel damson" }, master.asked.toList())
        }
    }

    @Test
    fun `the login comes with the kit, and a password waits for the master's word`() {
        val line = PublicKeyEntry.toString(net.i2p.crypto.eddsa.KeyPairGenerator().generateKeyPair().public)
        fun of(allow: String) = AllowOnce.of(Json.parseToJsonElement("""{"allow": $allow}""").jsonObject["allow"] as? kotlinx.serialization.json.JsonObject)
        val whole = of("""{"address": "10.8.248.15", "port": 22, "user": "kiwi-allow", "masters": [{"name": "sorbet", "host_key": "$line"}, {"name": "x", "host_key": ""}]}""")
        assertEquals(KitAllow("10.8.248.15", 22, "kiwi-allow", listOf(line)), whole)
        assertEquals(whole, UnlockKit.allowFrom(UnlockKit.where(emptyList(), whole)))
        assertNull(UnlockKit.allowFrom(UnlockKit.where(emptyList())))
        listOf(
            "null", """{"address": "masters.example", "port": 22, "user": "kiwi-allow", "masters": [{"host_key": "$line"}]}""",
            """{"address": "10.8.248.15", "port": 22, "user": "kiwi-allow", "masters": []}""", """{"address": "10.8.248.15", "port": 0, "user": "kiwi-allow", "masters": [{"host_key": "$line"}]}""",
        ).forEach { assertNull(it, of(it)) }
        // Unlock disk asks right before the password goes; a reason keeps it here
        val here = InetAddress.getByName("127.0.0.1")
        val phone = SshKey.new()
        MasterSsh(phone) { 0 to "" }.use { boot ->
            val machine = KitMachine("damson", listOf("127.0.0.1"), boot.server.port, boot.line, true)
            val ended = DiskUnlock.unlock(machine, listOf(DiskUnlock.Way(here, boot.server.port)), phone, "made-up-password", whyNot = { "not allowed" })
            assertEquals(Unlocked.NotSafe("not allowed"), ended)
            assertTrue(boot.asked.isEmpty())
        }
    }
}
