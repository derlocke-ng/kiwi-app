package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

/** The control node at its LAN address when the VPN's path fails (kiwi-server 711). */
class ControlLanTest {
    private fun at(vararg a: String) = a.map { InetAddress.getByName(it) }

    @Test
    fun `the LAN address comes after the name's, or alone where the name gives none`() {
        var answer: Array<InetAddress>? = arrayOf(InetAddress.getByName("10.9.0.1"))
        val lookup = Lookup(own = { answer ?: throw UnknownHostException(it) })
        assertEquals(at("10.9.0.1"), lookup.lookup("control.damson.example"))
        lookup.beside.set("control.damson.example", listOf("192.168.2.71", "control.lan.example"))
        assertEquals(at("10.9.0.1", "192.168.2.71"), lookup.lookup("control.damson.example"))
        // only for that name, and never a name looked up for it
        assertEquals(at("10.9.0.1"), lookup.lookup("status.damson.example"))
        answer = null
        assertEquals(at("192.168.2.71"), lookup.lookup("Control.Damson.Example."))
        assertThrows(UnknownHostException::class.java) { lookup.lookup("status.damson.example") }
        lookup.beside.set("control.damson.example", emptyList())
        assertThrows(UnknownHostException::class.java) { lookup.lookup("control.damson.example") }
    }

    /** Every master silent, the VPN's name server with them: the phone's resolver asks it for longer than Kiwi waits. */
    @Test
    fun `a name server that takes long holds up nobody where the LAN address is known`() {
        val lan = InetAddress.getByName("192.168.178.20")
        val named = InetAddress.getByName("10.7.0.4")
        var slowMs = 60_000L
        val lookup = Lookup(own = { Thread.sleep(slowMs); arrayOf(named) })
        lookup.beside.set("control.papaya.home", listOf("192.168.178.20"))
        val began = System.nanoTime()
        assertEquals(listOf(lan), lookup.lookup("control.papaya.home"))
        assertTrue((System.nanoTime() - began) / 1_000_000 < 5_000)
        // found once, it stands in the next time the name takes long: a VPN that only answers slowly is still tried first
        slowMs = 0
        assertEquals(listOf(named, lan), lookup.lookup("control.papaya.home"))
        slowMs = 60_000
        assertEquals(listOf(named, lan), lookup.lookup("control.papaya.home"))
    }

    @Test
    fun `where the name's address gives no connection, the LAN address does, checked against the CA`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val membership = Controller.join(invite, Controller.fleetOf(invite), "phone", key)
            // the VPN's address answers nothing (nothing listens there)
            val lookup = Lookup(own = { arrayOf(InetAddress.getByName("127.0.0.3")) })
            lookup.beside.set("localhost", Controller.where(Controller.login(membership, key))!!.lan)
            val api = Controller.login(membership, key, lookup)
            assertEquals(200, api.call("GET", "/api/fleet/revision").status)
        }
        FakeControlNode(old = true).use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            assertNull(Controller.where(Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)))
        }
    }

    /** What a person called the network (kiwi-server 2.454), one line that fits, and only where there is one. */
    @Test
    fun `the network's name comes with where the control node is`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            fun seen() = Controller.where(api)!!.name
            assertNull("a control node from before", seen())
            node.networkName = ""
            assertNull(seen())
            node.networkName = "Berg"
            assertEquals(NetworkName("Berg", "papaya.home"), seen())
            node.networkName = "Haus\nam  See " + "x".repeat(60)
            assertEquals(("Hausam  See " + "x".repeat(60)).take(40), seen()!!.name)
        }
    }
}
