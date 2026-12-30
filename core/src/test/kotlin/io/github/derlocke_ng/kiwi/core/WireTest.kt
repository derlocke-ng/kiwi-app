package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class WireTest {
    private fun problem(block: () -> Unit): Problem = assertThrows(KiwiException::class.java) { block() }.problem

    private fun key(n: Int): String = Base64.getEncoder().encodeToString(ByteArray(32) { (it + n).toByte() })

    // as the control node hands a device its config (wg-easy's), asked for split
    private val one = """
        [Interface]
        PrivateKey = ${key(1)}
        Address = 10.8.0.5/24
        DNS = 10.8.0.1
        MTU = 1280
        PostUp = rm -rf /

        [Peer]
        PublicKey = ${key(2)}
        PresharedKey = ${key(3)}
        AllowedIPs = 10.8.0.0/16, 10.20.0.0/16
        PersistentKeepalive = 0
        Endpoint = vpn.example.org:51820
    """.trimIndent()

    // two masters in use: one key, an address in each range, both as peers
    private val two = """
        [Interface]
        PrivateKey = ${key(1)}
        Address = 10.8.0.5/32, 10.9.0.5/32
        DNS = 10.8.0.1, 10.9.0.1

        [Peer]
        # master A
        PublicKey = ${key(2)}
        AllowedIPs = 10.8.0.0/16
        Endpoint = a.example.org:51820
        PersistentKeepalive = 25

        [Peer]
        PublicKey = ${key(4)}
        AllowedIPs = 10.9.0.0/16
        Endpoint = [2001:db8::1]:51820
    """.trimIndent()

    // everything through the tunnel, no range named
    private val full = """
        [Interface]
        PrivateKey = ${key(1)}
        Address = 10.8.0.5/24, fd00:8::5/64
        DNS = 10.8.0.1, home

        [Peer]
        PublicKey = ${key(2)}
        AllowedIPs = 0.0.0.0/0, ::/0
        Endpoint = 203.0.113.9:51820
    """.trimIndent()

    private fun allowed(text: String): List<List<String>> =
        text.lines().filter { it.startsWith("AllowedIPs") || it == "[Peer]" }.joinToString("\n").split("[Peer]").drop(1)
            .map { p -> p.trim().removePrefix("AllowedIPs = ").split(", ").filter { it.isNotEmpty() } }

    @Test
    fun `a config is read, and only what a tunnel is made of`() {
        val wire = Wire.parse(one)
        assertEquals(key(1), wire.privateKey)
        assertEquals(listOf("10.8.0.5/24"), wire.addresses)
        assertEquals(listOf("10.8.0.1"), wire.dns)
        assertEquals(1280, wire.mtu)
        assertEquals(listOf(WirePeer(key(2), key(3), "vpn.example.org:51820", listOf("10.8.0.0/16", "10.20.0.0/16"), 0)), wire.peers)
        // no command of the config comes out again, and the key is in no text made for a log
        assertFalse(wire.text().contains("PostUp"))
        assertFalse(wire.toString().contains(key(1)))
        assertFalse(VpnKept(one).toString().contains(key(1)))
    }

    @Test
    fun `what is no config is told`() {
        for (bad in listOf(
            "", "hello", one.replace(key(1), "tooshort"), one.replace("Address = 10.8.0.5/24", ""),
            one.replace("Address = 10.8.0.5/24", "Address = papaya.home/24"), one.replace("[Peer]", "[Other]"),
            one.replace("Endpoint = vpn.example.org:51820", ""), one.replace("vpn.example.org:51820", "vpn.example.org"),
            one.replace("10.20.0.0/16", "all"), one.replace("PublicKey = ${key(2)}", ""),
        )) {
            assertEquals(bad, Problem.NotAVpnConfig, problem { Wire.parse(bad) })
        }
    }

    @Test
    fun `the tunnel is started with the config as the control node made it`() {
        val wire = Wire.parse(one)
        assertEquals(Through.Network, wire.through)
        val text = wire.text()
        assertEquals(listOf(listOf("10.8.0.0/16", "10.20.0.0/16")), allowed(text))
        // a keepalive, so that a master is known to be there
        assertTrue(text.contains("PersistentKeepalive = 25"))
        assertTrue(text.contains("MTU = 1280"))
        // what comes out is a config again, the same one
        assertEquals(wire, Wire.parse(text).let { it.copy(peers = it.peers.map { p -> p.copy(keepalive = 0) }) })
        // a master that is not there: nothing moves
        assertEquals(text, wire.text(out = 3))

        val everything = Wire.parse(full)
        assertEquals(Through.Everything, everything.through)
        // a search domain among the name servers is not one
        assertEquals(listOf("10.8.0.1"), everything.dns)
        assertEquals(listOf(listOf("0.0.0.0/0", "::/0")), allowed(everything.text()))
    }

    @Test
    fun `two masters on one interface, and everything leaves through one of them`() {
        val wire = Wire.parse(two)
        assertEquals(listOf("10.8.0.5/32", "10.9.0.5/32"), wire.addresses)
        assertEquals(listOf("a.example.org:51820", "[2001:db8::1]:51820"), wire.peers.map { it.endpoint })
        assertEquals(Through.Network, wire.through)
        assertEquals(listOf(listOf("10.8.0.0/16"), listOf("10.9.0.0/16")), allowed(wire.text()))
        assertTrue(wire.text().contains("Address = 10.8.0.5/32, 10.9.0.5/32\nDNS = 10.8.0.1, 10.9.0.1"))

        // everything through the VPN: the control node names the master it leaves through, here the second
        val out = Wire.parse(two.replace("AllowedIPs = 10.9.0.0/16", "AllowedIPs = 10.9.0.0/16, 0.0.0.0/0, ::/0"))
        assertEquals(Through.Everything, out.through)
        assertEquals(1, out.exit)
        assertEquals(listOf(listOf("10.8.0.0/16"), listOf("10.9.0.0/16", "0.0.0.0/0", "::/0")), allowed(out.text()))
        // that master is gone: everything moves, each master's own range stays its own
        assertEquals(listOf(listOf("10.8.0.0/16", "0.0.0.0/0", "::/0"), listOf("10.9.0.0/16")), allowed(out.text(out = 0)))
        // a master that is not there: as the config says
        assertEquals(out.text(), out.text(out = 7))
    }

    @Test
    fun `moved to the other master, the address in its range leaves first`() {
        // as kiwi-server's join_configs makes it: the exit's master first, each address with its range's size
        val joined = two
            .replace("Address = 10.8.0.5/32, 10.9.0.5/32", "Address = 10.8.0.5/16, 10.9.0.5/16")
            .replace("AllowedIPs = 10.8.0.0/16", "AllowedIPs = 10.8.0.0/16, 0.0.0.0/0, ::/0")
        val wire = Wire.parse(joined)
        assertEquals(0, wire.exit)
        assertTrue(wire.text().contains("Address = 10.8.0.5/16, 10.9.0.5/16\nDNS = 10.8.0.1, 10.9.0.1"))
        // the first master gone: everything through the second, from its address, its name server alone
        assertTrue(wire.text(out = 1).contains("Address = 10.9.0.5/16, 10.8.0.5/16\nDNS = 10.9.0.1\n"))
        assertEquals(listOf(listOf("10.8.0.0/16"), listOf("10.9.0.0/16", "0.0.0.0/0", "::/0")), allowed(wire.text(out = 1)))
        // and back
        assertEquals(wire.text(), wire.text(out = 0))
    }

    @Test
    fun `with a split tunnel, only the name server asked moves`() {
        val wire = Wire.parse(two)
        val moved = wire.text(out = 1)
        assertTrue(moved.contains("DNS = 10.9.0.1\n"))
        assertEquals(allowed(wire.text()), allowed(moved))
        // a config whose name servers are behind no master keeps them
        val public = Wire.parse(two.replace("DNS = 10.8.0.1, 10.9.0.1", "DNS = 8.8.8.8"))
        assertTrue(public.text(out = 1).contains("DNS = 8.8.8.8\n"))
    }

    @Test
    fun `each master is asked at the name server behind it, from the phone's address in its range`() {
        val a = Wire.Ask("10.8.0.1", "10.8.0.5")
        val b = Wire.Ask("10.9.0.1", "10.9.0.5")
        assertEquals(listOf(a, b), Wire.parse(two).askable(0))
        // the exit's own range is in "everything" alone (an older device's config): what no other master's range has
        val all = Wire.parse(two.replace("AllowedIPs = 10.8.0.0/16", "AllowedIPs = 0.0.0.0/0, ::/0"))
        assertEquals(listOf(a, b), all.askable(0))
        // a boot system's tunnel at a master's VPN address is reached from the phone's address there
        assertEquals("10.9.0.5", all.source("10.9.0.1", 0))
        assertEquals("10.8.0.5", all.source("10.8.0.1", 0))
        assertEquals("10.8.0.5", Wire.parse(two).source("10.8.0.1", 1))
        // with a split tunnel nothing else leads into the VPN
        assertNull(Wire.parse(two).source("192.168.2.9", 0))
        assertNull(Wire.parse(two).source("not an address", 0))
        // left through the other one: nothing leads to the first but its handshakes
        assertEquals(listOf(null, b), all.askable(1))
    }

    // one address with every master (kiwi-server 1066): the second range is where the plain WireGuard app finds the second one
    private val single = """
        [Interface]
        PrivateKey = ${key(1)}
        Address = 10.8.5.4/16
        DNS = 10.8.0.1, 10.9.0.2

        [Peer]
        PublicKey = ${key(2)}
        AllowedIPs = 10.8.0.0/16, 0.0.0.0/0, ::/0
        Endpoint = vpn.example.org:51820

        [Peer]
        PublicKey = ${key(4)}
        AllowedIPs = 10.9.0.0/16, 10.20.0.0/16
        Endpoint = vpn-b.example.org:51820
    """.trimIndent()
    private val said = """{"vpn_subnet": "10.8.0.0/16", "masters": [
        {"name": "gate", "public_key": "${key(2)}", "address": "10.8.0.1", "dns": "10.8.0.1", "range": "10.8.0.0/16", "translated": false},
        {"name": "gate-b", "public_key": "${key(4)}", "address": "10.8.0.2", "dns": "10.9.0.2", "range": "10.9.0.0/16", "translated": true}]}"""

    private fun saidOne(text: String = said) = VpnKept.oneOf(kotlinx.serialization.json.Json.parseToJsonElement(text) as kotlinx.serialization.json.JsonObject)

    @Test
    fun `with one address the master in use carries the whole network, and each is asked at its own address`() {
        val wire = Wire.parse(single).with(saidOne())
        // at home and at the other: the subnet and everything move, the phone's address does not
        val home = wire.text(0)
        assertEquals(listOf(listOf("10.8.0.1/32", "10.8.0.0/16", "0.0.0.0/0", "::/0"), listOf("10.9.0.0/16", "10.20.0.0/16", "10.8.0.2/32")), allowed(home))
        assertTrue(home.contains("DNS = 10.8.0.1, 10.8.0.2\n"))
        val away = wire.text(1)
        assertEquals(listOf(listOf("10.8.0.1/32"), listOf("10.9.0.0/16", "10.20.0.0/16", "10.8.0.2/32", "10.8.0.0/16", "0.0.0.0/0", "::/0")), allowed(away))
        assertTrue(away.contains("DNS = 10.8.0.2\n"))
        listOf(home, away).forEach { assertTrue(it.contains("Address = 10.8.5.4/16\n")) }
        // whoever is in use, both can be asked, and a boot system's one address is reached
        val asks = listOf(Wire.Ask("10.8.0.1", "10.8.5.4"), Wire.Ask("10.8.0.2", "10.8.5.4"))
        listOf(0, 1).forEach {
            assertEquals(asks, wire.askable(it))
            assertEquals("10.8.5.4", wire.source("10.8.240.5", it))
        }
        assertNull(Wire.parse(single.replace(", 0.0.0.0/0, ::/0", "")).with(saidOne()).source("192.168.2.9", 0))
        // a master's key followed through its rotation changes none of it
        assertEquals(asks, wire.withKeys(mapOf(key(4) to key(5))).askable(1))
        // the config's own exit is the second master: the subnet goes there
        val second = single.replace(", 0.0.0.0/0, ::/0", "").replace("10.20.0.0/16", "0.0.0.0/0")
        assertEquals(listOf(listOf("10.8.0.1/32"), listOf("10.9.0.0/16", "10.8.0.2/32", "10.8.0.0/16", "0.0.0.0/0")), allowed(Wire.parse(second).with(saidOne()).let { it.text(it.exit) }))
    }

    @Test
    fun `with a name server every master answers at, only what leads where changes`() {
        val any = said.replace("{\"vpn_subnet\"", "{\"vpn_dns\": \"10.8.0.53\", \"vpn_subnet\"")
        val wire = Wire.parse(single).with(saidOne(any))
        fun seen(out: Int) = wire.text(out).let { t -> t.lines().filter { it.startsWith("Address") || it.startsWith("DNS") } to allowed(t).flatten().toSet() }
        assertEquals("DNS = 10.8.0.53", seen(0).first.last())
        assertEquals(seen(0), seen(1))
        // each master is still asked at its own address
        assertEquals(listOf("10.8.0.1", "10.8.0.2"), wire.askable(1).map { it?.server })
        assertEquals(VpnKept(single, one = saidOne(any)), VpnKept.parse(VpnKept(single, one = saidOne(any)).json()))
        assertEquals(listOf("gate", "gate-b"), wire.one?.masters?.map { it.name })
        // one outside the subnet is not used
        assertTrue(Wire.parse(single).with(saidOne(any.replace("10.8.0.53", "10.7.0.53"))).text(0).contains("DNS = 10.8.0.1, 10.8.0.2\n"))
    }

    @Test
    fun `what does not fit the config changes nothing`() {
        val plain = Wire.parse(single)
        listOf(
            said.replace(key(4), key(6)), said.replace("10.8.0.2", "10.9.0.2"), said.replace("10.8.0.2", "10.8.0.1"),
            said.replace("\"vpn_subnet\": \"10.8.0.0/16\"", "\"vpn_subnet\": \"10.7.0.0/16\""),
        ).forEach { assertEquals(it, plain.text(1), plain.with(saidOne(it)).text(1)) }
        // two addresses, as before
        assertNull(Wire.parse(two).with(saidOne()).one)
        assertNull(saidOne("{}"))
        assertNull(saidOne(said.replace("10.8.0.2", "gate-b.example.org")))
        // without it the config as it came still works: names of the other master, from the one address
        assertEquals(listOf(Wire.Ask("10.8.0.1", "10.8.5.4"), Wire.Ask("10.9.0.2", null)), plain.askable(0))
        assertTrue(plain.text(1).contains("DNS = 10.9.0.2\n"))
    }

    @Test
    fun `what the control node says of the masters is read with the device and rests with the config`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            node.deviceConfig = single
            node.vpnOne = said
            Devices.add(api, "pixel")
            val info = Devices.get(api, "pixel")
            assertEquals(saidOne(), info.one)
            node.vpnOne = "{}"
            assertNull(Devices.get(api, "pixel").one)
        }
        val kept = VpnKept(single, name = "pixel", one = saidOne())
        assertEquals(kept, VpnKept.parse(kept.json()))
        assertEquals("10.8.0.2/32", kept.wire().text(0).let(::allowed)[1].last())
        assertNull(VpnKept.parse(VpnKept(single).json())!!.one)
    }

    @Test
    fun `everything moves to the other master while its own is gone, and back`() {
        val now = 1_800_000_000_000L
        val fresh = now - 30_000
        val old = now - 10 * 60_000
        assertEquals(0, Wire.exitFor(0, 0, listOf(fresh, fresh), now))
        assertEquals(1, Wire.exitFor(0, 0, listOf(old, fresh), now))
        assertEquals(1, Wire.exitFor(0, 0, listOf(null, fresh), now))
        // it stays there while the config's own master is gone, and comes back with it
        assertEquals(1, Wire.exitFor(1, 0, listOf(old, fresh), now))
        assertEquals(0, Wire.exitFor(1, 0, listOf(fresh, fresh), now))
        // nobody answers (no network at all): nothing to move to
        assertEquals(0, Wire.exitFor(0, 0, listOf(old, null), now))
        assertEquals(1, Wire.exitFor(1, 0, listOf(old, old), now))
        assertEquals(0, Wire.exitFor(0, 0, listOf(old), now))
    }

    @Test
    fun `what rests on the phone is read again`() {
        val kept = VpnKept(two, name = "pixel", sum = "0123456789abcdef", on = true, exit = 1)
        assertEquals(kept, VpnKept.parse(kept.json()))
        assertEquals(VpnKept(one), VpnKept.parse(VpnKept(one).json()))
        val byItself = kept.copy(home = Home("control.gate.home", "-----BEGIN CERTIFICATE-----\n...", "home"))
        assertEquals(byItself, VpnKept.parse(byItself.json()))
        assertNull(VpnKept.parse("not json"))
        assertNull(VpnKept.parse(VpnKept("no config").json()))
    }

    @Test
    fun `ranges are told apart without asking a name server`() {
        assertEquals("10.8.0.0/16", Range.parse("10.8.3.5/16")!!.network())
        assertEquals("10.8.3.4/30", Range.parse("10.8.3.5/30")!!.network())
        assertEquals("::/0", Range.parse("::/0")!!.network())
        for (bad in listOf("papaya.home", "10.8.0.5/33", "10.8.0/16", "10.8.0.5/x", "", "fd00::1/129")) assertNull(bad, Range.parse(bad))
    }
}

class DevicesTest {
    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    @Test
    fun `whether a new device is on the VPN yet is asked`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.seen["annas-phone"] = 0
            assertEquals(0L, Devices.seen(api, "annas-phone"))
            node.seen["annas-phone"] = 1765600000
            assertEquals(1765600000L, Devices.seen(api, "annas-phone"))
            // no such device, or no master answers: not told
            assertEquals(null, Devices.seen(api, "nobody"))
            assertEquals(Problem.BadName, problem { Devices.seen(api, "../ca") }.problem)
        }
        FakeControlNode(old = true).use { node -> assertEquals(null, Devices.seen(loggedIn(node), "annas-phone")) }
    }

    @Test
    fun `the phone puts itself on the VPN and gets its config`() {
        FakeControlNode().use { node ->
            node.deviceConfig = "[Interface]\n... only the network"
            node.deviceConfigFull = "[Interface]\n... everything"
            val api = loggedIn(node)
            assertEquals(DeviceList(emptyList(), listOf("family", "guests"), "family"), Devices.list(api))
            node.deviceRows = """[{"name": "annas-phone", "address": "10.8.5.2", "group": "family", "master": "gate", "site": "home", "split": true,
                "places": [{"master": "gate", "address": "10.8.5.2"}, {"master": "gate-b", "address": "10.9.5.2"}], "internet": null, "own_key": true}]"""
            assertEquals(
                listOf(DeviceRow("annas-phone", "10.8.5.2", "family", "gate", "home", true, listOf("gate" to "10.8.5.2", "gate-b" to "10.9.5.2"), true)),
                Devices.list(api).rows,
            )
            node.deviceRows = "[]"
            assertEquals(node.deviceConfig, Devices.add(api, "pixel", "family"))
            assertEquals(node.deviceConfigFull, Devices.add(api, "tablet", split = false))
            assertEquals(listOf("pixel", "tablet"), Devices.list(api).devices)

            val taken = problem { Devices.add(api, "pixel") }
            assertEquals(Problem.DeviceExists, taken.problem)
            assertEquals("a device called pixel exists already", taken.detail)
            assertEquals(Problem.BadName, problem { Devices.add(api, "My Phone") }.problem)

            Devices.remove(api, "pixel")
            assertEquals(listOf("tablet"), Devices.list(api).devices)
            val gone = problem { Devices.remove(api, "pixel") }
            assertEquals(Problem.DeviceRefused, gone.problem)
            assertEquals("there is no device called pixel", gone.detail)
        }
    }

    @Test
    fun `the phone's own public key goes over, and the config comes back without a private key`() {
        FakeControlNode().use { node ->
            node.deviceConfig = "[Interface]\nPrivateKey = made-there\nAddress = 10.8.0.5/32\n"
            val api = loggedIn(node)
            val mine = WireKey.newPrivate()
            val config = Devices.add(api, "pixel", publicKey = WireKey.publicOf(mine))
            assertEquals(null, WireKey.privateOf(config))
            assertEquals(mine, WireKey.privateOf(WireKey.fill(config, mine)))
            // without one, as before: the control node's own
            assertEquals("made-there", WireKey.privateOf(Devices.add(api, "tablet")))
        }
    }

    @Test
    fun `a config that changed on the control node is seen by its sum, and what goes through is changed there`() {
        FakeControlNode().use { node ->
            node.deviceConfig = "[Interface]\n... only the network"
            node.deviceConfigFull = "[Interface]\n... everything"
            val api = loggedIn(node)
            Devices.add(api, "pixel")
            val first = Devices.get(api, "pixel")
            assertEquals(node.deviceConfig, first.config)
            assertTrue(first.split)
            assertEquals(16, first.sum.length)
            assertEquals(first.sum, Devices.get(api, "pixel").sum)
            // the key is in no text made for a log
            assertFalse(first.toString().contains("only the network"))

            val changed = Devices.through(api, "pixel", split = false)
            assertEquals(node.deviceConfigFull, changed.config)
            assertFalse(changed.split)
            assertTrue(changed.sum != first.sum)
            assertEquals(changed.sum, Devices.get(api, "pixel").sum)

            assertEquals("there is no device called nobody", problem { Devices.get(api, "nobody") }.detail)
            // the phone's own look: removed there is an answer, an older control node says it otherwise
            assertNull(Devices.find(api, "nobody"))
            assertEquals(changed.sum, Devices.find(api, "pixel")?.sum)
            assertEquals(Problem.DeviceRefused, problem { Devices.through(api, "nobody", true) }.problem)

            // a control node from before the app carried the VPN
            node.devicesByName = false
            assertEquals(Problem.OldControlNode, problem { Devices.get(api, "pixel") }.problem)
            assertEquals(Problem.OldControlNode, problem { Devices.find(api, "pixel") }.problem)
            assertEquals(Problem.OldControlNode, problem { Devices.through(api, "pixel", true) }.problem)
            Devices.remove(api, "pixel")
        }
    }

    @Test
    fun `a token gone stale and an older control node are told apart`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node).apply { token = "gone"; renew = null }
            assertEquals(Problem.LoggedOut, problem { Devices.list(api) }.problem)
            assertEquals(Problem.LoggedOut, problem { Devices.add(api, "pixel") }.problem)
        }
        FakeControlNode(old = true).use { node ->
            val api = loggedIn(node)
            assertEquals(Problem.OldControlNode, problem { Devices.list(api) }.problem)
            assertEquals(Problem.OldControlNode, problem { Devices.add(api, "pixel") }.problem)
        }
    }

    /** kiwi-server up to 2.451.0 finds no device while its store is closed: the VPN's page then said that this phone was removed. */
    @Test
    fun `a control node whose store is closed says nothing of a removed phone`() {
        FakeControlNode().use { node ->
            val invite = Invite.parse(node.newInvite())
            val key = AgeKey.new()
            val api = Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
            org.junit.Assert.assertNull(Devices.find(api, "pixel"))
            node.storeLocked = true
            org.junit.Assert.assertThrows(KiwiException::class.java) { Devices.find(api, "pixel") }
            node.storeLocked = false
            org.junit.Assert.assertNull(Devices.find(api, "pixel"))
        }
    }
}
