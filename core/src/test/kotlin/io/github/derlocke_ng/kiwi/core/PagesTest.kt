package io.github.derlocke_ng.kiwi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PagesTest {
    private fun loggedIn(node: FakeControlNode): ControlApi {
        val invite = Invite.parse(node.newInvite())
        val key = AgeKey.new()
        return Controller.login(Controller.join(invite, Controller.fleetOf(invite), "phone", key), key)
    }

    private fun problem(block: () -> Unit): KiwiException = assertThrows(KiwiException::class.java) { block() }

    // what kiwi-server's page preview (its made-up network) answers, the bars shortened
    private fun fixture(name: String) = javaClass.getResource("/pages/$name.json")!!.readText()

    @Test
    fun `Home is read as the page gives it`() {
        FakeControlNode().use { node ->
            node.homePage = fixture("home")
            val page = Pages.home(loggedIn(node))
            assertEquals("checked 15:16:26", page.sub)
            assertEquals(PageBanner("bad", "1 of 9 machines is critical or unreachable"), page.banner)
            assertEquals(PageTile("7/9", "machines reachable", "bad", "/machines?q=state:down", "Not reachable now: 1 unreachable, 1 suspended"), page.tiles[0])
            // the secret store's tile leads nowhere
            assertEquals("", page.tiles.last().to)
            assertEquals(DownService("Documents (Paperless)", "It does not answer at paperless.papaya.example, for 41 min.", "papaya", "https://paperless.papaya.example"), page.down.single())
            assertEquals(listOf("quince", "medlar", "lime"), page.problems.map { it.machine })
            assertEquals(PageButton("Backups", "/backups", ""), page.problems[0].buttons.single())
            assertEquals(PageButton("Mute", "mute:lime:disk-plain", ""), page.problems[2].buttons.single())
            assertEquals(PageFact("Master", "sorbet, 10.9.0.1"), page.facts[2])
            assertEquals(PageShortcut("add:device", "Add smartphone or PC", "A smartphone or a PC: its VPN, a desktop, or a controller"), page.shortcuts[2])
        }
    }

    @Test
    fun `the network map is read with its boxes, lines and frames`() {
        val map = Pages.homeOf(fixture("home")).map!!
        assertEquals(340f to 922f, map.w to map.h)
        val sorbet = map.boxes.first()
        assertEquals(MapBox("sorbet", "master", "ok", "master · 3 devices on its VPN", 10f, 8f, 260f, 58f, "/hosts/sorbet"), sorbet)
        assertEquals(listOf("partner", "partner"), map.boxes.filter { it.to == "/federation" && it.kind == "partner" }.map { it.kind })
        val curve = map.lines.first { it.kind == "fed" }
        assertEquals(listOf('M', 'C', 'L'), curve.d.map { it.first })
        assertEquals(6, curve.d[1].second.size)
        assertEquals(false, map.lines.first { it.kind == "stub" && it.up == false }.up)
        assertEquals(MapZone("Friend · over the Internet", true, "", 4f, 810f, 332f, 98f), map.zones.last())
    }

    @Test
    fun `a map with a broken step or no size is left out, the rest stays`() {
        val home = Pages.homeOf(
            """{"sub": "", "banner": {"text": "All 2 machines are OK", "level": "ok"}, "map": {"w": 0, "h": 10}}""",
        )
        assertEquals(null, home.map)
        val map = Pages.homeOf(
            """{"map": {"w": 340, "h": 100, "boxes": [], "zones": [], "lines": [
                {"d": [["M", 1, 2], ["C", 1, 2]], "kind": "stub"},
                {"d": [["L", 1, 2]], "kind": "stub"},
                {"d": [["M", 1, 2], ["L", 3, 4]], "kind": "trunk", "up": null}]}}""",
        ).map!!
        assertEquals(listOf("trunk"), map.lines.map { it.kind })
    }

    @Test
    fun `Services is read as the page gives it`() {
        FakeControlNode().use { node ->
            node.servicesPage = fixture("services")
            val page = Pages.services(loggedIn(node))
            assertEquals(listOf("up", "down", "on the Internet", "onion services"), page.tiles.map { it.words })
            val papaya = page.groups.first { it.machine == "papaya" }
            assertEquals("papaya.example", papaya.hostname)
            val vault = papaya.services.first { it.title == "Passwords (Vaultwarden)" }
            assertTrue(vault.up == true && vault.tor)
            assertEquals("Passwords (Vaultwarden) as an onion service (Tor Browser, anyone with the address)", vault.onion!!.text)
            assertEquals(null, vault.onion!!.answers)
            assertEquals(5, vault.bars.size)
            assertEquals(ServiceLink("Admin page", "https://vault.papaya.example/admin", "Passwords (Vaultwarden)'s own: users, rooms, repositories"), vault.menu[1])
            assertEquals(false, papaya.services.first { it.title == "Documents (Paperless)" }.up)
            assertEquals(listOf("/access#tor", "/status"), page.footLinks.map { it.to })
            assertTrue(page.foot.startsWith("Settings is what kiwi-server sets"))
            assertEquals(null, page.empty)
        }
    }

    @Test
    fun `Services with none yet says so, and a service not watched yet is Pending`() {
        val none = Pages.servicesOf("""{"tiles": [], "groups": [], "foot": null, "empty": {"title": "No services yet", "text": "Add an app."}}""")
        assertEquals("No services yet" to "Add an app.", none.empty)
        assertEquals("", none.foot)
        val pending = Pages.servicesOf("""{"groups": [{"machine": "m", "services": [{"title": "Files", "up": null, "menu": [{"label": "Away", "to": "javascript:x"}]}]}]}""")
        val s = pending.groups.single().services.single()
        assertEquals(null, s.up)
        assertTrue(s.menu.isEmpty())
    }

    @Test
    fun `a control node without them says it is older, and both need the login`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            assertEquals(Problem.OldControlNode, problem { Pages.home(api) }.problem)
            assertEquals(Problem.OldControlNode, problem { Pages.services(api) }.problem)
            node.homePage = "{}"
            api.token = "gone"; api.renew = null
            assertEquals(Problem.LoggedOut, problem { Pages.home(api) }.problem)
        }
    }

    @Test
    fun `Mute leaves a warning out, once, and says what it refuses`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            assertEquals(listOf("disk-plain"), mute(api, "quince", "disk-plain"))
            assertEquals(listOf("disk-plain"), mute(api, "quince", "disk-plain"))
            assertEquals("That warning cannot be muted.", problem { mute(api, "quince", "unreachable") }.detail)
            assertEquals("No machine nobody.", problem { mute(api, "nobody", "clock") }.detail)
            assertEquals(Problem.Refused, problem { mute(api, "../etc", "clock") }.problem)
            api.token = "gone"; api.renew = null
            assertEquals(Problem.LoggedOut, problem { mute(api, "quince", "clock") }.problem)
        }
    }

    @Test
    fun `an older control node has no Mute`() {
        FakeControlNode(old = true).use { node ->
            assertEquals(Problem.OldControlNode, problem { mute(loggedIn(node), "quince", "clock") }.problem)
        }
    }

    @Test
    fun `a button's question comes as the page asks it, a list or a line`() {
        val home = Pages.homeOf(
            """{"problems": [{"machine": "quince", "level": "warn", "text": "Not applied.", "buttons": [
                {"label": "Apply", "do": "run:apply:quince", "ask": ["Apply to quince now?", "Apps that changed restart for a moment.", "Apply"]},
                {"label": "Check", "do": "run:status:quince", "ask": "Check quince now?"},
                {"label": "Backups", "do": "/backups", "ask": null},
                {"label": "Bad", "do": "javascript:alert(1)"},
                {"label": "Bad too", "do": "run:apply:../x"}]}]}""",
        )
        val (apply, check, backups) = home.problems.single().buttons
        assertEquals(PageButton("Apply", "run:apply:quince", "Apply to quince now?", "Apps that changed restart for a moment.", "Apply"), apply)
        assertEquals("Check quince now?", check.ask)
        assertEquals("", backups.ask)
        assertEquals(3, home.problems.single().buttons.size)
    }

    @Test
    fun `a map out of a phone's measure is not drawn, and its boxes stay inside it`() {
        assertEquals(null, Pages.homeOf("""{"map": {"w": 0.001, "h": 900}}""").map)
        assertEquals(null, Pages.homeOf("""{"map": {"w": 340, "h": 1e40}}""").map)
        assertEquals(null, Pages.homeOf("""{"map": {"w": 340, "h": 340000}}""").map)
        val map = Pages.homeOf(
            """{"map": {"w": 340, "h": 400, "zones": [], "lines": [],
                "boxes": [{"name": "far", "x": 5000, "y": -20, "w": 1e30, "h": 54}, {"name": "ok", "x": 10, "y": 20, "w": 100, "h": 50}]}}""",
        ).map!!
        assertEquals(MapBox("far", "", "", "", 340f, 0f, 0f, 54f, ""), map.boxes[0])
        assertEquals(MapBox("ok", "", "", "", 10f, 20f, 100f, 50f, ""), map.boxes[1])
    }

    @Test
    fun `Check now asks the control node to check, where it can`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            assertEquals(false, checkNow(api))
            node.checks = true
            assertTrue(checkNow(api))
            assertEquals(1, node.checked)
            api.token = "gone"; api.renew = null
            assertEquals(Problem.LoggedOut, problem { checkNow(api) }.problem)
        }
    }

    @Test
    fun `a closed secret store is told by healthz`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            assertEquals(false, storeClosed(api))
            node.storeLocked = true
            assertTrue(storeClosed(api))
            node.storeLocked = null
            assertEquals(false, storeClosed(api))
        }
    }

    @Test
    fun `the closed store opens with the page's password`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.storeLocked = true
            assertEquals(false, openStore(api, "page-pw"))
            node.storeOpens = true
            val wrong = problem { openStore(api, "nope") }
            assertEquals(Problem.StoreStaysClosed, wrong.problem)
            assertTrue(storeClosed(api))
            assertTrue(openStore(api, "page-pw"))
            assertEquals(false, storeClosed(api))
            assertTrue(openStore(api, "anything"))
            api.token = "gone"; api.renew = null
            assertEquals(Problem.LoggedOut, problem { openStore(api, "page-pw") }.problem)
        }
    }

    @Test
    fun `a control node that knows no role yet opens its store by the page's login`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.storeLocked = true
            node.storeOpens = true
            node.needs = "admin"
            assertEquals(Problem.WrongPassword, problem { openStore(api, "nope") }.problem)
            assertTrue(storeClosed(api))
            assertTrue(openStore(api, "page-pw"))
            assertEquals(false, storeClosed(api))
        }
    }

    @Test
    fun `the network password in an emergency belongs to a person`() {
        FakeControlNode().use { node ->
            val api = loggedIn(node)
            node.storeLocked = true
            node.storeOpens = true
            node.emergencyOnly = true
            val asked = mutableListOf<String>()
            assertTrue(openStore(api, node.pagePassword) { asked += it })
            assertEquals(listOf("e1"), asked)
            assertEquals("Say who you are.", problem { nameEmergency(api, "e1", " ") }.detail)
            nameEmergency(api, "e1", " mira ")
            assertEquals("mira", node.emergencyBy)
            // named by somebody else meanwhile: nothing left to say
            nameEmergency(api, "e1", "tom")
            assertEquals("mira", node.emergencyBy)
            // a phone whose person is known is not asked
            node.storeLocked = true
            assertTrue(openStore(api, node.pagePassword) { asked += it })
            assertEquals(1, asked.size)
        }
    }
}
