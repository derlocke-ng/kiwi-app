package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress

class RegistryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun problem(block: () -> Unit): Problem = assertThrows(KiwiException::class.java) { block() }.problem

    private fun visitor() = Visitor(File(folder.root, "network.json"))

    /** Found, and said to be the same: what a person does after comparing the code. */
    private fun Visitor.find(typed: String): Pair<Visit, Registry> = ask(typed).let { it to use(it) }

    private val mark = "0a1b2c3d".repeat(4)

    @Test
    fun `nothing is kept before the network's CA is known to be its own`() {
        FakeControlNode().use { node ->
            node.registry = registry
            val visitor = visitor()
            val found = visitor.ask(node.url)
            assertNull(visitor.visit())
            assertFalse("GET /api/registry" in node.requests)
            visitor.use(found)
            assertEquals(found, visitor.visit())
        }
    }

    @Test
    fun `the control page is taken only where it is a name of the network`() {
        FakeControlNode().use { node ->
            fun page(control: String): String {
                node.registry = """{"kind": "kiwi-registry", "network": "Kiwi", "domain": "papaya.home", "status": "${node.url}/", "services": []$control}"""
                return visitor().registry(Visit(node.url, node.ca.pem)).controlPage
            }
            assertEquals("https://control.papaya.home", page(""", "control": "https://control.papaya.home/""""))
            for (no in listOf("", """, "control": """"", """, "control": "https://control.example.com/"""", """, "control": "http://control.papaya.home/"""", """, "control": "https://control.papaya.home.example.com/"""")) assertEquals(no, "", page(no))
        }
    }

    @Test
    fun `the QR code's mark decides, and another network behind the same name is refused`() {
        FakeControlNode().use { node ->
            node.registry = registry
            val right = UseCode.parse("${node.url}/#use=" + sha256Hex(node.ca.pem.toByteArray()).take(32).uppercase())!!
            assertEquals(node.ca.pem, visitor().ask(right.host, right.mark).caPem)
            // someone on the Wi-Fi answers with a CA of their own
            node.requests.clear()
            assertEquals(Problem.OtherNetwork, problem { visitor().ask(right.host, mark) })
            assertFalse("GET /api/registry" in node.requests)
            assertNull(visitor().visit())
        }
    }

    @Test
    fun `what a controller shows is what Kiwi reads`() {
        val pem = "-----BEGIN CERTIFICATE-----\r\nx\n"
        val shown = UseCode.of("https://status.damson.home/", pem)!!
        assertEquals("https://status.damson.home/#use=" + sha256Hex(pem.toByteArray()).take(32), shown.text)
        assertEquals(shown, UseCode.parse(shown.text))
        assertEquals(Visit("https://status.damson.home", pem).caMark.uppercase(), shown.lines.joinToString("").replace(" ", ""))
        assertEquals(4, shown.lines.size)
        assertNull(UseCode.of("", pem))
        assertNull(UseCode.of("http://status.damson.home/", pem))
    }

    @Test
    fun `only the whole mark under https is a network's code`() {
        assertEquals(UseCode("status.damson.home", mark), UseCode.parse(" https://status.damson.home/#use=$mark "))
        assertEquals(UseCode("status.damson.home:8443", mark), UseCode.parse("https://status.damson.home:8443/#use=$mark&x=1"))
        for (no in listOf("https://status.damson.home/#use=0a1b2c3d", "http://status.damson.home/#use=$mark", "https://status.damson.home/", "https://control.damson.home/#join=abc.$mark", "https:///#use=$mark", "https://a b/#use=$mark", "")) {
            assertNull(no, UseCode.parse(no))
        }
    }

    // as kiwi-server's /api/registry answers, shortened
    private val registry = """
        {"kind": "kiwi-registry", "version": 1, "network": "Kiwi", "domain": "home", "checked": 1795000000.5,
         "status": "https://status.gate.home/", "machine": null, "join": "https://join.gate.home/",
         "play": "https://play.gate.home/", "ca": "https://status.gate.home/api/ca",
         "services": [
           {"label": "Nextcloud", "about": "Files, calendar, contacts", "url": "https://cloud.papaya.home/", "ok": true, "uptime": 99.5, "onion": "", "android": "com.nextcloud.client"},
           {"label": "Jellyfin", "about": "", "url": "https://media.sorbet.home/", "ok": false, "uptime": null, "onion": "abc.onion", "android": "am start -n x"},
           {"label": "Old", "about": "", "url": "http://old.sorbet.home/", "ok": true, "uptime": 100.0, "onion": ""}],
         "games": [
           {"name": "survival", "title": "Minecraft", "address": "play.gate.home:25565", "state": "running"},
           {"name": "creative", "title": "Minecraft", "address": "play.gate.home:25566", "state": "asleep"},
           {"name": "", "title": "nameless", "address": "", "state": "stopped"}]}
    """

    @Test
    fun `the status name gives the registry, and the network is kept`() {
        FakeControlNode().use { node ->
            node.registry = registry
            val visitor = visitor()
            assertNull(visitor.visit())
            val (visit, found) = visitor.find(node.url.removePrefix("https://") + "/status")
            assertEquals(node.url, visit.url)
            assertEquals(node.ca.pem, visit.caPem)
            assertEquals(sha256Hex(node.ca.pem.toByteArray()).take(32), visit.caMark)
            assertEquals(visit, visitor.visit())

            assertEquals("Kiwi", found.network)
            assertEquals("home", found.domain)
            assertEquals(1795000000L, found.checked)
            assertEquals("https://join.gate.home/", found.join)
            // only https pages are offered
            assertEquals(listOf("Nextcloud", "Jellyfin"), found.services.map { it.label })
            assertEquals(Offer("Nextcloud", "Files, calendar, contacts", "https://cloud.papaya.home/", true, 99.5, "", "com.nextcloud.client"), found.services[0])
            // what is no package name is no app
            assertEquals("", found.services[1].android)
            assertEquals("cloud.papaya.home", found.services[0].host)
            assertFalse(found.services[1].ok)
            assertNull(found.services[1].uptime)
            assertEquals(listOf(Running.Yes, Running.Asleep), found.games.map { it.state })
            assertEquals("play.gate.home:25565", found.games[0].address)

            assertEquals(found, visitor.registry(visit))
            visitor.leave()
            assertNull(visitor.visit())
        }
    }

    @Test
    fun `a machine leads to the status name, and only the lead is taken from it`() {
        FakeControlNode().use { status ->
            status.registry = registry
            // the machine: a certificate the status name's CA never signed, as at an address of the LAN
            FakeControlNode(tlsFrom = TestCa("someone else")).use { machine ->
                machine.lead = status.url + "/api/registry?machine=papaya"
                machine.registry = """{"kind": "kiwi-registry", "network": "Not this one"}"""
                val (visit, found) = visitor().find(machine.url)
                assertEquals(status.url, visit.url)
                assertEquals(status.ca.pem, visit.caPem)
                assertEquals("Kiwi", found.network)
                assertEquals(listOf("GET /.well-known/kiwi"), machine.requests)
            }
        }
    }

    @Test
    fun `the networks on a LAN are found by where their machines lead`() {
        FakeControlNode().use { status ->
            FakeControlNode(tlsFrom = TestCa("someone else")).use { machine ->
                machine.lead = status.url + "/api/registry"
                val port = java.net.URI(machine.url).port
                val here = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
                val nobody = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 3))
                assertEquals(listOf(status.url), visitor().look(listOf(nobody, here, here), port))
                // a machine that leads nowhere is no network's
                machine.lead = null
                assertTrue(visitor().look(listOf(here), port).isEmpty())
            }
        }
    }

    @Test
    fun `a LAN's addresses are every other one of its range, for a small one`() {
        val around = lanAround(InetAddress.getByName("192.168.2.66"), 24)
        assertEquals(253, around.size)
        assertEquals("192.168.2.1", around.first().hostAddress)
        assertEquals("192.168.2.254", around.last().hostAddress)
        assertFalse(around.any { it.hostAddress == "192.168.2.66" })
        assertEquals(1022, lanAround(InetAddress.getByName("10.0.5.9"), 22).size + 1)
        assertTrue(lanAround(InetAddress.getByName("10.0.5.9"), 16).isEmpty())
        assertTrue(lanAround(InetAddress.getByName("fd00::1"), 64).isEmpty())
    }

    @Test
    fun `a lead that is not https is not followed`() {
        FakeControlNode().use { machine ->
            machine.lead = "http://status.gate.home/api/registry"
            val visitor = visitor()
            assertEquals(Problem.NotANetwork, problem { visitor.find(machine.url) })
            assertNull(visitor.visit())
        }
    }

    @Test
    fun `what a linked network shares is read, with its CA only for its own domain`() {
        FakeControlNode().use { node ->
            val theirs = TestCa("kiwi2 CA").pem.replace("\n", "\\n")
            node.registry = registry.replace(
                "\"version\": 1,",
                """"version": 1, "linked": [
                  {"network": "kiwi2", "domain": "Internal.", "ca": "$theirs",
                   "services": [{"label": "Pastebin", "about": "", "url": "https://paste.damson.internal/", "ok": null, "uptime": null, "onion": "", "android": ""},
                                {"label": "Elsewhere", "url": "https://cloud.papaya.home/", "ok": true},
                                {"label": "Plain", "url": "http://x.damson.internal/"}]},
                  {"network": "nocs", "domain": "other", "ca": null, "services": []},
                  {"network": "nameless", "domain": "", "services": []}],""",
            )
            val (_, found) = visitor().find(node.url.removePrefix("https://") + "/status")
            assertEquals(listOf("kiwi2", "nocs"), found.linked.map { it.network })
            val kiwi2 = found.linked[0]
            assertEquals("internal", kiwi2.domain)
            // only its own names, and pages only
            assertEquals(listOf("https://paste.damson.internal/"), kiwi2.services.map { it.url })
            assertFalse(kiwi2.services[0].checked)
            assertEquals(listOf("internal"), found.linkedCas.map { it.first })
            // never for this network's own domain, one above or below it, or a domain of the Internet
            val ca = "-----BEGIN CERTIFICATE-----x"
            val odd = found.copy(linked = listOf("home", "gate.home", "com", "example.org", "ai", "someone.ca", "xn--p1ai", "\u0440\u0444", "arpa", "", "internal").map { LinkedNetwork(it, it, ca, emptyList()) })
            assertEquals(listOf("internal"), odd.linkedCas.map { it.first })
            // the one name under arpa that is for networks at home (RFC 8375)
            assertEquals(listOf("home.arpa", "box.home.arpa"), found.copy(linked = listOf("home.arpa", "box.home.arpa", "in-addr.arpa").map { LinkedNetwork(it, it, ca, emptyList()) }).linkedCas.map { it.first })
            assertTrue(found.services.all { it.checked })
        }
    }

    @Test
    fun `what is no registry is no network`() {
        FakeControlNode().use { node ->
            node.registry = """{"kind": "something else"}"""
            val visitor = visitor()
            assertEquals(Problem.NotANetwork, problem { visitor.find(node.url) })
            assertNull(visitor.visit())
        }
        FakeControlNode(old = true).use { node -> assertEquals(Problem.NotANetwork, problem { visitor().find(node.url) }) }
        FakeControlNode(shownCa = null).use { node -> assertEquals(Problem.NotANetwork, problem { visitor().find(node.url) }) }
        assertEquals(Problem.NotANetwork, problem { visitor().find("not a name") })
        assertEquals(Problem.NotANetwork, problem { visitor().find("") })
    }

    @Test
    fun `a registry that names another CA is not this network's`() {
        FakeControlNode().use { node ->
            val mark = sha256Hex(node.ca.pem.toByteArray()).take(32)
            node.registry = registry.replace("\"version\": 1,", "\"version\": 1, \"ca_mark\": \"$mark\",")
            val visitor = visitor()
            val (visit, found) = visitor.find(node.url)
            assertEquals(mark, found.caMark)
            // an older kiwi-server's 8 digits name it too
            node.registry = registry.replace("\"version\": 1,", "\"version\": 1, \"ca_mark\": \"${mark.take(8)}\",")
            visitor.registry(visit)
            node.registry = registry.replace("\"version\": 1,", "\"version\": 1, \"ca_mark\": \"0badc0de\",")
            val e = assertThrows(KiwiException::class.java) { visitor.registry(visit) }
            assertEquals(Problem.NotTrusted, e.problem)
            assertEquals("CA 0badc0de, not $mark", e.detail)
        }
    }

    @Test
    fun `package names are told from anything else`() {
        assertTrue(isPackageName("com.nextcloud.client"))
        assertTrue(isPackageName("de.astubenbord.paperless_mobile"))
        for (bad in listOf("", "nextcloud", ".com.x", "com..x", "com.x;rm", "1com.x")) assertFalse(bad, isPackageName(bad))
    }

    @Test
    fun `after the first time the registry is taken only from the network's CA`() {
        FakeControlNode().use { node ->
            node.registry = registry
            val visit = Visit(node.url, TestCa("someone else").pem)
            assertEquals(Problem.NotTrusted, problem { visitor().registry(visit) })
        }
    }

    @Test
    fun `what is typed may be a name, a link or an address`() {
        assertEquals("papaya.home", hostOf(" Papaya.home "))
        assertEquals("status.gate.home", hostOf("https://status.gate.home/api/registry?machine=x"))
        assertEquals("192.168.2.61", hostOf("192.168.2.61"))
        assertEquals("localhost:8443", hostOf("http://localhost:8443/#x"))
        for (bad in listOf("papaya home", "-x.home", "a@b.home", "https://")) {
            assertEquals(bad, Problem.NotANetwork, problem { hostOf(bad) })
        }
    }

    @Test
    fun `the registry of a control page is at the status name beside it`() {
        assertEquals(listOf("https://status.gate.home", "https://control.gate.home"), registryPlaces("https://control.gate.home/"))
        assertEquals(listOf("https://localhost:8443"), registryPlaces("https://localhost:8443"))
    }

    @Test
    fun `the network's names are those of its domain and those the registry names`() {
        val offer = Offer("Cloud", "", "https://cloud.example.org/", true, null, "")
        val home = Registry("Kiwi", "home", null, listOf(offer), emptyList(), "", "", "https://status.gate.home/")
        assertTrue(home.has("vault.papaya.home"))
        assertTrue(home.has("Cloud.Example.org"))
        assertFalse(home.has("example.org"))
        assertFalse(home.has("home"))
        assertFalse(home.has("nothome"))
        assertFalse(home.copy(domain = "").has("vault.papaya.home"))
        assertEquals(listOf("*.home", "cloud.example.org", "status.gate.home"), home.names)
        assertEquals(listOf("cloud.example.org", "status.gate.home"), home.copy(domain = "").names)
    }

    @Test
    fun `a page's certificate counts when the network's CA signed it for that name`() {
        val ca = TestCa()
        val cert = ca.leaf("cloud.papaya.home")
        assertTrue(isOfFleet(ca.pem, cert, "cloud.papaya.home"))
        assertTrue(isOfFleet(ca.pem, cert, "Cloud.papaya.home."))
        assertFalse(isOfFleet(ca.pem, cert, "vault.papaya.home"))
        assertFalse(isOfFleet(TestCa("someone else").pem, cert, "cloud.papaya.home"))
        assertFalse(isOfFleet(ca.pem, ca.leaf("cloud.papaya.home", expired = true), "cloud.papaya.home"))
        assertFalse(isOfFleet("no certificate", cert, "cloud.papaya.home"))

        val wide = ca.leaf("*.papaya.home")
        assertTrue(isOfFleet(ca.pem, wide, "cloud.papaya.home"))
        assertFalse(isOfFleet(ca.pem, wide, "papaya.home"))
        assertFalse(isOfFleet(ca.pem, wide, "a.cloud.papaya.home"))
    }

    @Test
    fun `a registry that calls a domain of the Internet its own gets no name of it`() {
        val rogue = Registry("Kiwi", "com", null, emptyList(), emptyList(), "", "", "https://status.gate.home/")
        assertFalse(rogue.has("accounts.example.com"))
        assertFalse(rogue.names.contains("*.com"))
        // networks are really called .kiwi, an ending of the Internet too: their own pages stay theirs
        val kiwi = Registry("Kiwi", "kiwi", null, emptyList(), emptyList(), "", "", "")
        assertTrue(kiwi.has("cloud.papaya.kiwi"))
        assertEquals(listOf("*.kiwi"), kiwi.names)
        // the names it names itself stay its own; a private domain stays one
        assertTrue(rogue.has("status.gate.home"))
        assertTrue(Registry("Kiwi", "home", null, emptyList(), emptyList(), "", "", "").has("cloud.papaya.home"))
    }

    @Test
    fun `a Wi-Fi with IPv6 alone is said as that, not as none`() {
        val v6 = InetAddress.getByName("fd00:1::5") to 64
        val local = InetAddress.getByName("fe80::5") to 64
        val v4 = InetAddress.getByName("192.168.2.66") to 24
        assertEquals(v4, lanToScan(listOf(local, v6, v4)))
        assertEquals(Problem.LanV6Only, assertThrows(KiwiException::class.java) { lanToScan(listOf(local, v6)) }.problem)
        assertEquals(Problem.NoLan, assertThrows(KiwiException::class.java) { lanToScan(emptyList()) }.problem)
        assertEquals(Problem.LanTooBig, assertThrows(KiwiException::class.java) { lanToScan(listOf(InetAddress.getByName("10.0.0.9") to 16)) }.problem)
    }
}
