package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import io.github.derlocke_ng.kiwi.core.NetbootState
import org.junit.Rule
import androidx.compose.ui.test.onRoot
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.derlocke_ng.kiwi.Followed
import io.github.derlocke_ng.kiwi.Seen
import io.github.derlocke_ng.kiwi.JoinStep
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.AccountsView
import io.github.derlocke_ng.kiwi.core.AccessView
import io.github.derlocke_ng.kiwi.core.Activity
import io.github.derlocke_ng.kiwi.core.Reachable
import io.github.derlocke_ng.kiwi.core.Snapshot
import io.github.derlocke_ng.kiwi.core.Snapshots
import io.github.derlocke_ng.kiwi.core.Who
import io.github.derlocke_ng.kiwi.core.Choice
import io.github.derlocke_ng.kiwi.core.Computer
import io.github.derlocke_ng.kiwi.core.Field
import io.github.derlocke_ng.kiwi.core.Group
import io.github.derlocke_ng.kiwi.core.Saved
import io.github.derlocke_ng.kiwi.core.SettingsForm
import io.github.derlocke_ng.kiwi.core.InviteCode
import io.github.derlocke_ng.kiwi.core.JabberView
import io.github.derlocke_ng.kiwi.core.Person
import io.github.derlocke_ng.kiwi.core.Request
import io.github.derlocke_ng.kiwi.core.AgeKey
import io.github.derlocke_ng.kiwi.core.Container
import io.github.derlocke_ng.kiwi.core.ControlApi
import io.github.derlocke_ng.kiwi.core.DeviceInfo
import io.github.derlocke_ng.kiwi.core.DiskOpens
import io.github.derlocke_ng.kiwi.core.DeviceList
import io.github.derlocke_ng.kiwi.core.DeviceRow
import io.github.derlocke_ng.kiwi.core.Emergency
import io.github.derlocke_ng.kiwi.core.Entry
import io.github.derlocke_ng.kiwi.core.ErasePlan
import io.github.derlocke_ng.kiwi.core.EraseRow
import io.github.derlocke_ng.kiwi.core.GameServer
import io.github.derlocke_ng.kiwi.core.Health
import io.github.derlocke_ng.kiwi.core.Job
import io.github.derlocke_ng.kiwi.core.KiwiUnit
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.StoreKeys
import io.github.derlocke_ng.kiwi.core.FirmwareOffer
import io.github.derlocke_ng.kiwi.core.ControllerRow
import io.github.derlocke_ng.kiwi.core.ControllersView
import io.github.derlocke_ng.kiwi.core.MoveChoice
import io.github.derlocke_ng.kiwi.core.MovePlan
import io.github.derlocke_ng.kiwi.core.LinkedNetwork
import io.github.derlocke_ng.kiwi.core.AddChoices
import io.github.derlocke_ng.kiwi.core.AddGroup
import io.github.derlocke_ng.kiwi.core.AddKind
import io.github.derlocke_ng.kiwi.core.Linked
import io.github.derlocke_ng.kiwi.core.DesktopInstall
import io.github.derlocke_ng.kiwi.MediaFetch
import io.github.derlocke_ng.kiwi.core.MediaInfo
import io.github.derlocke_ng.kiwi.core.Hoster
import io.github.derlocke_ng.kiwi.core.AddWay
import io.github.derlocke_ng.kiwi.core.AddMachineKind
import io.github.derlocke_ng.kiwi.core.AddMachineForm
import io.github.derlocke_ng.kiwi.core.InviteOut
import io.github.derlocke_ng.kiwi.core.ProblemAction
import io.github.derlocke_ng.kiwi.core.SetupCard
import io.github.derlocke_ng.kiwi.core.StepAction
import io.github.derlocke_ng.kiwi.core.Standby
import io.github.derlocke_ng.kiwi.core.Trouble
import io.github.derlocke_ng.kiwi.core.RingRotation
import io.github.derlocke_ng.kiwi.core.Rotation
import io.github.derlocke_ng.kiwi.core.Login
import io.github.derlocke_ng.kiwi.core.Look
import io.github.derlocke_ng.kiwi.core.Machine
import io.github.derlocke_ng.kiwi.core.MachineTable
import io.github.derlocke_ng.kiwi.core.StateCount
import io.github.derlocke_ng.kiwi.core.TableDesktop
import io.github.derlocke_ng.kiwi.core.TableGroup
import io.github.derlocke_ng.kiwi.core.TableMachine
import io.github.derlocke_ng.kiwi.core.Membership
import io.github.derlocke_ng.kiwi.core.ModuleSource
import io.github.derlocke_ng.kiwi.core.News
import io.github.derlocke_ng.kiwi.core.Partner
import io.github.derlocke_ng.kiwi.core.SourcesView
import io.github.derlocke_ng.kiwi.core.Network
import io.github.derlocke_ng.kiwi.core.Offer
import io.github.derlocke_ng.kiwi.core.ClockOff
import io.github.derlocke_ng.kiwi.core.PhoneClock
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.Registry
import io.github.derlocke_ng.kiwi.core.Running
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.core.Through
import io.github.derlocke_ng.kiwi.core.Visit
import io.github.derlocke_ng.kiwi.core.Where
import io.github.derlocke_ng.kiwi.ui.people.FindScreen
import io.github.derlocke_ng.kiwi.ui.people.NetworkScreen
import io.github.derlocke_ng.kiwi.ui.people.StartScreen
import io.github.derlocke_ng.kiwi.ui.theme.KiwiTheme
import io.github.derlocke_ng.kiwi.vpn.MasterSeen
import io.github.derlocke_ng.kiwi.vpn.VpnSeen
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures of the screens with a made-up fleet, to look at: nothing is compared.
 * Only with -Ppictures (app/build.gradle.kts); they land in app/build/pictures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-420dpi")
class PicturesTest {
    @Before
    fun onlyWhenAsked() = assumeTrue(System.getProperty("kiwi.pictures") == "true")

    private fun machine(name: String, role: String, target: String, modules: List<String>, sites: List<String>, next: String = "", site: String = "home", standbyOf: String = "") =
        Machine(name, "$name.home", role, target, if (next.isEmpty()) "applied" else "install", next, modules, sites.map { "$it.$name.home" }, setOf("control.$name.home", "pihole.$name.home"), emptyList(), emptyList(), site, standbyOf)

    private val network = Network(
        "home",
        listOf(
            machine("gate", "master", "debian", listOf("vpn-server", "dns", "control"), listOf("control", "pihole", "vpn")),
            machine("papaya", "node", "ucore", listOf("cloud", "vault", "paperless", "backup"), listOf("cloud", "vault", "paperless")),
            machine("sorbet", "node", "ucore", listOf("media", "downloader"), listOf("media", "downloads")),
            machine("lab1", "bare", "coreos", emptyList(), emptyList(), next = "write the ISO to a stick", site = "office"),
            machine("gate-b", "node", "debian", listOf("vpn-server"), emptyList(), standbyOf = "gate"),
        ),
        listOf("papaya", "sorbet"),
    )
    private val look = Look(
        1795000000L,
        mapOf(
            "gate" to Health("gate", State.Ok, emptyList(), listOf("applied yesterday")),
            "papaya" to Health(
                "papaya", State.Warn, listOf("a restart is waiting: the kernel was updated"), emptyList(),
                listOf(
                    Container("nextcloud", "nextcloud:31", "running", "healthy", true, false, true),
                    Container("vaultwarden", "vaultwarden:1.34", "running", "unhealthy", true, false, true),
                    Container("paperless", "paperless-ngx:2", "exited", "", false, false, true),
                ),
                listOf(KiwiUnit("kiwi-update", "failed", "failed"), KiwiUnit("kiwi-runbook", "inactive", "dead")),
                troubles = listOf(
                    Trouble("a restart is waiting: the kernel was updated", "It installed updates and restarts by itself in its update window. Nothing to do.", emptyList()),
                    Trouble("the VPN client wg-office does not forward", "", listOf(ProblemAction("Apply", "apply", "", ""))),
                ),
            ),
            "sorbet" to Health(
                "sorbet", State.Down, listOf("unreachable: connection timed out"), emptyList(),
                troubles = listOf(
                    Trouble(
                        "unreachable: connection timed out", "It did not answer. Is it switched on and online?",
                        listOf(ProblemAction("Recovery", "", "", "recovery"), ProblemAction("Disk unlock", "", "", "unlock-picture")),
                    ),
                ),
            ),
        ),
        null,
        listOf(Emergency("machine:sorbet", "sorbet does not answer, and it runs the network's DNS.", 1795000000L, "")),
    )
    private val seen = Seen(network = network, look = look)

    // only when pictures are asked for: the release build has no activity to draw them in
    private val compose = if (System.getProperty("kiwi.pictures") == "true") createComposeRule() else null

    @get:Rule
    val rule: org.junit.rules.TestRule = compose ?: org.junit.rules.TestRule { base, _ -> base }

    /**
     * A picture with Compose's clock stopped: a spinner or a shimmer that animates for ever never
     * lets a picture settle otherwise. A second of frames is played first, for what fades in.
     */
    private fun picture(name: String, dark: Boolean = System.getProperty("kiwi.dark") == "true", content: @Composable () -> Unit) {
        val compose = compose ?: return
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                KiwiTheme(darkTheme = dark) { Surface { content() } }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onRoot().captureRoboImage("build/pictures/$name.png")
    }

    /** The same with the whole screen, a dialog or a menu over the page: [first] opens it. */
    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    private fun screen(name: String, first: (androidx.compose.ui.test.junit4.ComposeContentTestRule) -> Unit = {}, content: @Composable () -> Unit) {
        val compose = compose ?: return
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                KiwiTheme(darkTheme = System.getProperty("kiwi.dark") == "true") { Surface { content() } }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        first(compose)
        // a menu's popup is a window of its own: it opens once the main looper has run
        repeat(20) {
            compose.mainClock.advanceTimeByFrame()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        }
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/pictures/$name.png")
    }

    // a reinstall over the network (kiwi-server's netboot): waiting with Cancel, failed with Reinstall…, the question, the ⋮ greyed
    private val waits = NetbootState("held", System.currentTimeMillis() / 1000 + 2 * 3600, "sorbet", "", "20261209-090000-n0", true, "")

    @Test
    fun machineNetboot() = picture("machine-netboot") {
        MachineScreen(seen, "papaya", null, {}, {}, onRun = {}, onService = { _, _ -> }, netboot = waits, onNetboot = { _, _ -> })
    }

    @Test
    fun machineNetbootFailed() = picture("machine-netboot-failed", dark = true) {
        MachineScreen(
            seen, "papaya", null, {}, {}, onRun = {}, onService = { _, _ -> },
            netboot = NetbootState("failed", null, "sorbet", "sorbet did not answer: its netboot app is not running", "", true, ""), onNetboot = { _, _ -> },
        )
    }

    @Test
    fun netbootAsk() = screen("netboot-ask") {
        MachineScreen(seen, "papaya", null, {}, {}, onRun = {}, onService = { _, _ -> })
        NetbootAsk("papaya", waits.copy(state = "none", until = null), {}, {})
    }

    @Test
    fun netbootMenuOff() = screen("netboot-menu-off", first = {
        it.onNodeWithContentDescription("More").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    }) {
        MachineScreen(
            seen, "papaya", null, {}, {}, onRun = {}, onService = { _, _ -> },
            netboot = NetbootState("none", null, "", "", "", false, "No machine at its site (home) runs the netboot app: add netboot to a node there"),
            onNetboot = { _, _ -> },
        )
    }

    private val logins = listOf(
        Login("Nextcloud", "https://cloud.papaya.home", "admin", "correct horse battery", ""),
        Login("Vaultwarden", "https://vault.papaya.home", "", null, "The first account is yours."),
    )
    private val activity = Activity(
        listOf(Job("20261118-054012-a1b2c3", "apply", listOf("papaya"), "owner", "ok"), Job("20261117-221500-d4e5f6", "update", listOf("gate", "sorbet"), "owner", "failed")),
        listOf(
            Entry("2026-11-18T05:40:12+0100", "phone", "fetched the fleet", emptyList()),
            Entry("2026-11-18T05:39:00+0100", "owner", "logins shown", listOf("papaya")),
        ),
    )
    private val fine = Seen(network = network, look = Look(1795000000L, network.machines.associate { it.name to Health(it.name, State.Ok, emptyList(), emptyList()) }, null))
    private val membership = Membership("https://control.gate.home", "pixel", "0123", "")

    @Test
    fun home() = picture("home") { HomeScreen(seen, "control.gate.home", {}, {}, {}, {}, {}) }

    @Test
    fun homeSites() = picture("home-sites") {
        HomeScreen(
            fine, "control.gate.home", {}, {}, {},
            table = MachineTable(
                7, 7, false, "", emptyList(), listOf("home", "office"),
                listOf(
                    TableGroup("Masters", true, "ok", true, listOf(StateCount("ok", "fine", "ok", 2)), listOf(TableMachine("gate", "ok", "master", "Master", "", "home", false), TableMachine("gate-b", "ok", "master", "Standby of gate", "gate", "home", false)), emptyList()),
                    TableGroup("home", false, "bad", false, listOf(StateCount("down", "not reachable", "bad", 1)), listOf(TableMachine("sorbet", "down", "node", "Node", "", "home", false), TableMachine("papaya", "ok", "node", "Node", "", "home", false)), listOf(TableDesktop("annas-laptop", "on", "home"))),
                    TableGroup("office", false, "ok", true, listOf(StateCount("ok", "fine", "ok", 3)), listOf(TableMachine("lab1", "ok", "node", "Node", "", "office", false)), listOf(TableDesktop("ben-pc", "away", "office"), TableDesktop("carl-pc", "on", "office"))),
                ),
            ),
        )
    }

    // a network restored from a network backup that waits to be published: the page's banner, first
    @Test
    fun homeRestored() = picture("home-restored") {
        HomeScreen(fine.copy(network = network.copy(restored = io.github.derlocke_ng.kiwi.core.Restored(1765300000L))), "control.gate.home", {}, {}, {}, onPublishRestored = {})
    }

    @Test
    fun restoredPublish() = picture("restored-publish") { PublishDialog(listOf("laptop", "old-phone", "desk-pc"), {}, {}) }

    // Home, Machines and Services as the control page shows them on a phone, from what kiwi-server's page preview answers
    private fun fixture(name: String) = javaClass.getResource("/pages/$name.json")!!.readText()

    @Test
    fun sidebar() = picture("sidebar", dark = true) {
        androidx.compose.foundation.layout.Column {
            TopBar("damson.internal", back = false, onMenu = {})
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) { MenuPanel(null, "/activity", {}) {} }
        }
    }

    /** A network a person gave a name (kiwi-server 2.454): the menu's heading and Overview's title. */
    @Test
    fun namedMenu() = picture("network-name-menu", dark = true) {
        androidx.compose.foundation.layout.Column {
            TopBar("papaya.internal", back = false, onMenu = {}, bar = BarState().apply { title = "Overview"; sub = "checked 09:20" }, named = "Berg")
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) {
                MenuPanel(null, "/activity", {}, io.github.derlocke_ng.kiwi.core.NetworkName("Berg", "papaya.internal")) {}
            }
        }
    }

    @Test
    fun namedHome() = picture("network-name-home", dark = true) {
        val bar = androidx.compose.runtime.remember { BarState() }
        androidx.compose.runtime.CompositionLocalProvider(LocalBar provides bar) {
            androidx.compose.foundation.layout.Column {
                TopBar("papaya.internal", back = false, onMenu = {}, bar = bar, named = "Berg")
                PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("home")), {}, noWays)
            }
        }
    }

    @Test
    fun appHome() = picture("app-home", dark = true) {
        val bar = androidx.compose.runtime.remember { BarState() }
        androidx.compose.runtime.CompositionLocalProvider(LocalBar provides bar) {
            androidx.compose.foundation.layout.Column {
                TopBar("damson.internal", back = false, onMenu = {}, bar = bar)
                PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("home")), {}, noWays, actions = {
                    androidx.compose.material3.IconButton(onClick = {}) { androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(io.github.derlocke_ng.kiwi.R.drawable.ic_search), contentDescription = null) }
                    AddMenu {}
                })
            }
        }
    }

    @Test
    fun appMachine() = picture("app-machine", dark = true) {
        val bar = androidx.compose.runtime.remember { BarState() }
        androidx.compose.runtime.CompositionLocalProvider(LocalBar provides bar) {
            androidx.compose.foundation.layout.Column {
                TopBar("damson.internal", back = true, onMenu = {}, bar = bar)
                PlaceScreen("/hosts/quince", io.github.derlocke_ng.kiwi.Shown(value = place("hosts_quince")), {}, noWays)
            }
        }
    }

    // The stores' pictures: copied into fastlane/metadata by hand (docs/stores.md)
    private fun inStore(name: String, title: String, dark: Boolean = false, back: Boolean = false, content: @Composable () -> Unit) = picture("store-$name", dark) {
        val bar = androidx.compose.runtime.remember { BarState() }
        androidx.compose.runtime.CompositionLocalProvider(LocalBar provides bar) {
            Column {
                TopBar(title, back = back, onMenu = {}, bar = bar)
                content()
            }
        }
    }

    @Test
    fun storeHome() = inStore("1-home", "Overview") { PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("home")), {}, noWays) }

    @Test
    fun storeMachines() = inStore("2-machines", "Machines", dark = true) { PlaceScreen("/machines", io.github.derlocke_ng.kiwi.Shown(value = place("machines")), {}, noWays) }

    @Test
    fun storeMachine() = inStore("3-machine", "quince", back = true) { PlaceScreen("/hosts/quince", io.github.derlocke_ng.kiwi.Shown(value = place("hosts_quince")), {}, noWays) }

    @Test
    fun storeBackups() = inStore("4-backups", "Backups", dark = true, back = true) { PlaceScreen("/backups", io.github.derlocke_ng.kiwi.Shown(value = place("backups")), {}, noWays) }

    @Test
    fun storePeople() = picture("store-5-services") { NetworkScreen(visit.url, "ab12cd34", Shown(value = registry), {}, { _, _ -> }, {}) }

    @Test
    fun storeVpn() = picture("store-6-vpn", dark = true) { VpnScreen(vpnOn, Adding("pixel"), {}, {}, { _, _, _ -> }, {}, {}, mayBeByItself = true) }

    @Test
    fun jobStopped() = picture("job-stopped") {
        val job = io.github.derlocke_ng.kiwi.core.Job(
            "20261212-225600-a1b2", "update", emptyList(), "phone", "failed",
            summary = io.github.derlocke_ng.kiwi.core.JobSummary(
                listOf(
                    io.github.derlocke_ng.kiwi.core.JobStep("crumble-b", "failed", "", "pihole.crumble.internal does not answer"),
                    io.github.derlocke_ng.kiwi.core.JobStep("crumble", "left", "", ""),
                    io.github.derlocke_ng.kiwi.core.JobStep("damson", "left", "", ""),
                ),
                "crumble-b failed: stopped there", listOf("crumble", "damson"),
            ),
        )
        JobScreen(io.github.derlocke_ng.kiwi.Followed("20261212-225600-a1b2", job, "TASK [x]\nfatal: crumble-b", 0, "failed"), "20261212-225600-a1b2", {}, {}, onAgain = { _, _ -> })
    }

    /** A place of the control page as Kiwi draws it, from what kiwi-server's page preview answered (test/resources/places). */
    private fun place(name: String) = io.github.derlocke_ng.kiwi.core.Places.of(
        kotlinx.serialization.json.Json.parseToJsonElement(javaClass.getResource("/places/$name.json")!!.readText()) as kotlinx.serialization.json.JsonObject,
    )!!

    private val noWays = PlaceWays({ _, _, _ -> }, { _, _, _, _ -> }, {}, {}, {}, {})

    /** The lists of a large network (kiwi-server's long_lists): a search, 50 rows, Show 50 more; the map with a box for each site, and one opened. */
    private fun longList(name: String, path: String, of: String) = picture(name, dark = true) {
        val bar = androidx.compose.runtime.remember { BarState() }
        androidx.compose.runtime.CompositionLocalProvider(LocalBar provides bar) {
            androidx.compose.foundation.layout.Column {
                TopBar("papaya.internal", back = true, onMenu = {}, bar = bar)
                PlaceScreen(path, io.github.derlocke_ng.kiwi.Shown(value = place(of)), {}, noWays)
            }
        }
    }

    /** Reboot of a machine whose disk waits for a person: the switch in the question. */
    @Test
    fun askReboot() = screen("ask-reboot", first = { it.onNodeWithText("Reboot…").performClick() }) {
        val place = io.github.derlocke_ng.kiwi.core.Places.of(
            kotlinx.serialization.json.Json.parseToJsonElement(
                """{"place": {"key": "x", "title": "quince", "sub": "", "parts": [{"kind": "group", "title": "", "rows": [{"title": "quince", "buttons": [{"label": "Reboot…", "do": "r"}]}]}]},
                   "acts": {"r": {"post": "/run", "fields": {}, "verb": "Reboot", "confirm": "Reboot quince? It is away for a few minutes. Its disk waits for its LUKS password: Unlock it too sends it.",
                   "switch": {"name": "no-unlock", "label": "Unlock it too", "off": true}}}}""",
            ) as kotlinx.serialization.json.JsonObject,
        )
        PlaceScreen("/hosts/quince", io.github.derlocke_ng.kiwi.Shown(value = place), {}, PlaceWays({ _, doing, then -> then(place!!.acts!![doing]) }, { _, _, _, _ -> }, {}, {}, {}, {}))
    }

    /** Changed, a form's Save stays at the foot of the screen. */
    @Test
    fun longSaveAtFoot() = screen("long-save-at-foot", first = { it.onNodeWithText("Every app").performClick() }) {
        val bar = androidx.compose.runtime.remember { BarState() }
        androidx.compose.runtime.CompositionLocalProvider(LocalBar provides bar) {
            androidx.compose.foundation.layout.Column {
                TopBar("papaya.internal", back = true, onMenu = {}, bar = bar)
                PlaceScreen("/access", io.github.derlocke_ng.kiwi.Shown(value = place("access_many")), {}, noWays)
            }
        }
    }

    @Test
    fun longAccounts() = longList("long-accounts", "/accounts", "accounts_many")

    @Test
    fun longSearched() = longList("long-searched", "/accounts", "accounts_many_q")

    @Test
    fun longServices() = longList("long-services", "/services", "services_many")

    @Test
    fun longAccess() = longList("long-access", "/access", "access_many_q")

    private fun map(name: String) = io.github.derlocke_ng.kiwi.core.Pages.homeOf(fixture(name)).map!!

    @Test
    fun longMap() = picture("long-map", dark = true) { MapView(map("map_sites")) {} }

    @Test
    fun longMapSite() = picture("long-map-site", dark = true) { MapView(map("map_site")) {} }

    /** A machine's backup opened (kiwi-server 2.457): its apps, whose files, a folder with two ticks; then what is waited for, and a folder that did not open. */
    private fun inBackup(name: String, look: io.github.derlocke_ng.kiwi.BackupLook) = picture(name, dark = true) {
        val bar = androidx.compose.runtime.remember { BarState() }
        androidx.compose.runtime.CompositionLocalProvider(LocalBar provides bar) {
            androidx.compose.foundation.layout.Column {
                TopBar("papaya.internal", back = true, onMenu = {}, bar = bar)
                BackupScreen(look, BackupWays(), noWays, fetching = false)
            }
        }
    }

    private fun folderOf(name: String) = io.github.derlocke_ng.kiwi.BackupFolder(1, io.github.derlocke_ng.kiwi.core.BackupAsk("/api/machines/papaya/backups/ls", "{}"), place(name))

    @Test
    fun backupApps() = inBackup("backup-apps", io.github.derlocke_ng.kiwi.BackupLook(listOf(folderOf("backup_apps"))))

    @Test
    fun backupPeople() = inBackup("backup-people", io.github.derlocke_ng.kiwi.BackupLook(listOf(folderOf("backup_people"))))

    @Test
    fun backupFolder() = inBackup("backup-folder", folderOf("backup_files").let { f ->
        val here = f.answer.place!!.objs("parts").first().o("here").toString()
        io.github.derlocke_ng.kiwi.BackupLook(listOf(f), at = here, ticked = mapOf("\"Holiday Norway\"" to null, "\"VID_2069.mp4\"" to 182_000_000L))
    })

    @Test
    fun backupOpening() = inBackup("backup-opening", io.github.derlocke_ng.kiwi.BackupLook(asking = true))

    @Test
    fun backupMuch() {
        val compose = compose ?: return
        compose.setContent { KiwiTheme(darkTheme = true) { MuchDialog(io.github.derlocke_ng.kiwi.MuchOfBackup("", "", "Photos.zip", 61_000_000_000, null)) {} } }
        compose.onNode(androidx.compose.ui.test.isDialog()).captureRoboImage("build/pictures/backup-much.png")
    }

    @Test
    fun backupRefused() = inBackup("backup-refused", io.github.derlocke_ng.kiwi.BackupLook(listOf(folderOf("backup_people")), problem = io.github.derlocke_ng.kiwi.core.Problem.Refused, detail = "This folder is not in this backup."))

    /** Disk unlock as kiwi-server 1228 has it: quince waits, every machine with At boot, Tang, Boot SSH and Self-unlock. */
    @Test
    @Config(qualifiers = "w411dp-h1600dp-420dpi")
    fun placeUnlock() = picture("place-unlock", dark = true) {
        PlaceScreen("/unlock", io.github.derlocke_ng.kiwi.Shown(value = place("unlock")), {}, noWays)
    }

    /** A laptop that waits in a hotel (kiwi-server's 461): the line on top of every other screen, its own page, and its choice there. */
    @Test
    @Config(qualifiers = "w411dp-h500dp-420dpi")
    fun awayLine() = picture("away-line", dark = true) {
        Column {
            NowBar(pcs = listOf(io.github.derlocke_ng.kiwi.core.Wait("dev-1", 5, pc = true, away = true)))
            PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("home")), {}, noWays)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1250dp-420dpi")
    fun awayLaptop() = screen("away-laptop", first = { it.onNodeWithText("On demand").performClick() }) {
        PlaceScreen("/desktops/dev-1", io.github.derlocke_ng.kiwi.Shown(value = place("laptop_away")), {}, noWays)
    }

    /** Its Tang server on Disk unlock: the question before it is publicly available, and each laptop's choice once it is. */
    @Test
    @Config(qualifiers = "w411dp-h1600dp-420dpi")
    fun awayPublicAsk() = screen("away-public-ask", first = {
        it.onAllNodesWithText("papaya").onLast().performClick()
        it.mainClock.advanceTimeBy(1_000)
    }) { PlaceScreen("/unlock", io.github.derlocke_ng.kiwi.Shown(value = place("unlock_away_off")), {}, noWays) }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-420dpi")
    fun awayPublicOn() = screen("away-public-on", first = { it.onAllNodesWithText("papaya").onLast().performClick() }) {
        PlaceScreen("/unlock", io.github.derlocke_ng.kiwi.Shown(value = place("unlock_away_on")), {}, noWays)
    }

    /** The PCs of VPN groups on Disk unlock (kiwi-server after 2.450): On demand, Automatic until 17:12, and one with a computer of its own way. */
    @Test
    @Config(qualifiers = "w411dp-h1000dp-420dpi")
    fun placeUnlockGroups() = picture("place-unlock-groups", dark = true) {
        PlaceScreen("/unlock", io.github.derlocke_ng.kiwi.Shown(value = place("unlock_groups")), {}, noWays)
    }

    /** Choose data… where an apply stopped with a question: one app with a button for each side, and several in one form. */
    @Test
    fun placeWhichData() = picture("place-which-data", dark = true) { PlaceScreen("/hosts/quince/data", io.github.derlocke_ng.kiwi.Shown(value = place("which_data")), {}, noWays) }

    @Test
    fun placeWhichDataTwo() = picture("place-which-data-two", dark = true) { PlaceScreen("/hosts/quince/data", io.github.derlocke_ng.kiwi.Shown(value = place("which_data_two")), {}, noWays) }

    /** Linked networks with End link… in each one's menu, and one whose other side ended it (kiwi-server's backlog 698). */
    @Test
    @Config(qualifiers = "w411dp-h1700dp-420dpi")
    fun placeLinkEnd() = picture("place-link-end", dark = true) { PlaceScreen("/federation", io.github.derlocke_ng.kiwi.Shown(value = place("link_end")), {}, noWays) }

    @Test
    @Config(qualifiers = "w411dp-h1700dp-420dpi")
    fun placeOffboard() = picture("place-offboard", dark = true) { PlaceScreen("/accounts/offboard/carla", io.github.derlocke_ng.kiwi.Shown(value = place("offboard")), {}, noWays) }

    @Test
    @Config(qualifiers = "w411dp-h1700dp-420dpi")
    fun placeOffboardAlone() = picture("place-offboard-alone", dark = true) { PlaceScreen("/accounts/offboard/carla", io.github.derlocke_ng.kiwi.Shown(value = place("offboard_alone")), {}, noWays) }

    @Test
    @Config(qualifiers = "w411dp-h1700dp-420dpi")
    fun placeOffboardDue() = picture("place-offboard-due", dark = true) { PlaceScreen("/accounts/offboard/amara", io.github.derlocke_ng.kiwi.Shown(value = place("offboard_due")), {}, noWays) }

    @Test
    fun placeOffboardLinks() = picture("place-offboard-links", dark = true) { PlaceScreen("/accounts/offboard/amara", io.github.derlocke_ng.kiwi.Shown(value = place("offboard_links")), {}, noWays) }

    @Test
    fun placeOffboardAgain() = picture("place-offboard-again", dark = true) { PlaceScreen("/accounts/offboard/amara", io.github.derlocke_ng.kiwi.Shown(value = place("offboard_again")), {}, noWays) }

    @Test
    fun placeOffboardLong() = picture("place-offboard-long", dark = true) { PlaceScreen("/accounts/offboard/amara", io.github.derlocke_ng.kiwi.Shown(value = place("offboard_long")), {}, noWays) }

    @Test
    fun placeOffboardGoing() = picture("place-offboard-going", dark = true) { PlaceScreen("/accounts/offboard/carla", io.github.derlocke_ng.kiwi.Shown(value = place("offboard_going")), {}, noWays) }

    @Test
    fun placeSignOn() = picture("place-sign-on", dark = true) { PlaceScreen("/accounts/sign-on/papaya/paperless", io.github.derlocke_ng.kiwi.Shown(value = place("sign_on")), {}, noWays) }

    /** A hosting provider without a page for the sign-in: its keys typed in Kiwi. */
    @Test
    fun hosterKeys() = screen("hoster-keys") {
        androidx.compose.material3.Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp)) {
                HosterAsk(listOf(io.github.derlocke_ng.kiwi.core.HosterKey("id", "Client ID", false, "In its panel, under API"), io.github.derlocke_ng.kiwi.core.HosterKey("secret", "Client secret", true, "")), true) {}
            }
        }
    }

    /** A machine's Disks (kiwi-server 1271), with tests/test_datadisk.py's drives: Use for data… and Add data disk. */
    @Test
    @Config(qualifiers = "w411dp-h2000dp-420dpi")
    fun placeDisks() = picture("place-disks", dark = true) {
        PlaceScreen("/hosts/quince/disks", io.github.derlocke_ng.kiwi.Shown(value = place("disks")), {}, noWays)
    }

    /** Write card… (kiwi-server 2.444): the drives in papaya's card reader, from kiwi-server's own place with its made-up drives. */
    @Test
    fun placeCard() = picture("place-card", dark = true) {
        PlaceScreen("/hosts/loquat/card", io.github.derlocke_ng.kiwi.Shown(value = place("card")), {}, noWays)
    }

    /** An SD card before it is written: what is on it, and Write. */
    @Test
    fun placeCardDrive() = picture("place-card-drive", dark = true) {
        PlaceScreen("/hosts/loquat/card?on=papaya", io.github.derlocke_ng.kiwi.Shown(value = place("card_drive")), {}, noWays)
    }

    /** A USB stick: written only with its name typed. */
    @Test
    fun placeCardTyped() = picture("place-card-typed", dark = true) {
        PlaceScreen("/hosts/loquat/card?on=papaya", io.github.derlocke_ng.kiwi.Shown(value = place("card_drive_typed")), {}, noWays)
    }

    /** No machine has a card in its reader. */
    @Test
    fun placeCardNone() = picture("place-card-none", dark = true) {
        PlaceScreen("/hosts/loquat/card", io.github.derlocke_ng.kiwi.Shown(value = place("card_none")), {}, noWays)
    }

    /** The card written in papaya's reader: where it goes now. */
    @Test
    fun jobCard() = picture("job-card", dark = true) {
        JobScreen(
            Followed(id = "20261227-111500-d4e5f6", job = Job("20261227-111500-d4e5f6", "card", listOf("loquat", "papaya"), "pixel", "ok"), text = "written\n", state = "ok"),
            "20261227-111500-d4e5f6", {}, {},
        )
    }

    /** A board's image not made: why, in the control node's sentence, above the log. */
    @Test
    fun jobBuildFailed() = picture("job-build-failed", dark = true) {
        val why = "Armbian has no kernel ready for this build: choose an older Build version in its Settings, Armbian, or turn on Build kernel there (hours on yuzu)"
        JobScreen(
            Followed(
                id = "20261227-035909-2a913b",
                job = Job("20261227-035909-2a913b", "build", listOf("loquat"), "control", "failed", error = why),
                text = "Artifact is not available in remote cache\nerror: loquat: $why\nerror: failed: loquat\n", state = "failed",
            ),
            "20261227-035909-2a913b", {}, {},
        )
    }

    /** Use for data… of an empty disk: one way, said before it. */
    @Test
    fun placeDiskUse() = picture("place-disk-use", dark = true) {
        PlaceScreen("/hosts/quince/disks/use?disk=ata-WDC_WD20EFAX-68B2RN1_WD-WX12D80", io.github.derlocke_ng.kiwi.Shown(value = place("disk_use")), {}, noWays)
    }

    /** Use for data… of a disk with data: Keep its data, or Erase it with its name typed. */
    @Test
    @Config(qualifiers = "w411dp-h1400dp-420dpi")
    fun placeDiskErase() = picture("place-disk-erase", dark = true) {
        PlaceScreen("/hosts/quince/disks/use?disk=ata-ST4000VN008-2DR166_ZDH1ABCD", io.github.derlocke_ng.kiwi.Shown(value = place("disk_erase")), {}, noWays)
    }

    @Test
    fun placeInspect() = picture("place-inspect", dark = true) {
        PlaceScreen("/hosts/crumble/inspect", io.github.derlocke_ng.kiwi.Shown(value = place("inspect")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2000dp-420dpi")
    fun about() = picture("about") { AboutScreen({}, {}) }

    @Test
    fun licence() = picture("licence", dark = true) { LicenceScreen("kiwi") }

    @Test
    fun appLog() = picture("app-log", dark = true) {
        val at = 1_798_300_000_000L
        AppLogScreen(
            listOf(
                at to io.github.derlocke_ng.kiwi.Notice(io.github.derlocke_ng.kiwi.Notice.What.Back, id = "nashi"),
                at - 240_000 to io.github.derlocke_ng.kiwi.Notice(io.github.derlocke_ng.kiwi.Notice.What.Said, id = "The invite is revoked."),
                at - 900_000 to io.github.derlocke_ng.kiwi.Notice(io.github.derlocke_ng.kiwi.Notice.What.Allowed, id = "pixel"),
                at - 3_600_000 to io.github.derlocke_ng.kiwi.Notice(io.github.derlocke_ng.kiwi.Notice.What.Saved),
            ),
            {}, {},
        )
    }

    @Test
    fun placeCompliance() = picture("place-compliance") {
        PlaceScreen("/compliance?rule=NIS2", io.github.derlocke_ng.kiwi.Shown(value = place("compliance")), {}, noWays)
    }

    @Test
    fun placeInstallMedia() = picture("place-install-media") {
        Column {
            MediaFetchLine(io.github.derlocke_ng.kiwi.MediaFetch("crumble", "crumble.iso", 300L shl 20, 812L shl 20, "running")) {}
            PlaceScreen("/hosts/crumble/install-media", io.github.derlocke_ng.kiwi.Shown(value = place("install_media")), {}, PlaceWays({ _, _, _ -> }, { _, _, _, _ -> }, {}, {}, {}, {}, fetch = {}))
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h4200dp-420dpi")
    fun placeHome() = picture("place-home", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("home")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h3600dp-420dpi")
    fun placeServices() = picture("place-services", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("services")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2600dp-420dpi")
    fun placeMachines() = picture("place-machines", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("machines")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-420dpi")
    fun placeDevices() = picture("place-devices", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("devices")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h4200dp-420dpi")
    fun placeAccounts() = picture("place-accounts", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("accounts")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h4200dp-420dpi")
    fun placeAccountsReview() = picture("place-accounts-review", dark = true) {
        androidx.compose.runtime.CompositionLocalProvider(LocalRowsOpen provides setOf("Review")) {
            PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("accounts")), {}, noWays)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-420dpi")
    fun placeAccess() = picture("place-access", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("access")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2600dp-420dpi")
    fun placeMachine() = picture("place-machine", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("hosts_quince")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h3600dp-420dpi")
    fun placeMachineServices() = picture("place-machine-services", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("hosts_quince_tab=services")), {}, noWays)
    }

    /** The logins as a page of their own (kiwi-server 2.452), one that is there for when the account fails opened. */
    @Test
    @Config(qualifiers = "w411dp-h1150dp-420dpi")
    fun placeLogins() = screen("place-logins", { it.onAllNodesWithText("Files (Nextcloud)")[0].performClick() }) {
        PlaceScreen("/hosts/papaya/logins", io.github.derlocke_ng.kiwi.Shown(value = place("hosts_papaya_logins")), {}, noWays)
    }

    /** The same where nobody has an account: every login is the admins'. */
    @Test
    @Config(qualifiers = "w411dp-h1000dp-420dpi")
    fun placeLoginsAlone() = picture("place-logins-alone", dark = true) {
        PlaceScreen("/hosts/papaya/logins", io.github.derlocke_ng.kiwi.Shown(value = place("hosts_papaya_logins_alone")), {}, noWays)
    }

    /** A reset link for somebody's account (kiwi-server's backlog 834): the form, the link where the person could not be told, the line that person has. */
    @Test
    fun resetLink() = longList("reset-link", "/accounts/link/amara", "account_link")

    @Test
    fun resetLinkLine() = longList("reset-link-line", "/", "home_reset_link")

    @Test
    fun resetLinkUntold() = screen("reset-link-untold") {
        ShownOnceDialog(io.github.derlocke_ng.kiwi.core.ShownOnce("Reset link", "https://id.papaya.internal/ui/reset?token=made-up-made-up", "Give it to amara.", "The link works once within a day.", "We could not tell the person."), {})
    }

    @Test
    fun placeLoginsPassword() = screen("place-logins-password") {
        ShownOnceDialog(io.github.derlocke_ng.kiwi.core.ShownOnce("papaya: Files (Nextcloud)", "made-up-Quince-7", "User name: admin", ""), {})
    }

    /** The page's Sign SSH key on Controllers, and the QR code of Use this network. */
    @Test
    @Config(qualifiers = "w411dp-h800dp-420dpi")
    fun placeSlots() = picture("place-slots", dark = true) {
        androidx.compose.foundation.layout.Column {
            SshSignPart("Sign SSH key", io.github.derlocke_ng.kiwi.KeysShown()) { _, _ -> }
            Qr("https://status.papaya.home/#use=ab12CD")
            OnThePage("switch", "") {}
        }
    }

    /** Its logins, where Logins… leads: one password shown. */
    @Test
    @Config(qualifiers = "w411dp-h1100dp-420dpi")
    fun placeMachineLogins() {
        val logins = listOf(
            io.github.derlocke_ng.kiwi.core.Login("Accounts (Kanidm)", "https://accounts.papaya.home", "", null, "Each person logs in with their own account."),
            io.github.derlocke_ng.kiwi.core.Login("Files (Nextcloud)", "https://cloud.papaya.home", "admin", "made-up-Quince-7", ""),
            io.github.derlocke_ng.kiwi.core.Login("LUKS password", "", "", "made-up-Medlar-3", "Asked for at boot."),
        )
        screen("place-machine-logins", { it.onAllNodesWithText("Show")[0].performClick() }) {
            val part = kotlinx.serialization.json.Json.parseToJsonElement("""{"place": {"key": "machine", "title": "quince", "sub": "node", "parts": [
                {"kind": "group", "title": "Open a service", "rows": [{"title": "Files", "sub": "cloud.papaya.home"}, {"title": "Logins", "sub": "What to type when a service asks you to log in", "go": "logins:quince", "buttons": [{"label": "Logins…", "do": "logins:quince", "style": "suggested"}]}]},
                {"kind": "slot", "name": "logins"}]}}""") as kotlinx.serialization.json.JsonObject
            PlaceScreen("/hosts/quince?tab=services", io.github.derlocke_ng.kiwi.Shown(value = io.github.derlocke_ng.kiwi.core.Places.of(part)), {}, noWays, slot = { _, _ ->
                LoginsPart("quince", io.github.derlocke_ng.kiwi.Shown(value = logins)) {}
            })
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-420dpi")
    fun placeMachineDown() = picture("place-machine-down", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("hosts_medlar")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2600dp-420dpi")
    fun placeBackups() = picture("place-backups", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("backups")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2600dp-420dpi")
    fun placeControllers() = picture("place-controllers", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("controllers")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h3000dp-420dpi")
    fun placeActivity() = picture("place-activity", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("activity")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2600dp-420dpi")
    fun placeHelp() = picture("place-help", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("help")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2000dp-420dpi")
    fun placeModules() = picture("place-modules", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("modules")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-420dpi")
    fun placeDesktop() = picture("place-desktop", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("desktops_desk")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-420dpi")
    fun placeDesktopSettings() = picture("place-desktop-settings") {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("desk_settings")), {}, noWays)
    }

    @Test
    fun placeChanges() = picture("place-changes") {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("changes")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-420dpi")
    fun placeLinked() = picture("place-linked", dark = true) {
        PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("federation")), {}, noWays)
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-420dpi")
    fun overview1248() = picture("overview-1248", dark = true) {
        // kiwi-server 1248: the first line leads to the machines it counts, Problems before the counts, the counts as chips, the bar of a job
        androidx.compose.foundation.layout.Column {
            TopBar("damson.internal", back = false, onMenu = {})
            NowBar(applying = io.github.derlocke_ng.kiwi.core.ApplyingBar("run", "Applying", "6 of 9", "1 failed", 0.66f, "/jobs/a1", "Open job", "a1"))
            HomeScreen(fine, "control.gate.home", {}, {}, {}, page = io.github.derlocke_ng.kiwi.core.Pages.homeOf(fixture("home-1248")), onRun = { _, _ -> }, onAdd = {}, onUnlock = {})
        }
    }

    @Test
    fun applyingBars() = picture("applying-bars", dark = true) {
        androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            ApplyingRow(io.github.derlocke_ng.kiwi.core.ApplyingBar("run", "Applying", "waiting", "", null, "/jobs/a1", "Open job", "a1")) {}
            ApplyingRow(io.github.derlocke_ng.kiwi.core.ApplyingBar("run", "Updating", "2 of 9", "", 0.22f, "/jobs/a2", "Open job", "a2")) {}
            ApplyingRow(io.github.derlocke_ng.kiwi.core.ApplyingBar("run", "Applying", "3 of 5", "", 0.6f, "/", "Show", "")) {}
            ApplyingRow(io.github.derlocke_ng.kiwi.core.ApplyingBar("bad", "Applied", "8 of 9", "1 failed", null, "/jobs/a3", "Open job", "a3")) {}
            ApplyingRow(io.github.derlocke_ng.kiwi.core.ApplyingBar("bad", "Reboot failed", "", "", null, "/jobs/a4", "Open job", "a4")) {}
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h4200dp-420dpi")
    fun homePage() = picture("home-page", dark = true) {
        HomeScreen(fine, "control.gate.home", {}, {}, {}, page = io.github.derlocke_ng.kiwi.core.Pages.homeOf(fixture("home")), onRun = { _, _ -> }, onAdd = {})
    }

    @Test
    fun homeStoreClosedKey() = picture("home-store-closed-key") {
        androidx.compose.runtime.CompositionLocalProvider(LocalStoreWay provides io.github.derlocke_ng.kiwi.core.StoreTap.Way.Key) {
        HomeScreen(fine, "control.gate.home", {}, {}, {}, page = io.github.derlocke_ng.kiwi.core.Pages.homeOf(fixture("home")), onAdd = {}, onOpenStore = {})
        }
    }

    @Test
    fun homeStoreClosedOthers() = picture("home-store-closed-others") {
        androidx.compose.runtime.CompositionLocalProvider(LocalStoreWay provides io.github.derlocke_ng.kiwi.core.StoreTap.Way.Others) {
        HomeScreen(fine, "control.gate.home", {}, {}, {}, page = io.github.derlocke_ng.kiwi.core.Pages.homeOf(fixture("home")), onAdd = {}, onOpenStore = {})
        }
    }

    @Test
    fun homeStoreClosed() = picture("home-store-closed") {
        HomeScreen(fine, "control.gate.home", {}, {}, {}, page = io.github.derlocke_ng.kiwi.core.Pages.homeOf(fixture("home")), onAdd = {}, onOpenStore = {})
    }

    @Test
    fun storePassword() = picture("store-password") {
        // the dialog's content: a text field in a dialog never settles in a picture
        androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
            StorePasswordForm("secret", {}, false, io.github.derlocke_ng.kiwi.core.Problem.Refused to "the password did not open it (or too many tries: wait ten minutes)") {}
        }
    }

    @Test
    fun homePageLight() = picture("home-page-light") {
        HomeScreen(fine, "control.gate.home", {}, {}, {}, page = io.github.derlocke_ng.kiwi.core.Pages.homeOf(fixture("home")), onAdd = {})
    }

    @Test
    @Config(qualifiers = "w411dp-h3000dp-420dpi")
    fun servicesPage() = picture("services-page", dark = true) {
        ServicesScreen(fine, {}, page = io.github.derlocke_ng.kiwi.core.Pages.servicesOf(fixture("services")))
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-420dpi")
    fun machinesPage() = picture("machines-page", dark = true) {
        MachinesScreen(fine, {}, {}, table = Shown(value = MachineTable.of(fixture("machine-table"))), onUpdate = {}, onAddMachine = {})
    }

    @Test
    fun homeDark() = picture("home-dark", dark = true) { HomeScreen(seen, "control.gate.home", {}, {}, {}) }

    @Test
    fun homeFine() = picture("home-fine") { HomeScreen(fine, "control.gate.home", {}, {}, {}) }

    @Test
    fun machines() = picture("machines") { MachinesScreen(seen, {}, {}, onUpdate = {}, onAddMachine = {}) }

    @Test
    fun machineTable() = picture("machine-table", dark = true) {
        MachinesScreen(
            seen, {}, {},
            table = Shown(
                value = MachineTable(
                    6, 6, false, "",
                    listOf(StateCount("down", "not reachable", "bad", 1), StateCount("warn", "wants a look", "warn", 1), StateCount("ok", "fine", "ok", 4)),
                    listOf("home", "office"),
                    listOf(
                        TableGroup(
                            "Masters", true, "ok", true, listOf(StateCount("ok", "fine", "ok", 2)),
                            listOf(TableMachine("gate", "ok", "master", "Master", "", "home", false), TableMachine("gate-b", "ok", "master", "Standby of gate", "gate", "home", false)),
                            emptyList(),
                        ),
                        TableGroup(
                            "home", false, "bad", false, listOf(StateCount("down", "not reachable", "bad", 1), StateCount("warn", "wants a look", "warn", 1)),
                            listOf(TableMachine("sorbet", "down", "node", "Node", "", "home", false), TableMachine("papaya", "warn", "node", "Node", "", "home", false)),
                            listOf(TableDesktop("annas-laptop", "on", "home")),
                        ),
                        TableGroup(
                            "office", false, "ok", true, listOf(StateCount("ok", "fine", "ok", 1)),
                            listOf(TableMachine("lab1", "ok", "node", "Node", "", "office", true)),
                            listOf(TableDesktop("ben-pc", "away", "office")),
                        ),
                    ),
                ),
            ),
        )
    }

    @Test
    fun machine() = picture("machine") { MachineScreen(seen, "papaya", null, {}, {}, onRun = {}, onService = { _, _ -> }) }

    // the lower half of a machine's page: its containers, Kiwi's units, backups
    @Test
    @Config(qualifiers = "w411dp-h1900dp-420dpi")
    fun machineAll() = picture("machine-all") { MachineScreen(seen, "papaya", null, {}, {}, onRun = {}, onService = { _, _ -> }) }

    @Test
    fun machineFirmware() = picture("machine-firmware") {
        MachineScreen(
            seen, "papaya", null, {}, {}, onRun = {}, onService = { _, _ -> },
            firmware = FirmwareOffer(
                "System Firmware 1.2 → 1.3 and UEFI dbx 371 → 405", 2, "a1:1.3,d4:405",
                "It restarts in its update window, 03:00 to 04:00, when its rings answer.", true,
                "Its services are away for a few minutes.", "", "",
            ),
            onFirmware = { _, _ -> },
        )
    }

    @Test
    fun move() = picture("move") {
        MoveScreen(
            "papaya",
            MoveChoice(listOf("cloud", "vault", "paperless"), listOf("sorbet", "lychee"), emptyList()),
            Shown(
                value = MovePlan(
                    "cloud", "cloud.papaya.home",
                    listOf("Nextcloud stops on papaya", "its data and secrets go to sorbet", "sorbet starts it under the same name", "papaya forgets it"),
                    listOf("the people's apps reconnect by themselves"), emptyList(),
                ),
            ),
            false, {}, { _, _, _ -> }, {}, { _, _, _ -> }, { _, _ -> }, startPart = "cloud", startTo = "sorbet",
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h2600dp-420dpi")
    fun machineStandby() = picture("machine-standby") {
        MachineScreen(
            seen, "papaya", null, {}, {}, onRun = {}, onService = { _, _ -> }, onRunPart = { _, _ -> },
            moves = MoveChoice(listOf("cloud", "vault"), listOf("sorbet"), listOf(Standby("vault", "sorbet", 30L), Standby("cloud", "sorbet", 7200L))),
            onMove = {},
        )
    }

    private val addChoices = AddChoices(
        listOf(AddKind("phone", "Smartphone", "Its VPN; with the Kiwi app it may manage the network too. One QR code."), AddKind("pc", "PC or laptop", "A desktop with Kiwi Agent, a managed desktop, or only its VPN.")),
        listOf(AddKind("desktop", "Desktop", ""), AddKind("managed", "Managed desktop", ""), AddKind("vpn", "Only its VPN", "")),
        listOf(AddGroup("admins", "every app and the admin pages", true, false), AddGroup("family", "every app", false, true), AddGroup("guests", "cloud.papaya", false, false)),
        "family", true,
    )

    @Test
    fun add() = picture("add") { AddScreen(Shown(value = addChoices), null, false, null, false, {}, { _, _, _, _, _, _, _ -> }, {}) }

    @Test
    fun addController() = picture("add-controller") { AddScreen(Shown(value = addChoices), null, false, null, true, {}, { _, _, _, _, _, _, _ -> }, {}) }

    private val annas = listOf("anna" to "anna (Anna Berg)", "bert" to "bert (Bert)", "carla" to "carla (Carla)")

    /** Whose the new device is (kiwi-server 2.453): a device in one form, what manages the network in another. */
    private fun whose(what: String, required: Boolean, choices: List<Pair<String, String>>, picked: String) = io.github.derlocke_ng.kiwi.core.PersonField("Person", what, required, picked, choices)
    private val people = addChoices.copy(
        device = whose("If this person leaves, this device is removed too.", false, listOf("" to "Nobody") + annas, "carla"),
        controller = whose("Activity names this person. If they leave, this controller is removed too.", true, annas, "anna"),
    )

    @Test
    fun addPerson() = picture("add-person", dark = true) { AddScreen(Shown(value = people), null, false, null, false, {}, { _, _, _, _, _, _, _ -> }, {}, startKind = "phone") }

    @Test
    fun addPersonController() = picture("add-person-controller", dark = true) { AddScreen(Shown(value = people), null, false, null, true, {}, { _, _, _, _, _, _, _ -> }, {}, startKind = "phone") }

    /** An account made with the device (kiwi-server 2.454), from the control node's own answer. */
    private fun newAccount(name: String, controller: Boolean, made: io.github.derlocke_ng.kiwi.core.AccountMade? = null) = picture(name, dark = true) {
        val said = javaClass.getResource("/answers/add-new-account.json")!!.readText()
        val c = io.github.derlocke_ng.kiwi.core.Add.choicesOf(kotlinx.serialization.json.Json.parseToJsonElement(said) as kotlinx.serialization.json.JsonObject)
        val chosen = if (made != null) c.with(made.person) else c.copy(device = c.device?.copy(default = "+"), controller = c.controller?.copy(default = "+"))
        AddScreen(
            Shown(value = chosen), null, false, made?.let { io.github.derlocke_ng.kiwi.core.Problem.Refused to it.said }, controller, {}, { _, _, _, _, _, _, _ -> }, {},
            startKind = "phone", made = made,
        )
    }

    @Test
    fun addNewAccount() = newAccount("add-new-account", controller = false)

    @Test
    fun addNewAccountController() = newAccount("add-new-account-controller", controller = true)

    @Test
    fun addAccountMade() = newAccount(
        "add-account-made", controller = true,
        made = io.github.derlocke_ng.kiwi.core.AccountMade("The account carla was created. A device called carlas-phone exists already.", "carla", "https://id.net.home/ui/reset?token=made-up"),
    )

    @Test
    fun addGivenAccount() = picture("add-given-account", dark = true) {
        Given(
            io.github.derlocke_ng.kiwi.core.Added(
                "https://control.net.home/#join=made-up&as=carlas-phone", 1795000900L, "", "", "", false, person = "carla", resetLink = "https://id.net.home/ui/reset?token=made-up",
            ),
            {},
        )
    }

    private val machineForm = AddMachineForm(
        listOf(
            AddMachineKind("home", "At home", "A PC, a mini PC or a server.", listOf(AddWay("media", "Install media made here", "A USB stick; it installs itself.", emptyList(), "media"), AddWay("debian", "It runs Debian already", "", emptyList(), "debian"))),
            AddMachineKind("rented", "A rented server", "The master, at netcup or elsewhere.", listOf(AddWay("netcup", "A server at netcup", "", emptyList(), "master"))),
            AddMachineKind("board", "A board", "Raspberry Pi, Orange Pi… with Armbian.", emptyList()),
            AddMachineKind("router", "A router", "OpenWrt.", emptyList()),
        ),
        listOf(Hoster("netcup", "netcup", false)),
    )

    @Test
    fun addMachine() = picture("add-machine") {
        AddMachineScreen(Shown(value = machineForm), null, false, emptyMap(), null, null, {}, { _, _, _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {})
    }

    /** Use empty disk, on for a new machine (kiwi-server 2.459.0): its words stand behind the ⓘ, as on the page. */
    @Test
    @Config(qualifiers = "w411dp-h1400dp-420dpi")
    fun addMachineDisk() = screen("add-machine-disk", first = { it.onNodeWithText("At home").performClick() }) {
        val disk = io.github.derlocke_ng.kiwi.core.FormField(
            "auto_data_disk", "Use empty disk", "check", "", false, "true", emptyList(), "", emptyList(), false,
            info = "Kiwi puts the apps' folders on the largest empty internal disk. What an app keeps in container volumes stays on the system disk.",
        )
        val name = io.github.derlocke_ng.kiwi.core.FormField("name", "Name", "text", "Empty: named after a fruit.", false, "", emptyList(), "", emptyList(), false)
        val home = AddMachineKind("home", "At home", "A PC, a mini PC or a server.", listOf(AddWay("media", "Install media made here", "A USB stick; it installs itself.", listOf(name, disk), "media")))
        AddMachineScreen(Shown(value = AddMachineForm(listOf(home), emptyList())), null, false, emptyMap(), null, null, {}, { _, _, _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {})
    }

    // a running Debian machine taken over with its password: its SSH host key is compared first, as on the page
    private val limeKeys = listOf("SHA256:5p1vTn7cJ0eW3uQkZ8mR2xYbL9dHsA4fGtKwNqE6oUi (ED25519)", "SHA256:Qe7LwX2mVb5tRk9YzN4cHs8JdU1fPa6GoT3iEr0KqZs (ECDSA)", "SHA256:h3Tz8NcW5qLx1VbK7mRy4PdGs9JfUe2AoCi6DtXwQkE (RSA)")

    @Composable
    private fun AdoptingLime(why: String, keys: List<String>) {
        fun field(name: String, label: String, type: String, value: String) = io.github.derlocke_ng.kiwi.core.FormField(name, label, type, "", true, value, emptyList(), "", emptyList(), false)
        val debian = AddWay("debian", "It runs Debian already", "Kiwi logs in once with its password.", listOf(field("address", "IP address", "text", "192.168.1.34"), field("login", "User name", "text", "root"), field("password", "Password", "password", "secret"), field("name", "Name", "text", "lime")), "debian")
        AddMachineScreen(Shown(value = AddMachineForm(listOf(AddMachineKind("home", "At home", "", listOf(debian))), emptyList())), null, false, emptyMap(), null, null, {}, { _, _, _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {}, startKind = "home")
        if (keys.isNotEmpty()) AdoptKeyDialog(io.github.derlocke_ng.kiwi.core.AdoptKey(why, keys), {}, {})
    }

    @Test
    fun adoptFailed() = picture("adopt-failed") {
        AddMachineScreen(
            Shown(), io.github.derlocke_ng.kiwi.core.AddedMachine("machine", "lime", "20270101-180000-ab12", null, ""), false, emptyMap(), null, null, {}, { _, _, _, _, _ -> }, { _, _ -> }, { _, _ -> }, {}, {},
            failed = "lime: 192.168.1.34 does not let root in with this password. Is it the right one, and does its SSH server take passwords for root?" to "20270101-180000-ab12",
        )
    }

    @Test
    fun adoptKey() = screen("adopt-key") { AdoptingLime("", limeKeys) }

    @Test
    fun adoptKeyOther() = screen("adopt-key-other", first = { it.onNodeWithText("Other key types").performClick() }) { AdoptingLime("Kiwi knew another key at this address.", limeKeys) }

    @Test
    @Config(qualifiers = "w411dp-h2600dp-420dpi")
    fun machineMedia() = picture("machine-media") {
        MachineScreen(
            seen, "papaya", null, {}, {}, onRun = {}, onService = { _, _ -> },
            media = MediaInfo("ready", 1_073_741_824, "iso", "papaya.iso", "ab"),
            fetch = MediaFetch("papaya", "papaya.iso", 412_000_000, 1_073_741_824, "running"),
            onMedia = {}, onFetch = {},
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h2000dp-420dpi")
    fun desktop() = picture("desktop") {
        DesktopScreen(
            "annas-laptop",
            Shown(value = DesktopInstall("fedora", "de", "Europe/Berlin", "de_DE.UTF-8", "all", true, "", "", "", "home", true, "", "network", listOf(Choice("fedora", "Fedora Workstation"), Choice("kinoite", "Fedora Kinoite")))),
            emptyMap(), MediaInfo("none", null, "", "", ""), null, false, {}, { _, _, _, _, _, _ -> }, {}, {}, {},
            computer = Computer("annas-laptop", "on", 1795000000L, "Fedora 43", "0.9", true, ""),
            onOrder = {}, onRemove = {}, firstTab = 1,
        )
    }

    @Test
    fun desktopOverview() = picture("desktop-overview") {
        DesktopScreen(
            "annas-laptop", null, emptyMap(), MediaInfo("ready", 2_400_000_000, "iso", "annas-laptop.iso", "ab"), null, false, {}, { _, _, _, _, _, _ -> }, {}, {}, {},
            computer = Computer("annas-laptop", "on", 1795000000L, "Fedora 43", "0.9", true, ""),
            onOrder = {}, onRemove = {},
        )
    }

    @Test
    fun rekey() = picture("rekey") {
        RekeyScreen(io.github.derlocke_ng.kiwi.RekeyShown(), listOf("laptop"), null, {}, { _, _, _ -> }, {}, {})
    }

    @Test
    fun rekeyKey() = picture("rekey-key") {
        RekeyScreen(
            io.github.derlocke_ng.kiwi.RekeyShown(step = "key", recovery = "AGE-SECRET-KEY-PQ-1QQQSYQCYQ5RQWZQFPG9SCRGWPUGPZYSN7ZUY2YQSZZQQQSYQCYQ5RQWZQ"),
            listOf("laptop"), null, {}, { _, _, _ -> }, {}, {}, needsKiwiPassword = true,
        )
    }

    @Test
    fun rekeyDone() = picture("rekey-done") {
        RekeyScreen(io.github.derlocke_ng.kiwi.RekeyShown(step = "done", dropped = listOf("laptop")), null, null, {}, { _, _, _ -> }, {}, {})
    }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-420dpi")
    fun linkNetwork() = picture("link-network") {
        LinkNetworkScreen(false, Linked("kiwi2", "internal", listOf("kiwi2 is linked: apply both masters."), false), null, null, onShare = {}, onTake = { _, _ -> })
    }

    @Test
    @Config(qualifiers = "w411dp-h1600dp-420dpi")
    fun controllers() = picture("controllers") {
        ControllersScreen(
            Shown(value = controllersView),
            "old-laptop", false, {}, {},
            invites = listOf(InviteOut("a1", "annas-phone", "pixel", 1795000000L, 1795000900L, true)),
            store = Shown(value = StoreKeys(combined = false, old = listOf("fleet.sops.yaml.classic"))),
        )
    }

    // a controller's ⋮: Lost or stolen… and Remove…
    @Test
    fun controllerMenu() = screen("controller-menu", first = {
        it.onAllNodesWithContentDescription("More")[1].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    }) {
        ControllersScreen(Shown(value = controllersView), null, false, {}, {})
    }

    // Rotate keys (a lost or stolen controller): the page's /controllers/lost
    @Test
    @Config(qualifiers = "w411dp-h2000dp-420dpi")
    fun rotateKeys() = picture("rotate-keys") {
        RotateKeysScreen(Shown(value = controllersView), false, {}, onRun = { _, _, _ -> })
    }

    // Rotate keys with the CA under way and the masters' WireGuard keys at each step
    @Test
    @Config(qualifiers = "w411dp-h2600dp-420dpi")
    fun rotateKeysCaVpn() = picture("rotate-keys-ca-vpn", dark = true) {
        val rot = controllersView.rotation!!.copy(
            ca = io.github.derlocke_ng.kiwi.core.CaRotation("rsa4096", null, true, "2026-12-09T10:00:00",
                listOf(io.github.derlocke_ng.kiwi.core.Waiting("deb2", "has not reported the new CA")), ""),
            wireguard = listOf(
                io.github.derlocke_ng.kiwi.core.WireRotation("gate", null, "2026-12-09T10:00:00", null, emptyList(), "Sundays 03:00", "Sunday at 03:00", emptyList(), "", listOf("annas-phone")),
                io.github.derlocke_ng.kiwi.core.WireRotation("lime", null, "2026-12-01T10:00:00", "2026-12-06T03:00:00", emptyList(), "", "", emptyList(), "Thursday at 03:00", emptyList()),
                io.github.derlocke_ng.kiwi.core.WireRotation("quince", "2026-11-01T08:00:00", null, null, emptyList(), "", "", emptyList(), "", emptyList()),
            ),
        )
        RotateKeysScreen(Shown(value = controllersView.copy(rotation = rot)), false, {}, onRun = { _, _, _ -> })
    }

    @Test
    fun rotateKeysCaIdle() = picture("rotate-keys-ca") {
        val rot = io.github.derlocke_ng.kiwi.core.Rotation(emptyList(), null, emptyList(), null, emptyList(),
            ca = io.github.derlocke_ng.kiwi.core.CaRotation("rsa4096", "2026-06-01T10:00:00", false, null, emptyList(), ""))
        RotateKeysScreen(Shown(value = controllersView.copy(rotation = rot)), false, {}, onRun = { _, _, _ -> })
    }

    @Test
    fun controllersOwn() = picture("controllers-own", dark = true) {
        ControllersScreen(
            Shown(value = ControllersView(listOf(ControllerRow("pixel-10", "Phone", true, false), ControllerRow("laptop", "Kiwi Server", false, true)), null, own = true)),
            "pixel-9", false, {}, {}, warning = "Its key is still in node1's boot system.",
        )
    }

    /** What a removed one left behind, for as long as the control node says so (kiwi-server 2.453). */
    @Test
    fun controllersKeyLeft() = picture("controllers-key-left", dark = true) {
        ControllersScreen(
            Shown(value = ControllersView(listOf(ControllerRow("pixel-10", "Phone", true, false), ControllerRow("laptop", "Kiwi Server", false, true)), null,
                left = listOf(io.github.derlocke_ng.kiwi.core.KeyLeft("pixel-9", listOf("node1", "node2"))))), null, false, {}, {},
        )
    }

    private val controllersView = ControllersView(
                listOf(
                    ControllerRow("control", "this machine (your password)", false, false),
                    ControllerRow("recovery", "your recovery key, on paper", false, false),
                    ControllerRow("desktop", "the computer the network was set up with", false, true),
                    ControllerRow("pixel", "", true, false),
                    ControllerRow("old-laptop", "", false, true),
                ),
                Rotation(
                    listOf("sorbet"), null, emptyList(), "2026-12-01T10:00:00",
                    listOf(RingRotation("house", listOf("papaya"), true, null), RingRotation("attic", emptyList(), false, "2026-11-20T08:00:00")),
                ),
            )

    @Test
    @Config(qualifiers = "w411dp-h2400dp-420dpi")
    fun controllersSshCa() = picture("controllers-sshca") {
        ControllersScreen(
            Shown(value = ControllersView(listOf(ControllerRow("pixel", "", true, false)), Rotation(emptyList(), null, emptyList(), null, emptyList()))),
            null, false, {}, {},
            keys = io.github.derlocke_ng.kiwi.KeysShown(
                sshCa = io.github.derlocke_ng.kiwi.core.SshCa(true, "SHA256:Xq3vT0e9kQ2m"),
                certificate = io.github.derlocke_ng.kiwi.core.SshCertificate("ssh-ed25519-cert-v01@openssh.com AAAAIHNzaC1lZDI1NTE5LWNlcnQtdjAxQG9wZW5zc2guY29t admin", 30),
            ),
        )
    }

    @Test
    fun machineDown() = picture("machine-down", dark = true) { MachineScreen(seen, "sorbet", null, {}, {}, onRun = {}, onService = { _, _ -> }, onDisks = {}) }

    @Test
    fun snapshots() = picture("snapshots") {
        SnapshotsScreen(
            "papaya",
            Shown(
                value = Snapshots(
                    "papaya",
                    mapOf(
                        "cloud" to listOf(Snapshot("2026-12-08T02:00:05+01:00", listOf("gate", "sorbet")), Snapshot("2026-12-07T02:00:04+01:00", listOf("gate"))),
                        "paperless" to listOf(Snapshot("2026-12-08T03:00:11+01:00", listOf("gate"))),
                    ),
                    emptyList(),
                ),
            ),
            false, {}, onRestoreAll = {}, onRestore = { _, _ -> },
        )
    }

    @Test
    fun jobWaits() = picture("job-waits", dark = true) {
        JobScreen(
            Followed(
                id = "20261208-090012-a1b2c3",
                job = Job("20261208-090012-a1b2c3", "apply", listOf("papaya"), "pixel", "waiting", waits = "2 jobs before it"),
                state = "waiting", waits = "2 jobs before it",
            ),
            "20261208-090012-a1b2c3", {}, {}, onStop = {},
        )
    }

    @Test
    fun job() = picture("job", dark = true) {
        JobScreen(
            Followed(
                id = "20261208-090012-a1b2c3",
                job = Job("20261208-090012-a1b2c3", "apply", listOf("papaya"), "pixel", "running"),
                text = "papaya: rendering\npapaya: 3 files changed\npapaya: nextcloud restarted\npapaya: checking the sites\n",
                state = "running",
            ),
            "20261208-090012-a1b2c3", {}, {},
        )
    }

    // done, but a master was not told of the new machine (kiwi-server 2.444): the control node's sentence as a warning
    @Test
    fun jobSaid() = picture("job-said", dark = true) {
        JobScreen(
            Followed(
                id = "20261227-101500-c4d5e6",
                job = Job(
                    "20261227-101500-c4d5e6", "setup", listOf("quince"), "pixel", "ok",
                    said = "quince was added to the VPN. crumble was not told: it gets it with its next update.",
                ),
                text = "quince: enrolled\n", state = "ok",
            ),
            "20261227-101500-c4d5e6", {}, {},
        )
    }

    @Test
    fun machineLogins() = picture("machine-logins", dark = true) { MachineScreen(seen, "papaya", Shown(value = logins), {}, {}, onRun = {}, onService = { _, _ -> }, firstTab = 1) }

    // a new phone that waits for a yes from a device that is in (kiwi-server 953), and one that was refused
    @Test
    fun joinWaits() = picture("join-waits") {
        JoinScreen(Session.Out(busy = true, step = JoinStep.Waits, fingerprint = "Z57F-NARR-GFIG-QW7R"), "Pixel 9") { _, _, _ -> }
    }

    // joining by the person's login (kiwi-server 665): the frame only, its page is the network's own
    private val loginJoin = LoginJoinState("papaya.home", "Z57F-NARR-GFIG-QW7R", listOf("pixel-8", "thinkpad"), admin = true, recovery = true)

    @Test
    fun loginStart() = picture("login-1-start") { LoginJoinStart(loginJoin, "Pixel 9", true, {}, {}) { _, _ -> } }

    @Test
    fun loginPage() = picture("login-2-page") { LoginPageFrame("id.papaya.home", {}, {}) {} }

    @Test
    fun loginPasskey() = picture("login-2-passkey") { LoginPageFrame("id.papaya.home", {}, {}, noPasskey = true) {} }

    @Test
    fun loginAdd() = picture("login-3-add") { LoginPageFrame("control.papaya.home", {}, null) {} }

    @Test
    fun loginWaits() = picture("login-4-waits") { LoginWaitsScreen(loginJoin, {}, {}) }

    @Test
    fun loginWaitsFactor() = picture("login-4-waits-factor", dark = true) { LoginWaitsScreen(loginJoin.copy(newFactor = true), {}, {}) }

    @Test
    fun loginWaitsDark() = picture("login-4-waits-dark", dark = true) { LoginWaitsScreen(loginJoin, {}, {}) }

    @Test
    fun loginElsewhere() = picture("login-5-elsewhere") { LoginElsewhereScreen(loginJoin.copy(recovery = false), {}, {}) }

    @Test
    fun loginClosed() = picture("login-6-closed") { LoginStoreClosedScreen(loginJoin, {}, {}) }

    @Test
    fun loginRecovery() = picture("login-7-recovery") { LoginRecoveryScreen(loginJoin, {}, {}) }

    @Test
    fun loginOldPhone() = screen("login-9-old-phone") { OldPhoneDialog(io.github.derlocke_ng.kiwi.core.LoginJoin.Yours("pixel-9", System.currentTimeMillis() / 1000 - 21 * 86_400)) {} }

    @Test
    fun loginOldPhoneLeft() = screen("login-10-old-phone-left") { OldPhoneLeftDialog("pixel-9", "Its key is still in node1's boot system.") {} }

    @Test
    fun loginRefused() = picture("login-8-refused") { LoginRefusedScreen(LoginRefused.Blocked, {}, {}) }

    @Test
    fun joinRefused() = picture("join-refused") {
        JoinScreen(Session.Out(problem = io.github.derlocke_ng.kiwi.core.Problem.JoinRefused, fingerprint = "Z57F-NARR-GFIG-QW7R"), "Pixel 9") { _, _, _ -> }
    }

    // + → App: what a machine can run, an Add beside each
    @Test
    fun addApp() = picture("add-app") {
        val apps = io.github.derlocke_ng.kiwi.core.AppCatalogue(
            listOf(
                io.github.derlocke_ng.kiwi.core.AppGroup("Files and photos", listOf(io.github.derlocke_ng.kiwi.core.Choice("cloud", "Nextcloud", "Files, calendar and contacts"), io.github.derlocke_ng.kiwi.core.Choice("photos", "Immich", "Photos and videos from your phones"))),
                io.github.derlocke_ng.kiwi.core.AppGroup("Home", listOf(io.github.derlocke_ng.kiwi.core.Choice("home-assistant", "Home Assistant", "Lights, heating and sensors"))),
            ),
        )
        val runs = Field("node.modules", "modules", "Apps", "", "", emptyList(), null, null, false, true, false, listOf("cloud"), null)
        AddAppScreen("papaya", Shown(value = SettingsForm("papaya", listOf(Group("role", "Machine", "", false, listOf(runs))))), apps, false, null, {}, {}, {})
    }

    // joined, and no admin has said yet whose phone it is (roles)
    @Test
    fun noPerson() = picture("no-person") { NoPersonScreen("pixel-b") {} }

    @Test
    fun noPersonAccounts() = picture("no-person-accounts") { NoPersonScreen("pixel-b", byAccount = true) {} }

    @Test
    fun noPersonRole() = picture("no-person-role") { NoPersonScreen("pixel-b", person = "mira", byAccount = true) {} }

    @Test
    fun noPersonWaits() = picture("no-person-waits") { NoPersonScreen("pixel-b", person = "mira", byAccount = true, waits = "accounts") {} }

    @Test
    fun noPersonStore() = picture("no-person-store") { NoPersonScreen("pixel-b", person = "mira", byAccount = true, waits = "store") {} }

    // updated to roles with its store closed: the network password first
    @Test
    fun noRoleYet() = picture("no-role-store-closed") { NoPersonScreen("pixel-b", {}) {} }

    // the ways that ended nowhere: a machine removed, a forgotten network password, a new recovery key
    @Test
    fun switchWaits() = picture("switch-waits") { SwitchWaitsDialog(listOf("pixel", "anna-phone"), {}, {}) }

    @Test
    fun removeMachine() = picture("remove-machine") { RemoveMachineDialog("papaya", {}, {}) }

    @Test
    fun forgotPassword() = picture("forgot-password") {
        androidx.compose.foundation.layout.Column(Modifier.padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            ForgottenPasswordForm(io.github.derlocke_ng.kiwi.RekeyShown(step = "ask", problem = Problem.WrongRecoveryKey), "AGE-SECRET-KEY-1QQQQQQQQ", {}, "a new password", {}, "a new password") {}
        }
    }

    @Test
    fun recoveryNew() = picture("recovery-new") {
        NewRecoveryScreen(io.github.derlocke_ng.kiwi.RekeyShown(), Shown(value = io.github.derlocke_ng.kiwi.core.StoreKeys(true, emptyList())), {}, { _, _ -> }, {})
    }

    @Test
    fun recoveryNewKey() = picture("recovery-new-key") {
        NewRecoveryScreen(
            io.github.derlocke_ng.kiwi.RekeyShown(step = "key", recovery = "AGE-SECRET-KEY-PQ-1QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ8XNZWT"),
            Shown(value = io.github.derlocke_ng.kiwi.core.StoreKeys(true, emptyList())), {}, { _, _ -> }, {},
        )
    }

    @Test
    fun recoveryNewBoth() = picture("recovery-new-both") {
        NewRecoveryScreen(io.github.derlocke_ng.kiwi.RekeyShown(step = "both", said = "The next change of a setting encrypts the network's settings for it."), Shown(), {}, { _, _ -> }, {})
    }

    // the menu: every area in sight, two beside each other
    @Test
    fun menuPanel() = picture("menu") { MenuPanel(null, "/backups", {}) {} }

    // an invite read by scanning or by its link: the network it is for, not the link
    @Test
    fun joinInvite() = picture("join-invite") {
        JoinScreen(Session.Out(), "Pixel 9", offered = "https://control.papaya.home/#join=w4g3zvdmeeu35c2fjya7.4029c9df3467d46d43962419a407be6f") { _, _, _ -> }
    }

    // a controller invite: its QR code and a short line, the link only behind Copy link
    @Test
    fun inviteCode() = screen("invite-code") {
        ShownOnceDialog(
            io.github.derlocke_ng.kiwi.core.ShownOnce(
                androidx.compose.ui.res.stringResource(io.github.derlocke_ng.kiwi.R.string.invite_controller),
                "https://control.papaya.home/#join=w4g3zvdmeeu35c2fjya7.4029c9df3467d46d43962419a407be6f",
                androidx.compose.ui.res.stringResource(io.github.derlocke_ng.kiwi.R.string.invite_controller_text), androidx.compose.ui.res.stringResource(io.github.derlocke_ng.kiwi.R.string.invite_controller_note),
            ),
            onClose = {}, asCode = true,
        )
    }

    // the device that is in: the question over the screen, its line at the top; this code was tried twice
    @Test
    fun joinAsk() = screen("join-ask") {
        Column {
            NowBar(joining = listOf("pixel-b"))
            JoinAskDialog(
                io.github.derlocke_ng.kiwi.core.JoinWait("pixel-b", "Z57F-NARR-GFIG-QW7R", "inv1", 1766400000L, "10.10.0.9", again = true),
                busy = false, problem = null, onAllow = {}, onRefuse = {}, onLater = {},
            )
        }
    }

    // joining with a phone's one code: its own place on the VPN being made
    @Test
    fun joinOneCode() = picture("join-one-code") {
        JoinScreen(Session.Out(busy = true, step = JoinStep.OwnPlace), "Pixel 9") { _, _, _ -> }
    }

    @Test
    @Config(qualifiers = "w411dp-h2400dp-420dpi")
    fun homeSteps() = picture("home-steps", dark = true) {
        HomeScreen(
            seen, "control.gate.home", {}, {}, {},
            steps = listOf(
                SetupCard(
                    "crumble", "master", "build", "It is a rented server at netcup: Kiwi Server makes its install media and installs it there by itself.",
                    listOf("Everything on that server is erased."), false,
                    listOf(StepAction("Install it at netcup", "setup", listOf("crumble"), false, "Install crumble at netcup now?", null, "", "")), null, false,
                ),
                SetupCard(
                    "papaya", "node", "enroll", "Its turn comes when the master is set up.", emptyList(), true, emptyList(), "https://control.papaya.home", false,
                ),
                SetupCard(
                    "lychee", "node", "media", "Its install media are ready.",
                    listOf("Start the machine from the USB stick. It erases its disk, installs itself and reboots."), false, emptyList(), null, false,
                    links = listOf("reboots" to "/hosts/lychee?tab=settings&section=base:Machine"),
                ),
                SetupCard(
                    "kumquat", "", "bare", "No role yet.", listOf("Set it in its settings, under Role."), false, emptyList(), null, false,
                    links = listOf("Role" to "/hosts/kumquat?tab=settings&section=role"),
                ),
            ),
        )
    }

    @Test
    fun homePhoneVpn() = picture("home-phone-vpn") {
        androidx.compose.foundation.layout.Column {
            KiwiOwnTop(
                seen.copy(look = null), null, null, false, {},
                listOf(
                    SetupCard(
                        "papaya", "node", "install", "It is the machine this page runs on: nothing is installed again.",
                        listOf("Setting it up takes a few minutes; it downloads what it runs."), true,
                        listOf(StepAction("Set it up", "setup", listOf("papaya"), true, "Set up papaya now?", null, "", ""), StepAction("Devices", "", emptyList(), false, "", null, "", "/devices")),
                        "https://control.papaya.home", false,
                    ),
                ),
                { _, _ -> }, {}, phoneVpn = PhoneVpn.None,
            )
        }
    }

    private fun firstRun(state: io.github.derlocke_ng.kiwi.FirstRunState, noLock: Boolean = false): @Composable () -> Unit = {
        FirstRunScreen(state, "Pixel 9", {}, {}, { _, _, _, _, _ -> }, { _, _, _ -> }, {}, {}, noLock = noLock)
    }

    @Test
    fun firstRunNoLock() = picture("first-run-no-lock", content = firstRun(io.github.derlocke_ng.kiwi.FirstRunState(), noLock = true))

    @Test
    fun firstRunCode() = picture(
        "first-run-code",
        content = firstRun(
            io.github.derlocke_ng.kiwi.FirstRunState(
                starter = io.github.derlocke_ng.kiwi.core.Starter("https://192.168.1.30", ByteArray(32)),
                form = io.github.derlocke_ng.kiwi.core.SetupForm(
                    listOf(io.github.derlocke_ng.kiwi.core.SetupStep("start", "Requirements", "You need three things.", listOf("A master.", "A node.", "A USB stick."), emptyList())),
                    null, true, "papaya · 192.168.1.30", fromPhone = listOf("Europe/Berlin", "de", "de_DE.UTF-8"),
                ),
                wrong = mapOf("code" to "That is not the setup code. After five wrong tries, wait ten minutes."),
            ),
        ),
    )

    private fun fetching(way: RestoreWay, page: Int = 0, change: (io.github.derlocke_ng.kiwi.FirstRunState) -> io.github.derlocke_ng.kiwi.FirstRunState = { it }): @Composable () -> Unit = {
        RestoreNetwork(
            change(io.github.derlocke_ng.kiwi.FirstRunState(starter = io.github.derlocke_ng.kiwi.core.Starter("https://192.168.1.30", ByteArray(32)))),
            "Pixel 9", {}, { _, _ -> }, { _, _, _, _, _ -> }, {}, {}, {}, startWay = way, startAt = page,
        )
    }

    @Test
    fun restoreWhere() = picture("restore-1-where", content = fetching(RestoreWay.Where))

    @Test
    fun restoreMachine() = picture("restore-2-machine", content = fetching(RestoreWay.Machine) { it.copy(wrong = mapOf("copy-unreachable" to "203.0.113.40 does not answer on port 22.")) })

    @Test
    fun restoreMachinePhone() = picture("restore-3-machine-phone", content = fetching(RestoreWay.Machine, 1) { it.copy(busy = true) })

    @Test
    fun restoreOffsite() = picture("restore-4-offsite", content = fetching(RestoreWay.Offsite))

    @Test
    fun restoreSameServer() = picture(
        "restore-5-same-server",
        content = fetching(RestoreWay.Offsite) { it.copy(hostKeys = listOf("SHA256:q3Zb9mXeT1vL0aRkYc7NuW5dHs2Pf8GjK4tQ6yEoB1c (ED25519)", "SHA256:Lw7Hn2VxR9pTz5KmD0sJf3YbUc8GeA6iXo1NqP4rWtE (RSA)")) },
    )

    @Test
    fun restoreOffsitePhone() = picture("restore-6-offsite-phone", content = fetching(RestoreWay.Offsite, 1))

    @Test
    fun restoreUnsigned() = picture("restore-7-unsigned", content = fetching(RestoreWay.Offsite) { it.copy(wrong = mapOf("unsigned-copy" to "x")) })

    @Test
    fun restoreAsking() = picture("restore-8-asking", content = fetching(RestoreWay.Machine, 1) { it.copy(busy = true, asking = true) })

    /** The paper a recovery key is printed on: a sheet of A4 at two pixels a point. */
    @Test
    fun recoveryPaper() = picture("recovery-paper") {
        val sheet = androidx.compose.runtime.remember {
            androidx.core.graphics.createBitmap(1190, 1684).also { b ->
                val canvas = android.graphics.Canvas(b).apply { scale(2f, 2f) }
                drawRecoveryPaper(
                    canvas, 595f, 842f, "AGE-SECRET-KEY-PQ-1QQQSYQCYQ5RQWZQFPG9SCRGWPUGPZYSN7ZUY2YQSZZQQQSYQCYQ5RQWZQ",
                    PaperWords("Kiwi recovery key", "It opens this network's backups and its secret store.", "Keep it like a passport, apart from the phone.", "Whoever has this code or paper can open your network's secrets.", "Printed on 29 December 2026", "Network:", "An older recovery key opens only older network backups."),
                )
            }.asImageBitmap()
        }
        androidx.compose.foundation.Image(sheet, null, Modifier.fillMaxWidth(), contentScale = androidx.compose.ui.layout.ContentScale.FillWidth)
    }

    private fun restoring(page: Int, change: (io.github.derlocke_ng.kiwi.FirstRunState) -> io.github.derlocke_ng.kiwi.FirstRunState): @Composable () -> Unit = {
        RestoreNetwork(
            change(io.github.derlocke_ng.kiwi.FirstRunState(starter = io.github.derlocke_ng.kiwi.core.Starter("https://192.168.1.30", ByteArray(32)))),
            "Pixel 9", {}, { _, _ -> }, { _, _, _, _, _ -> }, {}, {}, {}, startWay = RestoreWay.File, startAt = page,
        )
    }

    private val chosen = io.github.derlocke_ng.kiwi.core.NetworkBackup("fleet-20261221-0300.tar", ByteArray(9))

    @Test
    fun restoreNetwork() = picture("restore-network", content = restoring(0) { it })

    @Test
    fun restoreNetworkWrongKey() = picture(
        "restore-network-wrong-key",
        content = restoring(0) { it.copy(backup = chosen, wrong = mapOf("copy-key-wrong" to "That recovery key does not open this network backup.")) },
    )

    @Test
    fun restoreNetworkOlder() = picture(
        "restore-network-older",
        content = restoring(0) { it.copy(backup = io.github.derlocke_ng.kiwi.core.NetworkBackup("fleet-old.tar.enc", "Salted__12345678".toByteArray())) },
    )

    @Test
    fun restoreNetworkPhone() = picture(
        "restore-network-phone",
        content = restoring(1) { it.copy(backup = chosen, wrong = mapOf("controller-name" to "The network has a controller named pixel-9 already: take another name.")) },
    )

    @Test
    fun restoreNetworkNoAnswer() = picture("restore-network-no-answer", content = restoring(1) { it.copy(backup = chosen, problem = Problem.NoAnswer) })

    @Test
    fun firstRunRecoveryKey() = picture(
        "first-run-recovery-key",
        content = firstRun(
            io.github.derlocke_ng.kiwi.FirstRunState(made = io.github.derlocke_ng.kiwi.core.Made("AGE-SECRET-KEY-1QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ8XNZWT", "t", "home", null, null, "", restored = true)),
        ),
    )

    /** One step of kiwi-server 2.364's first run, as its /api/setup gives it (test/resources/setup). */
    private fun setupStep(id: String): io.github.derlocke_ng.kiwi.FirstRunState {
        val json = kotlinx.serialization.json.Json.parseToJsonElement(javaClass.getResource("/setup/steps.json")!!.readText()) as kotlinx.serialization.json.JsonObject
        val form = io.github.derlocke_ng.kiwi.core.FirstRun.formOf(json)
        return io.github.derlocke_ng.kiwi.FirstRunState(
            starter = io.github.derlocke_ng.kiwi.core.Starter("https://192.168.1.30", ByteArray(32)),
            form = form.copy(steps = form.steps.filter { it.id == id }, thisMachine = "papaya · 192.168.1.30"),
        )
    }

    /** The app picker with a category open, Files ticked by the preset and Photos by the owner. */
    @Test
    @Config(qualifiers = "w411dp-h1800dp-420dpi")
    fun appPicker() = picture("app-picker") {
        val apps = setupStep("home").form!!.apps
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier) {
            AppPicker("Apps", "The preset ticks the usual ones.", null, apps, apps.ticked(null, "cloud") + "immich", startOpen = "Productivity") {}
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h1400dp-420dpi")
    fun firstRunAtHome() = picture("first-run-at-home", content = firstRun(setupStep("home")))

    @Test
    @Config(qualifiers = "w411dp-h1200dp-420dpi")
    fun firstRunBackups() = picture("first-run-backups", content = firstRun(setupStep("backups")))

    @Test
    fun homeAway() = picture("home-away") {
        HomeScreen(Seen(problem = io.github.derlocke_ng.kiwi.core.Problem.NoAnswer), "control.gate.home", {}, {}, {}, onVpn = {})
    }

    @Test
    fun homeLoading() = picture("home-loading") { HomeScreen(Seen(loading = true), "control.gate.home", {}, {}, {}) }

    @Test
    fun searchRecent() = picture("search-recent") {
        SearchScreen(seen, listOf("papaya", "site:office", "vault"), {}, {}, {}, {}, {}, {})
    }

    @Test
    fun searchFound() = picture("search-found", dark = true) {
        SearchScreen(seen, emptyList(), {}, {}, {}, {}, {}, {}, startText = "pa")
    }

    /** With what the page's Find adds: actions, apps and settings (kiwi-server's shared index). */
    @Test
    @Config(qualifiers = "w411dp-h1600dp-420dpi")
    fun searchFoundOnPage() = picture("search-found-page", dark = true) {
        val found = io.github.derlocke_ng.kiwi.core.Find.of(
            kotlinx.serialization.json.Json.parseToJsonElement(javaClass.getResource("/find.json")!!.readText()) as kotlinx.serialization.json.JsonObject,
        )!!
        SearchScreen(seen, emptyList(), {}, {}, {}, {}, {}, {}, startText = "backup", pageFound = "backup" to found)
    }

    @Test
    fun services() = picture("services") { ServicesScreen(seen, {}) }

    // the same address served by two machines (two masters, a part kept ready): each once, and no crash
    private val kiwi2 = LinkedNetwork(
        "kiwi2", "internal", null,
        listOf(
            Offer("Pastebin", "", "https://paste.damson.internal/", false, null, "", checked = false),
            Offer("Nextcloud", "", "https://cloud.damson.internal/", false, null, "", checked = false),
        ),
    )

    @Test
    @Config(qualifiers = "w411dp-h1600dp-420dpi")
    fun servicesLinked() = picture("services-linked") { ServicesScreen(seen, {}, linked = listOf(kiwi2)) }

    @Test
    fun servicesTwice() = picture("services-twice") {
        val twice = network.copy(
            machines = network.machines + machine("gate-b", "master", "debian", listOf("vpn-server", "dns"), listOf("pihole", "vpn")).let { m ->
                m.copy(sites = m.sites + "cloud.papaya.home" + "cloud.papaya.home")
            },
        )
        ServicesScreen(Seen(network = twice, look = look), {})
    }

    @Test
    fun auditLog() = picture("audit-log") {
        val item = { what: String, state: String, badge: String, clock: String, who: String, hosts: List<String> ->
            io.github.derlocke_ng.kiwi.core.TimelineItem(what, "", if (badge.isEmpty()) "" else "j1", state, badge, clock, who, hosts)
        }
        TimelineScreen(
            Shown(
                value = io.github.derlocke_ng.kiwi.core.Timeline(
                    "all", listOf("all" to "All", "changes" to "Changes", "backups" to "Backups", "problems" to "Problems"),
                    listOf(
                        io.github.derlocke_ng.kiwi.core.TimelineDay(
                            "Today",
                            listOf(item("Apply", "failed", "failed", "10:02", "owner", listOf("papaya")), item("Settings saved", "", "", "09:58", "pixel", listOf("papaya"))),
                        ),
                        io.github.derlocke_ng.kiwi.core.TimelineDay("Yesterday", listOf(item("Update", "ok", "done", "22:15", "owner", listOf("gate", "sorbet")))),
                    ),
                ),
            ),
            null, {}, {},
        )
    }

    @Test
    fun backups() = picture("backups") { BackupsScreen(seen, false, {}, { _, _ -> }, {}) }

    @Test
    fun help() = picture("help") { HelpScreen {} }

    @Test
    fun activity() = picture("activity") { ActivityScreen(Shown(value = activity), {}) }

    @Test
    @Config(qualifiers = "w411dp-h2000dp-420dpi")
    fun more() = picture("more") {
        MoreScreen(
            Session.In(membership, ControlApi("https://control.gate.home", null), AgeKey.new(), setOf(Lock.Password, Lock.Biometric)), { true }, { _, _, _ -> }, {}, {},
        )
    }

    // the part for the people who use the network
    private val registry = Registry(
        "Kiwi", "home", 1795000000L,
        listOf(
            Offer("Jellyfin", "Films and series", "https://media.sorbet.home/", false, 91.3, ""),
            Offer("Nextcloud", "Files, calendar and contacts", "https://cloud.papaya.home/", true, 100.0, ""),
            Offer("Paperless", "", "https://paperless.papaya.home/", true, 99.2, ""),
            Offer("Vaultwarden", "Passwords", "https://vault.papaya.home/", true, null, ""),
        ),
        listOf(GameServer("survival", "Minecraft", "play.gate.home:25565", Running.Yes), GameServer("creative", "Minecraft", "play.gate.home:25566", Running.Asleep)),
        "https://join.gate.home/", "https://play.gate.home/", "https://status.gate.home/",
    )
    private val visit = Visit("https://status.gate.home", "made up")

    private val vpnOn = VpnSeen(
        has = true, name = "pixel", on = true, through = Through.Everything, addresses = listOf("10.8.0.5", "10.9.0.5"),
        masters = listOf(MasterSeen("gate.example.org:51820", System.currentTimeMillis() - 40_000, "gate"), MasterSeen("gate-b.example.org:51820", System.currentTimeMillis() - 30_000, "gate-b")), exit = 0,
        auto = true, where = Where.Mobile,
    )

    @Test
    fun vpn() = picture("vpn") { VpnScreen(vpnOn, Adding("pixel"), {}, {}, { _, _, _ -> }, {}, {}) }

    /** With this phone's clock [minutes] ahead of the network's time. */
    private fun clockAhead(minutes: Int, then: () -> Unit) {
        PhoneClock.network = { System.currentTimeMillis() - minutes * 60_000L - 5_000 }
        try {
            then()
        } finally {
            PhoneClock.network = { null }
        }
    }

    @Test
    fun clockVpn() = clockAhead(23) {
        picture("clock-vpn") { VpnScreen(vpnOn.copy(masters = vpnOn.masters.map { it.copy(heard = null) }), Adding("pixel"), {}, {}, { _, _, _ -> }, {}, {}) }
    }

    @Test
    fun clockHome() = clockAhead(180) {
        picture("clock-home") { HomeScreen(Seen(problem = Problem.NoAnswer), "control.gate.home", {}, {}, {}, onVpn = {}) }
    }

    // at home, where the control page opens on the VPN only: on while Kiwi is open
    @Test
    fun vpnHeld() = picture("vpn-held") { VpnScreen(vpnOn.copy(where = Where.Site, held = true), Adding("pixel"), {}, {}, { _, _, _ -> }, {}, {}, mayBeByItself = true) }

    // at home the site's gateway node carries the phone, the masters rest
    @Test
    fun vpnHome() = picture("vpn-home") {
        VpnScreen(vpnOn.copy(where = Where.Site, atHome = MasterSeen("192.168.1.2:51830", System.currentTimeMillis(), "mango"), hasHome = true), Adding("pixel"), {}, {}, { _, _, _ -> }, {}, {}, mayBeByItself = true)
    }

    // Kiwi closed while it showed a new network's recovery key: another one is made
    @Test
    fun homeRecoveryOpen() = picture("home-recovery-open") {
        WarnCard(io.github.derlocke_ng.kiwi.R.string.recovery_open, io.github.derlocke_ng.kiwi.R.string.recovery_open_what, io.github.derlocke_ng.kiwi.R.string.recovery_open_new) {}
    }

    // taken off the VPN on the control node: said, with the way back
    @Test
    fun vpnRemoved() = picture("vpn-removed") { VpnScreen(vpnOn.copy(quiet = true, removed = true), Adding("pixel"), {}, {}, { _, _, _ -> }, {}, {}, mayBeByItself = true) }

    // a phone that blocks everything without a VPN (GrapheneOS's default): said, with the way to the phone's settings
    @Test
    fun vpnBlocks() = picture("vpn-blocks") { VpnScreen(vpnOn.copy(blocks = true, auto = true), Adding("pixel"), {}, {}, { _, _, _ -> }, {}, {}, mayBeByItself = true) }

    @Test
    fun vpnBlocksSplit() = picture("vpn-blocks-split") { VpnScreen(vpnOn.copy(blocks = true, through = Through.Network), Adding("pixel"), {}, {}, { _, _, _ -> }, {}, {}, mayBeByItself = true) }

    @Test
    fun vpnNew() = picture("vpn-new", dark = true) {
        VpnScreen(VpnSeen(), Adding("pixel", emptyList(), listOf("devices", "family", "guests"), "family", closed = setOf("family", "guests")), {}, {}, { _, _, _ -> }, {}, {})
    }

    /** Settings with the made-up network's data (kiwi-server's): Kiwi's own layout before, the page's sections now. */
    private fun settingsOf(name: String, layout: Boolean): SettingsForm {
        fun json(n: String) = kotlinx.serialization.json.Json.parseToJsonElement(javaClass.getResource("/settings/$n.json")!!.readText()) as kotlinx.serialization.json.JsonObject
        val form = io.github.derlocke_ng.kiwi.core.Settings.of(json(name))
        return if (layout) form.copy(layout = io.github.derlocke_ng.kiwi.core.SettingsPages.of(json("$name-place")["place"] as kotlinx.serialization.json.JsonObject)) else form
    }

    @Composable
    private fun SettingsOf(host: String?, name: String, layout: Boolean, start: String? = null) =
        SettingsScreen(host, Shown(value = settingsOf(name, layout)), false, null, {}, { _, _ -> }, start = start)

    /** A field's own button (kiwi-server 1279): Data disks' "Disks it has…", under the field. Only its group, to see it. */
    @Test
    @Config(qualifiers = "w411dp-h1400dp-420dpi")
    fun settingsFieldButton() = picture("settings-field-button", dark = true) {
        val form = settingsOf("quince", false)
        val disks = io.github.derlocke_ng.kiwi.core.FieldButton("Disks it has…", "flat", io.github.derlocke_ng.kiwi.core.Act.Open("/hosts/quince/disks"))
        val group = form.groups.first { g -> g.fields.any { it.name == "mounts" } }
        val shown = form.copy(groups = listOf(group.copy(fields = group.fields.map { if (it.name == "mounts") it.copy(buttons = listOf(disks)) else it })))
        SettingsScreen("quince", Shown(value = shown), false, null, {}, { _, _ -> }, onOpen = {})
    }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-420dpi")
    fun settingsBefore() = picture("settings-before", dark = true) { SettingsOf("quince", "quince", false) }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-420dpi")
    fun settingsSections() = picture("settings-sections", dark = true) { SettingsOf("quince", "quince", true) }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-420dpi")
    fun settingsMachine() = picture("settings-machine", dark = true) { SettingsOf("quince", "quince", true, "base:Machine") }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-420dpi")
    fun settingsApp() = picture("settings-app", dark = true) { SettingsOf("quince", "quince", true, "mod:vault") }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-420dpi")
    fun networkSettingsBefore() = picture("network-settings-before", dark = true) { SettingsOf(null, "network", false) }

    @Test
    @Config(qualifiers = "w411dp-h1800dp-420dpi")
    fun networkSettingsSections() = picture("network-settings-sections", dark = true) { SettingsOf(null, "network", true) }

    @Test
    @Config(qualifiers = "w411dp-h1200dp-420dpi")
    fun networkSettingsDocuments() = picture("network-settings-documents", dark = true) {
        SettingsScreen(null, Shown(value = settingsOf("network", true)), false, null, {}, { _, _ -> }, start = "base:Documents", onDownload = {})
    }

    @Test
    @Config(qualifiers = "w411dp-h2000dp-420dpi")
    fun settings() = picture("settings") {
        SettingsScreen(
            "papaya",
            Shown(
                value = SettingsForm(
                    "papaya",
                    listOf(
                        Group(
                            "role", "What it does", "", false,
                            listOf(
                                Field(
                                    "node.modules", "modules", "Its parts", "What runs on it.", "",
                                    listOf(Choice("cloud", "Nextcloud"), Choice("vault", "Vaultwarden"), Choice("paperless", "Paperless"), Choice("media", "Jellyfin")),
                                    null, null, false, true, false, listOf("cloud", "vault", "paperless"), null,
                                ),
                            ),
                        ),
                        Group(
                            "base:Network", "Network", "", false,
                            listOf(
                                Field("network.address", "string", "Fixed address", "", "192.168.2.61/24", emptyList(), null, null, false, false, false),
                                Field("network.dns", "list", "Name servers", "", "", emptyList(), "1.1.1.1 8.8.8.8", null, false, true, false),
                                Field("updates.enabled", "bool", "Updates", "Its system updates itself.", "", emptyList(), null, "yes", false, false, false),
                                Field("updates.day", "enum", "Its day", "", "", listOf(Choice("Sun", "Sunday"), Choice("Sat", "Saturday")), null, "Sun", false, false, false),
                                Field("admin.password", "secret", "Admin password", "", "", emptyList(), null, null, true, true, false),
                                Field("network.mtu", "int", "MTU", "", "", emptyList(), null, "1420", false, false, true),
                                Field("network.vlans", "object", "Tagged VLANs", "Tagged VLANs (managed switch). No default route.", "", emptyList(), "- id: 20\n  address: 192.168.20.5/24\n  name: iot\n- id: 30\n  address: 192.168.30.5/24\n  name: guests", null, false, true, false, yaml = true),
                            ),
                        ),
                        Group(
                            "base:Backups", "Backups", "", true,
                            listOf(
                                Field("backup.when", "string", "When", "", "", emptyList(), "03:00", "02:00", false, true, false),
                                Field("backup.keep_daily", "int", "Days kept", "", "", emptyList(), null, "7", false, false, false),
                            ),
                        ),
                        Group(
                            "module:vault", "Vaultwarden", "", true,
                            listOf(Field("vault.signups", "bool", "Sign-ups", "", "", emptyList(), null, "no", false, false, false)),
                            module = "vault",
                        ),
                        // its part is not on: hidden, as on the page
                        Group(
                            "module:media", "Jellyfin", "", true,
                            listOf(Field("media.hw", "bool", "Hardware decoding", "", "", emptyList(), null, "no", false, false, false)),
                            module = "media", off = true,
                        ),
                        Group(
                            "base:Disk unlock", "Disk unlock", "", true,
                            listOf(Field("unlock.ssh", "bool", "Unlock over SSH", "", "", emptyList(), null, "yes", false, false, false)),
                        ),
                    ),
                ),
            ),
            false, Saved(2, null, null, emptyMap()), {}, { _, _ -> },
        )
    }

    private val accessView = AccessView(
        "gate",
        listOf(
            Who("group", "family", "10.8.5.0/24", listOf("apps", "papaya", "media.sorbet"), "every app, papaya, media.sorbet", listOf("annas-phone", "pixel"), true, true, false),
            Who("group", "guests", "10.8.9.0/24", listOf("cloud.papaya"), "cloud.papaya", emptyList(), false, false, false),
            Who("network", "friends", "10.20.0.0/16", listOf("media.sorbet"), "media.sorbet", emptyList(), false, false, false),
        ),
        listOf(Reachable("gate", emptyList(), true), Reachable("papaya", listOf("cloud", "vault", "paperless"), false), Reachable("sorbet", listOf("media", "downloads"), false)),
    )

    @Test
    fun access() = picture("access") { AccessScreen(Shown(value = accessView), false, {}, {}, { _, _ -> }) }

    @Test
    fun who() = picture("who", dark = true) { WhoScreen(Shown(value = accessView), "family", false) {} }

    @Test
    fun computers() = picture("computers") {
        ComputersScreen(
            Shown(value = listOf(Computer("annas-laptop", "on", 1795000000L, "Fedora Silverblue 43", "14", true, ""), Computer("ben-pc", "never", null, "", "", false, ""),
                Computer("carls-laptop", "away", 1795000000L, "Fedora 43", "21", true, "", clock = ClockOff.of(23 * 60 + 20)), Computer("dora-pc", "on", 1795000000L, "Debian 13", "21", false, "", unsynced = true))),
            false, null, {}, { _, _ -> }, {},
        )
    }

    @Test
    fun linked() = picture("linked") {
        LinkedScreen(
            Shown(value = listOf(Partner("friends", "friends", "10.20.0.0/16", listOf("media.sorbet"), emptyList(), true, listOf("family"), false, "ab12cd34", "it signs only its own names"))),
            false, {}, {}, {},
        )
    }

    @Test
    fun sources() = picture("sources") {
        SourcesScreen(
            Shown(
                value = SourcesView(
                    listOf(
                        ModuleSource("kiwi-modules", "https://github.com/example/kiwi-modules", "v0.150.0", "v0.150.0", "abc1234", listOf("cloud", "vault", "paperless", "media")),
                        ModuleSource("mine", "https://git.example.org/me/mods", "main", "", "def5678", listOf("blog")),
                    ),
                    mapOf("kiwi-modules" to News("v0.151.0", "fff", null), "mine" to News("", "def5678", null)),
                ),
            ),
            false, null, {}, {},
        )
    }

    @Test
    fun disks() = picture("disks") {
        UnlockScreen(
            Shown(
                value = listOf(
                    DiskOpens("gate", "not encrypted", "Not encrypted.", false, emptyList(), emptyList(), "", false, 5, false),
                    DiskOpens("papaya", "rings", "By itself when gate answers; after a power cut it waits for gate.", true, listOf("gate"), listOf("gate"), "papaya-own", true, 10, true),
                    DiskOpens("sorbet", "rings", "By itself from the LAN, or from gate.", false, emptyList(), listOf("gate"), "", false, 5, false),
                    DiskOpens("lychee", "password", "Its LUKS password at the console.", false, emptyList(), emptyList(), "", false, 5, false, "you"),
                    DiskOpens("crumble", "in RAM", "In memory.", false, emptyList(), emptyList(), "", false, 5, false, "empty", "damson"),
                ),
            ),
            false, {}, { _, _, _ -> },
        )
    }

    @Test
    fun accounts() = picture("accounts") {
        AccountsScreen(
            Shown(
                value = AccountsView(
                    true,
                    listOf(Person("anna", "Anna", true, false, true, false), Person("ben", "ben", false, true, false, true), Person("clara", "Clara", false, false, false, false)),
                    listOf(InviteCode("GH", "for Dora", 0, 1, 1796000000L, true)),
                    listOf(Request("r1", "dora", "Ben's sister", 1795000000L)),
                    null,
                    JabberView(listOf(Request("j1", "eve", "a friend", 1795000100L)), emptyList()),
                ),
            ),
            false, {}, {},
        )
    }

    @Test
    fun erase() = picture("erase", dark = true) {
        EraseScreen(
            "dora",
            Shown(
                value = ErasePlan(
                    "dora",
                    listOf(
                        EraseRow("papaya:cloud", "Nextcloud", "papaya", "cloud", "12 files, 2 calendars", true, false, "", true),
                        EraseRow("papaya:paperless", "Paperless", "papaya", "paperless", "3 documents", true, false, "retention", false),
                        EraseRow("papaya:vault", "Vaultwarden", "papaya", "vault", "", false, false, "", false),
                        EraseRow("gate:accounts", "Accounts", "gate", "accounts", "the account", true, false, "", true),
                    ),
                    "30 days", emptyList(), true, null, backupsAt = "lychee",
                ),
            ),
            false, {}, onErase = {},
        )
    }

    @Test
    fun devices() = picture("devices") {
        DevicesScreen(
            Shown(
                value = DeviceList(
                    listOf("annas-phone", "laptop", "pixel", "ben-phone"), listOf("family", "guests"), "family",
                    listOf(
                        DeviceRow("annas-phone", "10.8.5.2", "family", "gate", "home", true, emptyList(), true),
                        DeviceRow("pixel", "10.8.5.3", "family", "gate", "home", true, listOf("gate" to "10.8.5.3", "gate-b" to "10.9.5.3"), true),
                        DeviceRow("laptop", "10.8.9.2", "guests", "gate", "home", false, emptyList(), false),
                        DeviceRow("ben-phone", "10.20.5.2", "family", "cloud-gate", "office", true, emptyList(), false),
                    ),
                ),
            ),
            "pixel", false, {}, { _, _, _ -> }, {},
        )
    }

    @Test
    fun device() = picture("device", dark = true) {
        DeviceScreen(
            "annas-phone",
            Shown(value = DeviceInfo("annas-phone", "[Interface]\nPrivateKey = made-up\nAddress = 10.8.3.2/32\n\n[Peer]\nPublicKey = made-up\nAllowedIPs = 10.8.0.0/16\nEndpoint = gate.example.org:51820\n", true, "0123")),
            false, {}, {}, {},
        )
    }

    @Test
    fun start() = picture("start") { StartScreen({}, {}) }

    /** What Kiwi keeps of its network cannot be read: said, before it looks like a phone that never joined. */
    @Test
    fun startUnread() = picture("start-unread", dark = true) { StartScreen({}, {}, problem = Problem.KeptUnread) }

    private fun lockScreen(
        locks: Set<Lock>, seen: io.github.derlocke_ng.kiwi.SessionViewModel.LockSeen = io.github.derlocke_ng.kiwi.SessionViewModel.LockSeen(), problem: Problem? = null, vpnOn: Boolean = true,
    ): @Composable () -> Unit = {
        LockedScreen(
            Session.Locked(Membership("https://control.papaya.home", "pixel", "", ""), locks, problem = problem), seen, "mira", { _, _, _, _ -> }, {}, {},
            vpn = LockedVpn(io.github.derlocke_ng.kiwi.vpn.VpnSeen(has = true, on = vpnOn), {}, {}),
        )
    }

    private fun lockSeen(finger: io.github.derlocke_ng.kiwi.core.Phone.Finger, waits: Long = 0, left: Int = 5) =
        io.github.derlocke_ng.kiwi.SessionViewModel.LockSeen(finger, if (waits > 0) android.os.SystemClock.elapsedRealtime() + waits else 0, left)

    private val passwordAndFinger = setOf(Lock.Password, Lock.Biometric)

    @Test
    fun locked() = picture("locked", content = lockScreen(passwordAndFinger, lockSeen(io.github.derlocke_ng.kiwi.core.Phone.Finger.Now)))

    @Test
    fun lockedRestarted() = picture("locked-restarted", content = lockScreen(passwordAndFinger, lockSeen(io.github.derlocke_ng.kiwi.core.Phone.Finger.Restarted), vpnOn = false))

    @Test
    fun lockedFingers() = picture("locked-fingers-changed", content = lockScreen(passwordAndFinger, lockSeen(io.github.derlocke_ng.kiwi.core.Phone.Finger.Changed), Problem.FingersChanged))

    @Test
    fun lockedWrong() = picture("locked-wrong", content = lockScreen(setOf(Lock.Password), lockSeen(io.github.derlocke_ng.kiwi.core.Phone.Finger.Off, left = 2), Problem.WrongPassword))

    // the starter stick, asked from its screen's QR code
    private val stickAsk = io.github.derlocke_ng.kiwi.core.Stick.Seen(
        io.github.derlocke_ng.kiwi.core.Stick.Asks.Erase, "1",
        listOf("nothing was installed yet: the one disk here is not empty.", "sda  500 GB  Samsung SSD 870: it holds Windows (NTFS).", "Installing Kiwi ERASES this disk and everything on it."), "",
        listOf(io.github.derlocke_ng.kiwi.core.Stick.Disk(1, "sda  500 GB  Samsung SSD 870")), installs = false, locked = false,
    )

    private fun stick(name: String, state: StickState) = picture(name) { StickScreen(state, {}, {}, {}, {}) }

    @Test
    fun stickAsks() = stick("stick-1-asks", StickState("a1b2c3", stickAsk))

    @Test
    fun stickChoose() = stick(
        "stick-2-choose",
        StickState("a1b2c3", stickAsk.copy(asks = io.github.derlocke_ng.kiwi.core.Stick.Asks.Choose, message = listOf("2 disks here."), disks = listOf(
            io.github.derlocke_ng.kiwi.core.Stick.Disk(1, "sda  500 GB  Samsung SSD 870", "Windows (NTFS)"), io.github.derlocke_ng.kiwi.core.Stick.Disk(2, "nvme0n1  1000 GB  WD Black SN770", "empty"),
        ))),
    )

    @Test
    fun stickPlain() = stick(
        "stick-3-plain",
        StickState("a1b2c3", stickAsk.copy(asks = io.github.derlocke_ng.kiwi.core.Stick.Asks.Plain, disks = emptyList(), message = listOf("this machine's disk cannot be encrypted: it has no TPM 2.0 chip that is switched on (in the firmware settings: TPM, fTPM or PTT)."))),
    )

    @Test
    fun stickInstalls() = stick("stick-4-installs", StickState("a1b2c3", stickAsk.copy(asks = io.github.derlocke_ng.kiwi.core.Stick.Asks.Works, installs = true), started = true))

    @Test
    fun stickReady() = stick("stick-5-ready", StickState("a1b2c3", stickAsk, started = true, ready = true))

    @Test
    fun stickWrong() = stick("stick-6-wrong-code", StickState("a1b2c3", stickAsk, answered = io.github.derlocke_ng.kiwi.core.Stick.Answered.WrongCode))

    @Test
    fun stickLocked() = stick("stick-7-locked", StickState("a1b2c3", stickAsk, answered = io.github.derlocke_ng.kiwi.core.Stick.Answered.Locked))

    @Test
    fun stickNotFound() = stick("stick-8-not-found", StickState("a1b2c3", problem = Problem.StickNotFound))

    /** A new password, looked at while it is typed. */
    @Test
    fun passwordShown() = picture("password-shown") {
        androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            PasswordFields("428913", {}, "428", {}, io.github.derlocke_ng.kiwi.R.string.password_or_pin, true, shownAtFirst = true)
        }
    }

    /** Kept by an older Kiwi: the screen lock beside the password, until the password was typed once. */
    @Test
    fun lockedBoth() = picture("locked-both", content = lockScreen(setOf(Lock.Password, Lock.ScreenLock), lockSeen(io.github.derlocke_ng.kiwi.core.Phone.Finger.Off)))

    /** The VPN's page while Kiwi is locked: how it stands, and no names. */
    @Test
    fun lockedVpn() = picture("locked-vpn") { VpnScreen(vpnOn, null, {}, {}, { _, _, _ -> }, {}, {}, locked = true, shut = true) }

    @Test
    fun lockedWaits() = picture("locked-waits", content = lockScreen(setOf(Lock.Password), lockSeen(io.github.derlocke_ng.kiwi.core.Phone.Finger.Off, waits = 30_000), Problem.TooManyTries))

    @Test
    fun lockedAndroid() = picture("locked-android", content = lockScreen(setOf(Lock.ScreenLock), problem = Problem.NoAnswer))

    /** The same with big letters: nothing is cut off, everything scrolls. */
    @Test
    @Config(qualifiers = "w360dp-h640dp-420dpi", fontScale = 2f)
    fun lockedBig() = picture("locked-big-letters", content = lockScreen(passwordAndFinger, lockSeen(io.github.derlocke_ng.kiwi.core.Phone.Finger.Now)))

    /** Off through a whole rotation of the CA: what to do, in words. */
    @Test
    fun lockedNewCa() = picture("locked-new-ca", content = lockScreen(setOf(Lock.Password), problem = Problem.NotTrusted))

    /** The network password and the recovery key both lost: before it is asked for, while it waits, and at somebody else's phone. */
    @Test
    @Config(qualifiers = "w411dp-h600dp-420dpi")
    fun bothLostAsk() = bothLost("both-lost-1-ask", io.github.derlocke_ng.kiwi.core.ResetSeen("none", setOf("ask"), false, 24))

    @Test
    @Config(qualifiers = "w411dp-h600dp-420dpi")
    fun bothLostWaits() = bothLost("both-lost-2-waits", io.github.derlocke_ng.kiwi.core.ResetSeen("waiting", setOf("stop"), false, 24, "pixel", "Mira", 5, 71_000, mine = true))

    @Test
    @Config(qualifiers = "w411dp-h600dp-420dpi")
    fun bothLostTheirs() = bothLost("both-lost-3-theirs", io.github.derlocke_ng.kiwi.core.ResetSeen("waiting", setOf("confirm", "stop"), false, 24, "laptop-2", "Jonas", 5, 71_000))

    @Test
    @Config(qualifiers = "w411dp-h1500dp-420dpi")
    fun bothLostSet() = bothLost(
        "both-lost-4-set", io.github.derlocke_ng.kiwi.core.ResetSeen("ready", setOf("finish", "stop"), false, 24, "pixel", "Mira", 5, 0, mine = true),
        io.github.derlocke_ng.kiwi.RekeyShown(step = "key", recovery = "AGE-SECRET-KEY-1" + "MADEUP7QUINCE".repeat(5).take(58)),
    )

    private fun bothLost(name: String, seen: io.github.derlocke_ng.kiwi.core.ResetSeen, made: io.github.derlocke_ng.kiwi.RekeyShown = io.github.derlocke_ng.kiwi.RekeyShown()) =
        picture(name, dark = true) { BothLostScreen(io.github.derlocke_ng.kiwi.Shown(value = seen), made, BothLostWays()) }

    /** The control page has another name, and the phone did not find it. */
    @Test
    fun lockedAddressTyped() = picture("locked-address-typed", dark = true) {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(24.dp)) {
            Text(androidx.compose.ui.res.stringResource(io.github.derlocke_ng.kiwi.R.string.address_title), style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
            AddressForm(io.github.derlocke_ng.kiwi.SessionViewModel.AddressAsked(wrong = true), "control.quince.home") {}
        }
    }

    @Test
    fun lockedAddressGone() = picture("locked-address-gone", content = lockScreen(setOf(Lock.Password), problem = Problem.AddressGone))

    @Test
    fun lockNoScreenLock() = picture("lock-no-screen-lock") { androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) { LockChoice(null, false, true, {}, {}) } }

    @Test
    fun autoLock() = picture("auto-lock") { androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) { AutoLockChoices(45, {}, {}) } }

    /** The control node is gone, and its spare can go on: offered, asked, under way, and why it did not. */
    @Test
    fun awaySpare() = picture("away-spare") {
        AwayScreen(
            Session.Away(Membership("https://control.damson.home", "pixel", "", ""), setOf(Lock.Biometric), io.github.derlocke_ng.kiwi.core.AgeKey.new()),
            emptyList(), opening = null, ended = null, onUnlock = {}, onLock = {}, vpnOn = true, spare = theSpare,
        )
    }

    private val theSpare = io.github.derlocke_ng.kiwi.core.SpareSeen("quince", 1766398320)

    private val dials = io.github.derlocke_ng.kiwi.core.Dials(
        "sorbet", "",
        listOf(
            io.github.derlocke_ng.kiwi.core.NewAddress("damson", "198.51.33.20", listOf("Same range as before: 198.51.33.7.", "kumquat of its site waits at this address too."), may = true),
            io.github.derlocke_ng.kiwi.core.NewAddress("fig", "203.0.113.9", listOf("fig was on the VPN from 198.51.100.7 a moment ago: it can be allowed in 3 minutes.", "Its address before is not known.")),
            io.github.derlocke_ng.kiwi.core.NewAddress("lime", "192.0.2.44", until = 1766600000),
        ),
        listOf("sorbet-b"),
    )

    /** Machines that wait behind a new address after a power cut, the control node silent: the masters say it, and allow one once. */
    @Test
    fun awayDials() = picture("away-dials") {
        AwayScreen(
            Session.Away(Membership("https://control.damson.home", "pixel", "", ""), setOf(Lock.Biometric), io.github.derlocke_ng.kiwi.core.AgeKey.new()),
            listOf(io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine("damson", io.github.derlocke_ng.kiwi.unlock.Shows.SilentFar)), opening = null, ended = null, onUnlock = {}, onLock = {}, vpnOn = true, dials = dials,
        )
    }

    @Test
    fun dialsLine() = picture("dials-line") { NowBar(silent = true, seenAt = "10:42", dialing = dials.addresses.take(1)) }

    @Test
    fun dialsAsk() = picture("dials-ask") {
        AllowDialog(io.github.derlocke_ng.kiwi.SessionViewModel.Allowing(dials.addresses[0]), dials, {}, {})
    }

    // a board's image by the download act: under way, done (Open with, Share), stopped, its sum wrong
    @Test
    fun fetchLines() = picture("fetch-lines") {
        val act = io.github.derlocke_ng.kiwi.core.Act.Fetch("/api/files/papaya-board.img.xz", "papaya-board.img.xz", 2_380_000_000, "")
        val f = io.github.derlocke_ng.kiwi.MediaFetch("file:" + act.path, act.name, 912_000_000, act.size, "running", again = act)
        Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            FetchRow(f, {}, {}, {})
            FetchRow(f.copy(done = act.size, state = "done", uri = "content://media/external/downloads/41"), {}, {}, {})
            FetchRow(f.copy(state = "stopped"), {}, {}, {})
            FetchRow(f.copy(state = "failed", problem = io.github.derlocke_ng.kiwi.core.Problem.WrongSum), {}, {}, {})
            FetchRow(f.copy(state = "failed", problem = io.github.derlocke_ng.kiwi.core.Problem.NoFile), {}, {}, {})
        }
    }

    @Test
    fun spareLine() = picture("spare-line") { NowBar(silent = true, seenAt = "10:42", spare = theSpare) }

    // (the question without its window: a field in a dialog never lets a picture settle)
    @Composable
    private fun Asked(ask: io.github.derlocke_ng.kiwi.SessionViewModel.TakeOver) = androidx.compose.foundation.layout.Column(
        Modifier.padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) { TakeOverAsk(ask, "", {}, {}) }

    @Test
    fun spareAsk() = picture("spare-ask") { Asked(io.github.derlocke_ng.kiwi.SessionViewModel.TakeOver(theSpare)) }

    @Test
    fun spareTakes() = picture("spare-takes") {
        TakeOverDialog(io.github.derlocke_ng.kiwi.SessionViewModel.TakeOver(theSpare, running = true, step = "Taking its newest network data"), { _, _ -> }, {})
    }

    @Test
    fun spareBusy() = picture("spare-busy") {
        Asked(io.github.derlocke_ng.kiwi.SessionViewModel.TakeOver(theSpare, problem = Problem.Refused to "damson answers and does not hand over: an apply runs", busy = true))
    }

    /** Unlocking while the control node says nothing: the machines that wait, with the login still going on. */
    @Test
    fun awayAsking() = picture("away-asking") {
        AwayScreen(
            Session.Away(Membership("https://control.damson.home", "pixel", "", ""), setOf(Lock.Biometric), io.github.derlocke_ng.kiwi.core.AgeKey.new(), busy = true),
            listOf(io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine("damson", io.github.derlocke_ng.kiwi.unlock.Shows.Waits)),
            opening = null, ended = null, onUnlock = {}, onLock = {}, vpnOn = true,
        )
    }

    @Test
    fun away() = picture("away") {
        AwayScreen(
            Session.Away(Membership("https://control.damson.home", "pixel", "", ""), setOf(Lock.Biometric), io.github.derlocke_ng.kiwi.core.AgeKey.new(), problem = Problem.NoAnswer),
            listOf(
                io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine("damson", io.github.derlocke_ng.kiwi.unlock.Shows.Waits),
                io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine("papaya", io.github.derlocke_ng.kiwi.unlock.Shows.Silent),
                io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine("quince", io.github.derlocke_ng.kiwi.unlock.Shows.OldKex),
            ),
            opening = null,
            ended = null,
            onUnlock = {}, onLock = {},
        )
    }

    /** On mobile data: through a master, and what a machine without a tunnel and one not waiting say. */
    @Test
    fun awayFar() = picture("away-far") {
        AwayScreen(
            Session.Away(Membership("https://control.damson.home", "pixel", "", ""), setOf(Lock.Biometric), io.github.derlocke_ng.kiwi.core.AgeKey.new(), problem = Problem.NoAnswer),
            listOf(
                io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine("damson", io.github.derlocke_ng.kiwi.unlock.Shows.Waits),
                io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine("papaya", io.github.derlocke_ng.kiwi.unlock.Shows.SilentFar),
                io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine("quince", io.github.derlocke_ng.kiwi.unlock.Shows.Elsewhere),
                io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine("medlar", io.github.derlocke_ng.kiwi.unlock.Shows.NeedsVpn),
            ),
            opening = null,
            ended = null,
            onUnlock = {}, onLock = {}, vpnOn = true,
        )
    }

    @Test
    fun addedWaiting() = picture("add-given-waiting") {
        Given(
            io.github.derlocke_ng.kiwi.core.Added("", null, "[Interface]\nPrivateKey = made-up\nAddress = 10.9.0.40/32\n", "", "", false),
            {}, "annas-phone", io.github.derlocke_ng.kiwi.SessionViewModel.OnVpn.Waiting,
        )
    }

    @Test
    fun addedSaid() = picture("add-given-said", dark = true) {
        Given(
            io.github.derlocke_ng.kiwi.core.Added(
                "", null, "[Interface]\nPrivateKey = made-up\nAddress = 10.9.0.41/32\n", "", "", false,
                said = "annas-phone was added to the VPN. crumble was not told: it gets it with its next update.",
            ),
            {}, "annas-phone", io.github.derlocke_ng.kiwi.SessionViewModel.OnVpn.Waiting,
        )
    }

    @Test
    fun startNetwork() = picture("start-network") { StartNetworkScreen({}, {}) }

    @Test
    fun find() = picture("find") {
        FindScreen(Session.Out(problem = Problem.NoAnswer, detail = "ConnectException: Failed to connect to papaya.home"), {}, Shown(value = listOf("https://status.gate.home")), {})
    }

    @Test
    fun findFirst() = picture("find-first") { FindScreen(Session.Out(), {}) }

    @Test
    @Config(qualifiers = "w411dp-h1400dp-420dpi")
    fun letIn() = picture("let-in") {
        NetworkScreen(visit.url, null, Shown(value = registry), {}, { _, _ -> }, null, letIn = io.github.derlocke_ng.kiwi.core.UseCode("status.gate.home", visit.caMark))
    }

    @Test
    fun findCompare() = picture("find-compare") { FindScreen(Session.Out(), {}, found = visit) }

    @Test
    fun people() = picture("people") { NetworkScreen(visit.url, "ab12cd34", Shown(value = registry), {}, { _, _ -> }, {}) }

    @Test
    fun peopleManage() = picture("people-manage", dark = true) {
        NetworkScreen(visit.url, visit.caMark, Shown(value = registry.copy(control = "https://control.home/", games = emptyList(), services = registry.services.take(2))), {}, { _, _ -> }, {}, onVpn = {}, onManage = {}, vpnOn = true)
    }

    @Test
    fun peopleDark() = picture("people-dark", dark = true) { NetworkScreen(visit.url, null, Shown(value = registry), {}, { _, _ -> }, null) }

    @Test
    @Config(qualifiers = "w411dp-h2000dp-420dpi")
    fun peopleLinked() = picture("people-linked") { NetworkScreen(visit.url, "ab12cd34", Shown(value = registry.copy(linked = listOf(kiwi2))), {}, { _, _ -> }, {}) }

    /** A planned restart with Kiwi open, then closed, side by side, for the owner to say yes or no to. */
    @Test
    @Config(qualifiers = "w1300dp-h860dp-240dpi")
    fun plannedRestart() = picture("planned-restart") {
        val down = io.github.derlocke_ng.kiwi.core.Down("damson", "reboot", "pixel-10a", 1795014540L, control = true, unlock = true)

        @Composable
        fun phone(title: String, content: @Composable () -> Unit) = Column(androidx.compose.ui.Modifier.width(411.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            Surface(androidx.compose.ui.Modifier.fillMaxSize(), border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant)) { content() }
        }

        @Composable
        fun home() {
            val bar = androidx.compose.runtime.remember { BarState() }
            androidx.compose.runtime.CompositionLocalProvider(LocalBar provides bar) {
                Column {
                    TopBar("damson.internal", back = false, onMenu = {}, bar = bar)
                    NowBar(listOf(down), silent = true, seenAt = "15:08")
                    PlaceScreen("/", io.github.derlocke_ng.kiwi.Shown(value = place("home")), {}, noWays)
                }
            }
        }

        @Composable
        fun note(title: String, text: String, time: String) = androidx.compose.material3.Card(androidx.compose.ui.Modifier.fillMaxWidth()) {
            Column(androidx.compose.ui.Modifier.padding(16.dp)) {
                Text("Kiwi · $time", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                if (text.isNotEmpty()) Text(text)
            }
        }
        androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.padding(16.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
            phone("1. Kiwi open: damson restarts") { home() }
            phone("2. Kiwi open: it waits, shown by itself") {
                AwayScreen(
                    Session.Away(Membership("https://control.damson.home", "pixel", "", ""), setOf(Lock.Biometric), io.github.derlocke_ng.kiwi.core.AgeKey.new()),
                    listOf(io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine("damson", io.github.derlocke_ng.kiwi.unlock.Shows.Waits)),
                    opening = null, ended = null, onUnlock = {}, onLock = {}, vpnOn = true,
                )
            }
            phone("3. Kiwi closed: only when you are needed") {
                Column(androidx.compose.ui.Modifier.padding(12.dp)) { note("damson waits for unlock", "Unlock disk", "15:11") }
            }
        }
    }

    @Test
    fun webKeep() = picture("web-keep", dark = true) {
        androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            KeepLine(Keeping("Holiday 2026.zip", done = 41_000_000, whole = 118_000_000), {}, {})
            KeepLine(Keeping("export.csv"), {}, {})
            KeepLine(Keeping("Holiday 2026.zip", 118_000_000, 118_000_000, saved = android.net.Uri.parse("content://media/external/downloads/7"), type = "application/zip"), {}, {})
            KeepLine(Keeping("report.pdf", failed = io.github.derlocke_ng.kiwi.R.string.web_keep_untrusted), {}, {})
        }
    }

    @Test
    fun whoAreYou() = picture("who-are-you") {
        androidx.compose.foundation.layout.Column(Modifier.padding(24.dp)) {
            WhoAreYouForm("mira", {}, io.github.derlocke_ng.kiwi.SessionViewModel.EmergencyAsk("e1", problem = Problem.Refused, detail = "Say who you are."))
        }
    }
}
