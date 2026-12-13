package io.github.derlocke_ng.kiwi.core

import org.apache.sshd.common.config.keys.PublicKeyEntry
import org.apache.sshd.common.kex.BuiltinDHFactories
import org.apache.sshd.server.ServerBuilder
import org.apache.sshd.common.keyprovider.KeyPairProvider
import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.security.KeyPair
import java.util.Collections

/** A Debian boot system as kiwi-server makes it: dropbear on its port, the command `unlock` for the keys it lets in. */
class DiskUnlockTest {
    private class BootSystem(
        val phone: SshKey,
        val password: String,
        kex: List<BuiltinDHFactories> = listOf(BuiltinDHFactories.mlkem768x25519),
    ) : AutoCloseable {
        val hostKey: KeyPair = net.i2p.crypto.eddsa.KeyPairGenerator().generateKeyPair()
        val heard: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val server: SshServer = SshServer.setUpDefaultServer().apply {
            host = "127.0.0.1"
            port = 0
            keyPairProvider = KeyPairProvider.wrap(hostKey)
            // only what is offered here: a hybrid one, as dropbear has them, or a classic one alone
            keyExchangeFactories = kex.map { ServerBuilder.DH2KEX.apply(it) }
            publickeyAuthenticator = org.apache.sshd.server.auth.pubkey.PublickeyAuthenticator { user, key, _ ->
                user == "root" && PublicKeyEntry.toString(key) == phone.public
            }
            commandFactory = org.apache.sshd.server.command.CommandFactory { _, command -> Unlock(command) }
            start()
        }
        val line: String get() = PublicKeyEntry.toString(hostKey.public)
        val machine: KitMachine get() = KitMachine("damson", listOf("127.0.0.1"), server.port, line, true)

        // cryptroot-unlock: the password from standard input; taken, the boot system ends and the machine boots on
        inner class Unlock(private val command: String) : Command {
            private lateinit var input: InputStream
            private lateinit var out: OutputStream
            private lateinit var err: OutputStream
            private lateinit var exit: ExitCallback
            override fun setInputStream(`in`: InputStream) { input = `in` }
            override fun setOutputStream(o: OutputStream) { out = o }
            override fun setErrorStream(e: OutputStream) { err = e }
            override fun setExitCallback(callback: ExitCallback) { exit = callback }
            override fun start(channel: ChannelSession, env: Environment) {
                Thread {
                    val got = input.readBytes().decodeToString()
                    heard += "$command:$got"
                    if (command == "unlock" && got == password) {
                        out.write("cryptsetup: damson_crypt: set up successfully\n".toByteArray()); out.flush()
                        exit.onExit(0)
                        Thread { Thread.sleep(200); server.stop(true) }.start()
                    } else {
                        err.write("cryptsetup: ERROR: damson_crypt: cryptsetup failed, bad password or options?\n".toByteArray()); err.flush()
                        exit.onExit(1)
                    }
                }.start()
            }
            override fun destroy(channel: ChannelSession) {}
        }

        override fun close() { runCatching { server.stop(true) } }
    }

    private val here = InetAddress.getByName("127.0.0.1")

    @Test
    fun `a waiting machine shows its key, takes the password without a line end and boots on`() {
        val phone = SshKey.new()
        BootSystem(phone, "made-up-password").use { boot ->
            assertEquals(BootShows.Waits, DiskUnlock.shows(boot.machine, here))
            assertEquals(Unlocked.Opened, DiskUnlock.unlock(boot.machine, listOf(here), phone, "made-up-password"))
            assertEquals(listOf("unlock:made-up-password"), boot.heard.toList())
            assertEquals(BootShows.Silent, DiskUnlock.shows(boot.machine, here))
        }
    }

    @Test
    fun `sntrup761 with X25519 does too, a classic key exchange alone is refused`() {
        val phone = SshKey.new()
        BootSystem(phone, "made-up-password", listOf(BuiltinDHFactories.sntrup761x25519)).use { boot ->
            assertEquals(Unlocked.Opened, DiskUnlock.unlock(boot.machine, listOf(here), phone, "made-up-password"))
        }
        BootSystem(phone, "made-up-password", listOf(BuiltinDHFactories.curve25519, BuiltinDHFactories.ecdhp256)).use { boot ->
            assertEquals(BootShows.OldKex, DiskUnlock.shows(boot.machine, here))
            assertEquals(Unlocked.OldKex, DiskUnlock.unlock(boot.machine, listOf(here), phone, "made-up-password"))
            assertTrue(boot.heard.isEmpty())
        }
    }

    @Test
    fun `another key than the one on record is never sent the password`() {
        val phone = SshKey.new()
        BootSystem(phone, "made-up-password").use { boot ->
            val other = PublicKeyEntry.toString(net.i2p.crypto.eddsa.KeyPairGenerator().generateKeyPair().public)
            val machine = boot.machine.copy(hostKey = other)
            assertEquals(BootShows.OtherKey, DiskUnlock.shows(machine, here))
            assertEquals(Unlocked.OtherKey, DiskUnlock.unlock(machine, listOf(here), phone, "made-up-password"))
            assertTrue(boot.heard.isEmpty())
            // none on record: nothing is sent either
            assertEquals(Unlocked.NoKeyOnRecord, DiskUnlock.unlock(boot.machine.copy(hostKey = ""), listOf(here), phone, "made-up-password"))
            assertTrue(boot.heard.isEmpty())
        }
    }

    @Test
    fun `a refused password and a key not let in are said`() {
        val phone = SshKey.new()
        BootSystem(phone, "made-up-password").use { boot ->
            val refused = DiskUnlock.unlock(boot.machine, listOf(here), phone, "wrong", goneWithinMs = 1_500)
            assertTrue(refused.toString(), refused is Unlocked.Refused && "bad password" in refused.said)
            assertEquals(Unlocked.NotLetIn, DiskUnlock.unlock(boot.machine, listOf(here), SshKey.new(), "made-up-password", goneWithinMs = 1_500))
            assertEquals(listOf("unlock:wrong"), boot.heard.toList())
        }
    }

    @Test
    fun `nothing at its addresses is silent`() {
        val phone = SshKey.new()
        val port = java.net.ServerSocket(0).use { it.localPort }
        val machine = KitMachine("damson", listOf("127.0.0.1"), port, "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIOkbkEm3D9yE3mLNaTwtM8Zqx0R8uHfD9Rl2O9U5yMvY", true)
        assertEquals(BootShows.Silent, DiskUnlock.shows(machine, here))
        assertEquals(Unlocked.Silent, DiskUnlock.unlock(machine, listOf(here), phone, "made-up-password"))
    }
}
