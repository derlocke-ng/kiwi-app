package io.github.derlocke_ng.kiwi.ui

import io.github.derlocke_ng.kiwi.ui.theme.tone
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.res.colorResource
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.navigation.NavBackStackEntry
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import android.app.Activity
import android.content.Intent
import io.github.derlocke_ng.kiwi.core.Invite
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.KiwiApplication
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.SessionViewModel
import io.github.derlocke_ng.kiwi.core.Access
import io.github.derlocke_ng.kiwi.core.Home
import io.github.derlocke_ng.kiwi.ui.people.FindScreen
import io.github.derlocke_ng.kiwi.ui.people.NetworkScreen
import io.github.derlocke_ng.kiwi.ui.people.ScanAny
import io.github.derlocke_ng.kiwi.ui.people.StartScreen
import io.github.derlocke_ng.kiwi.vpn.KiwiVpn
import io.github.derlocke_ng.kiwi.vpn.VpnSeen

/** Join first, then the screen lock, then the app. */
@Composable
fun KiwiApp(model: SessionViewModel) {
    // the phone's VPN belongs to neither part: it is reached from the start, from the lock and from either
    val vpn = (LocalContext.current.applicationContext as? KiwiApplication)?.vpn
    CompositionLocalProvider(LocalVpnSeen provides vpn?.seen, LocalStoreWay provides model.storeWay) { Kiwi(model, vpn) }
}

@Composable
private fun Kiwi(model: SessionViewModel, vpn: KiwiVpn?) {
    val context = LocalContext.current
    model.crash?.let { CrashReport(it, model::crashSeen) }
    // waited for: the control node restarts or is silent, or a machine waits for its password
    KeepAwake(model.session.let { it is Session.Away || it is Session.In && (model.silentSince != null || model.downNow().any { d -> d.control }) })
    val onLocalNetwork = rememberOnLocalNetwork()
    var vpnOpen by rememberSaveable { mutableStateOf(false) }
    // the tile's tap, or a config shared into Kiwi: the VPN, where Kiwi is not logged in (logged in: its own route)
    if (model.vpnAsked && model.session !is Session.In) {
        vpnOpen = true
        model.vpnShown()
    }
    if (vpnOpen && vpn != null && model.session !is Session.In) {
        BackHandler { vpnOpen = false }
        // the network whose sites the VPN may be off at by itself: the one joined, or the one used
        val home = when (val now = model.session) {
            is Session.Locked -> homeOf(now.membership.url, now.membership.caPem)
            is Session.Away -> homeOf(now.membership.url, now.membership.caPem)
            is Session.Visiting -> homeOf(now.visit.url, now.visit.caPem, model.offered.value?.domain.orEmpty())
            else -> null
        }
        Surface(Modifier.fillMaxSize()) { Box(Modifier.safeDrawingPadding()) { VpnPane(vpn, home = home, offered = model.sharedConfig, scanned = model.sharedScanned, onOffered = model::sharedConfigTaken, locked = model.session is Session.Locked || model.session is Session.Away, shut = model.session is Session.Locked) } }
        return
    }
    // where the owner was (a job followed, a machine's page) outlives Kiwi locking itself: unlocked, it is
    // there again; only leaving the network forgets it
    val kept = rememberSaveableStateHolder()
    var keptFor by rememberSaveable { mutableStateOf<String?>(null) }
    if (model.session is Session.Out || model.session is Session.Visiting) keptFor?.let { kept.removeState(it); keptFor = null }
    when (val session = model.session) {
        Session.Starting -> Surface(Modifier.fillMaxSize()) {}
        is Session.Out -> {
            // the two ways in: "use" a network, or "run" one
            var way by rememberSaveable { mutableStateOf("") }
            var scanning by rememberSaveable { mutableStateOf(false) }
            // it names a certificate and no secret, so it may rest in the saved state
            var firstCode by rememberSaveable { mutableStateOf("") }
            // a kiwi:// link handed to the app: straight to Join as controller, with it filled in
            if (model.offeredLink != null && way != "run") way = "run"
            // "Join as controller again" on the lock: straight to it
            LaunchedEffect(model.known) { if (model.known != null && way.isEmpty()) way = "run" }
            // a join that still waited when Kiwi was opened again: its screen, not the start
            if (session.step == io.github.derlocke_ng.kiwi.JoinStep.Waits && way != "run") way = "run"
            BackHandler(enabled = way.isNotEmpty() && !session.busy) { way = ""; model.startOver() }
            val stick = model.stick
            // its code scanned: what the starter stick asks, until it is installed or left
            if (stick != null) StickScreen(stick, model::stickYes, model::stickLook, onScan = { model.stickLeave(); way = ""; scanning = true }, onClose = model::stickLeave)
            else when (way) {
                "use" -> FindScreen(
                    session, { name -> onLocalNetwork { model.find(name) } }, model.around, { onLocalNetwork { model.lookAround() } },
                    found = model.foundNetwork, onSame = model::foundSame,
                )
                // the network is known here: its person logs in, without any code
                "run" -> if (model.known != null && model.offeredLink == null) {
                    LaunchedEffect(Unit) { model.loginOffer() }
                    LoginJoinHere(model, onLocalNetwork = { onLocalNetwork(it) }, onScan = model::loginLeave)
                } else {
                    // a phone's one code joins through a one-time VPN: the phone asks first whether Kiwi may be its VPN. The join
                    // waits in the model, which outlives a new activity (dark mode at night); after Kiwi's process ended, the form is
                    // there again to join from
                    val allow = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { answer ->
                        model.askedJoin?.let { (link, name, password) -> if (answer.resultCode == Activity.RESULT_OK) model.join(link, name, password) else model.vpnDeclined() }
                        model.askedJoin = null
                    }
                    // looked at again when the owner comes back from the phone's settings
                    val here = LocalContext.current
                    var screenLock by remember { mutableStateOf(model.can(Lock.ScreenLock)) }
                    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                        screenLock = model.can(Lock.ScreenLock)
                        onPauseOrDispose { }
                    }
                    JoinScreen(
                        session, Build.MODEL, offered = model.offeredLink, onOffered = model::linkTaken, onCancel = model::cancelJoin,
                        screenLock = screenLock, onSetScreenLock = { setScreenLock(here) },
                    ) { link, name, password ->
                        onLocalNetwork {
                            val question = vpn?.takeIf { runCatching { Invite.parse(link) }.getOrNull()?.vpn != null }?.consent()
                            if (question == null) {
                                model.join(link, name, password)
                            } else {
                                model.askedJoin = Triple(link, name, password)
                                allow.launch(question)
                            }
                        }
                    }
                }
                "new" -> {
                    val context = LocalContext.current
                    val browse = { url: String -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; Unit }
                    var asking by rememberSaveable { mutableStateOf(false) }
                    var restoring by rememberSaveable { mutableStateOf(false) }
                    // looked at again when the owner comes back from the phone's settings
                    var noLock by remember { mutableStateOf(!model.can(Lock.ScreenLock)) }
                    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                        noLock = !model.can(Lock.ScreenLock)
                        onPauseOrDispose { }
                    }
                    val setLock = { setScreenLock(context) }
                    // a first machine's code scanned on the start: read once a screen lock can guard the phone's key
                    LaunchedEffect(firstCode, noLock) {
                        if (firstCode.isNotEmpty()) {
                            asking = true
                            if (!noLock) { val code = firstCode; firstCode = ""; onLocalNetwork { model.firstRunAt(code) } }
                        }
                    }
                    if (asking || model.firstRun.starter != null || model.firstRun.made != null) {
                        BackHandler(enabled = model.firstRun.form == null && model.firstRun.made == null) { asking = false; restoring = false; model.firstRunAgain() }
                        // while the machine works its answer is this phone's way in, and a recovery key is shown once: Back does nothing then
                        BackHandler(enabled = model.firstRun.busy || model.firstRun.made != null) {}
                        // its questions asked here; the hoster's sign-in opens in the browser
                        FirstRunScreen(
                            model.firstRun, Build.MODEL,
                            onAt = { text -> onLocalNetwork { io.github.derlocke_ng.kiwi.core.Stick.code(text)?.let(model::stickAt) ?: model.firstRunAt(text) } },
                            onSame = model::firstRunSame,
                            onMake = { code, answers, password, name, apps -> model.firstRunMake(code, answers, password, name, null, apps) },
                            onHoster = { code, hoster, keys -> model.firstRunHoster(code, hoster, keys, browse) },
                            onDone = model::firstRunDone,
                            onAgain = { asking = false; restoring = false; model.firstRunAgain() },
                            onCode = model::firstRunCode,
                            noLock = noLock,
                            onSetLock = setLock,
                            restore = restoring,
                            onBackup = model::firstRunBackup,
                            onRestore = model::firstRunRestore,
                            onRestoreFrom = model::firstRunRestoreFrom,
                            onStopAsking = model::firstRunStopAsking,
                            onOpenPage = { model.firstRun.starter?.let { browse(it.url) } },
                        )
                    } else {
                        // the starter, EtchDroid and the first machine's page open in the phone's browser
                        StartNetworkScreen(onOpen = browse, onJoin = { way = "run" }, onRestore = { restoring = true; asking = true }, onFirstRun = { asking = true })
                    }
                }
                else -> if (scanning) {
                    ScanAny({ scanning = false }) { code ->
                        scanning = false
                        when (code) {
                            is io.github.derlocke_ng.kiwi.core.Scanned.Join -> model.offerLink(code.link)
                            is io.github.derlocke_ng.kiwi.core.Scanned.Use -> { way = "use"; onLocalNetwork { model.find(code.code) } }
                            is io.github.derlocke_ng.kiwi.core.Scanned.Vpn -> model.offerShared(code.config, scanned = true)
                            is io.github.derlocke_ng.kiwi.core.Scanned.First -> { firstCode = code.code; way = "new" }
                            is io.github.derlocke_ng.kiwi.core.Scanned.OfStick -> onLocalNetwork { model.stickAt(code.code) }
                            is io.github.derlocke_ng.kiwi.core.Scanned.No -> Unit
                        }
                    }
                } else {
                    StartScreen({ way = "use" }, { way = "run" }, { vpnOpen = true }, { way = "new" }, vpnOn = vpn?.seen?.on == true, onScan = { scanning = true },
                        problem = session.problem?.takeIf { it == io.github.derlocke_ng.kiwi.core.Problem.KeptUnread }, onAgain = model::readAgain)
                }
            }
        }
        is Session.Visiting -> if (model.loginJoin != null) {
            // this phone is to manage the network it uses: its person logs in
            BackHandler { model.loginLeave() }
            LoginJoinHere(model, onLocalNetwork = { onLocalNetwork(it) }, onScan = null)
        } else {
            LaunchedEffect(session.visit) { if (model.offered.value == null) onLocalNetwork { model.readRegistry() } }
            var open by remember { mutableStateOf<Pair<String, String>?>(null) }
            Box(Modifier.fillMaxSize()) {
                NetworkScreen(
                    at = session.visit.url,
                    caMark = session.visit.caMark,
                    offered = model.offered,
                    onRefresh = model::readRegistry,
                    onOpen = { url, title -> open = url to title },
                    onLeave = {
                        forgetPages(context)
                        model.leave()
                    },
                    onVpn = { vpnOpen = true },
                    onManage = model::loginFromVisit,
                    vpnOn = vpn?.seen?.on == true,
                )
                open?.let { (url, title) ->
                    val linked = model.offered.value?.linkedCas.orEmpty()
                    Web(
                        url, title, session.visit.caPem, model.offered.value?.names.orEmpty() + linked.map { "*." + it.first },
                        { host -> model.offered.value?.has(host) == true }, model.lookup, others = linked,
                    ) { open = null }
                }
            }
        }
        is Session.Locked -> {
            // each time it is locked: a fingerprint may have been turned on, or the phone started, since the last look
            LaunchedEffect(Unit) { model.lookAtLock() }
            LaunchedEffect(Unit) { onLocalNetwork { model.unlockByItself() } }
            LockedScreen(
                session,
                model.lockSeen,
                // never without a name: the person's, else what the network calls this phone
                model.whose.ifEmpty { session.membership.name },
                { lock, password, afterAsking, released -> onLocalNetwork { model.unlock(lock, password, afterAsking, released) } },
                model::asked,
                model::forget,
                // (Android asks once whether Kiwi may be the VPN: that is on the VPN's page)
                vpn = vpn?.let { v -> LockedVpn(v.seen, { on -> if (!on || v.consent() == null) v.switch(on) else vpnOpen = true }) { vpnOpen = true } },
                onWaited = model::lookAtLockAgain,
                repin = model.repin,
                onRepinLook = { onLocalNetwork { model.repinLook() } },
                address = model.addressAsked,
                onAskAddress = model::askAddress,
                onAddress = { typed -> onLocalNetwork { model.takeAddress(typed) } },
                onRepinSame = model::repinSame,
            )
        }
        is Session.Away -> {
            // the VPN came on, or moved to another master: other ways to the machines
            val ways = vpn?.seen?.let { it.on to it.exit }
            var looked by remember { mutableStateOf(ways) }
            LaunchedEffect(ways) { if (ways != looked) { looked = ways; model.awayLook() } }
            AwayScreen(
            session, model.awayMachines, model.awayOpening, model.awayEnded,
            onUnlock = { name -> onLocalNetwork { model.awayUnlock(name) } },
            restarting = model.downNow().firstOrNull { it.control }?.name,
            spare = model.spare,
            onSpare = model::askTakeOver,
            dials = model.dials,
            dialsProblem = model.dialsProblem,
            onAllow = model::askAllow,
            onLock = { model.lock() },
            onVpn = { vpnOpen = true },
            vpnOn = vpn?.seen?.on == true,
            vpnSilent = vpn?.seen?.quiet == true,
        )
            model.takeOver?.let { TakeOverDialog(it, model::takeOver, model::takeOverLater) }
            model.allowing?.let { AllowDialog(it, model.dials, model::allowOnce, model::allowLater) }
        }
        is Session.In -> {
            val key = session.membership.url
            if (keptFor != key) { keptFor?.let { kept.removeState(it) }; keptFor = key }
            if (model.noPerson) {
                // whoever may log in there says it on the control page, in Kiwi: also at a first machine, whose page has no name yet
                var page by remember { mutableStateOf<String?>(null) }
                val waits = model.noPersonMe?.waits.orEmpty()
                NoPersonScreen(
                    // (a phone that waits for its role opens no store: somebody else does)
                    session.membership.name, if (model.storeClosed && waits.isEmpty()) ({ model.askStore(true) }) else null, { page = session.membership.url + "/controllers" },
                    person = model.noPersonMe?.person.orEmpty(), byAccount = model.noPersonMe?.byAccount == true, waits = waits,
                ) { model.lock() }
                if (model.storeAsking) {
                    StorePasswordDialog(model.storeOpening, model.storeProblem, onOpen = { model.openStore(it) {} }, onDismiss = { model.askStore(false) }, onForgot = { model.askForgotten(true) })
                }
                model.emergency?.let { WhoAreYouDialog(it, model::nameEmergency, model::emergencyLater) }
                if (model.forgotten.step.isNotEmpty()) ForgottenPasswordDialog(model.forgotten, model::newPassword) { model.askForgotten(false) }
                page?.let { url ->
                    val host = Uri.parse(url).host.orEmpty().lowercase()
                    val pinned = session.membership.pinnedAt()
                    Web(url, if (pinned != null) "" else host.substringBefore('.'), session.membership.caPem, if (pinned != null) emptyList() else listOf(host), { it.lowercase() == host }, model.lookup, pinned = pinned) { page = null }
                }
            } else kept.SaveableStateProvider(key) { Fleet(session, model, vpn) }
        }
    }
}

@Composable
private fun Fleet(session: Session.In, model: SessionViewModel, vpn: KiwiVpn?) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current = backStackEntry?.destination
    // the tab a screen was opened from (Add machine from Home's +): its tab stays the chosen one
    var lastTab by rememberSaveable { mutableStateOf(Destination.Home.route) }
    // a tab always opens at its start, as the page's menu: what was opened in it before is closed,
    // never kept to come back over it later (the owner, 12 Dec 2026)
    val toTab = { destination: Destination ->
        lastTab = destination.route
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id)
            launchSingleTop = true
        }
    }
    val tabOf = { route: String? -> Destination.entries.firstOrNull { it.route == route?.substringBefore('/') }?.route ?: lastTab }

    // "On by itself" set before the network's domain was known: the domain added, so a site without the control node counts
    val networkDomain = model.seen.network?.domain.orEmpty()
    // (a VPN taken while Kiwi is open knows it too: whether there is one, and which)
    LaunchedEffect(networkDomain, vpn?.seen?.has, vpn?.seen?.name) {
        val domain = networkDomain
        val home = vpn?.home
        vpn?.domainIs(domain)
        if (vpn != null && home != null && home.domain.isEmpty() && domain.isNotEmpty() && home.caPem == session.membership.caPem) vpn.byItself(home.copy(domain = domain))
    }
    // logged in, and every half hour after: a config that changed on the control node since is taken, and a
    // master's WireGuard key being rotated is learnt ahead of its switch. A phone just put on the VPN asks at once
    LaunchedEffect(session.api, vpn?.seen?.name) {
        while (true) {
            val name = vpn?.seen?.name.orEmpty()
            if (vpn != null && name.isNotEmpty()) model.lookAtDevice(name, vpn::removedThere, vpn::follow)
            // a VPN taken from a scanned code knows no device name: found by its address, then followed as any other
            if (vpn != null && name.isEmpty() && vpn.seen.addresses.isNotEmpty()) {
                model.findOwnDevice(vpn.seen.addresses) { found ->
                    vpn.named(found)
                    model.lookAtDevice(found, vpn::removedThere, vpn::follow)
                }
            }
            // the unlock kit as the control node has it now (fetched again only where it changed)
            model.lookAtKit()
            kotlinx.coroutines.delay(30 * 60_000L)
        }
    }
    // no master answers any more: the phone may have been taken off the VPN. Over the Wi-Fi the control node says so
    LaunchedEffect(session.api, vpn?.seen?.name, vpn?.seen?.quiet) {
        while (vpn != null && vpn.seen.name.isNotEmpty() && vpn.seen.quiet && !vpn.seen.removed) {
            model.lookAtDevice(vpn.seen.name, vpn::removedThere, vpn::follow)
            kotlinx.coroutines.delay(60_000L)
        }
    }
    val browser = LocalContext.current
    // a service's page opens inside the app: the phone's browser does not know the fleet's CA
    var open by remember { mutableStateOf<String?>(null) }
    // the control page's login opened to open the secret store: Kiwi reads again when it closes
    var openingStore by remember { mutableStateOf(false) }
    val inApp = remember { object : UriHandler { override fun openUri(uri: String) { open = uri } } }
    val domain = model.seen.network?.domain.orEmpty()
    // the page's menu: every area, opened by More and by the kiwi at the top left, as on the page (the owner, 13 Dec 2026)
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    // the one header bar's title, line and buttons, as the screen shown sets them
    val bar = remember { BarState().apply { there = true } }
    bar.screen = navController.currentBackStackEntryAsState().value?.id
    // an area chosen in the sidebar: opened by the screens' own ways, below
    var goArea by remember { mutableStateOf<String?>(null) }
    val herePath = when {
        current?.route == "place?to={to}" -> backStackEntry?.arguments?.getString("to").orEmpty()
        else -> when (tabOf(current?.route)) {
            Destination.Home.route -> "/"
            Destination.Machines.route -> "/machines"
            Destination.Services.route -> "/services"
            else -> ""
        }
    }
    // a place not read yet has its title from the menu: a slow or silent control node leaves no screen without one
    bar.named = when (current?.route) {
        "place?to={to}" -> everyArea(model.menuAreas).firstOrNull { it.to == herePath.substringBefore('#').substringBefore('?') }?.title
        Destination.Home.route, Destination.Machines.route, Destination.Services.route ->
            stringResource(Destination.entries.first { it.route == current.route }.label)
        else -> null
    }
    Box(Modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalUriHandler provides inApp, LocalBar provides bar, LocalFetchFile provides model::fetchFile, LocalSilent provides (model.silentSince != null || model.downNow().any { it.control })) {
    // how what the owner did ended, once, at the foot; a job left before its end has the way back to it
    val notices = remember { androidx.compose.material3.SnackbarHostState() }
    model.notice?.let { n ->
        val text = noticeText(n)
        val show = stringResource(R.string.notice_show).takeIf { n.what == io.github.derlocke_ng.kiwi.Notice.What.JobEnded && current?.route != "job/{id}" }
        val context = LocalContext.current
        LaunchedEffect(n) {
            if (n.what == io.github.derlocke_ng.kiwi.Notice.What.Back) vibrateOnce(context)
            val did = notices.showSnackbar(text, show, duration = androidx.compose.material3.SnackbarDuration.Short)
            model.noticeSeen(n)
            if (did == androidx.compose.material3.SnackbarResult.ActionPerformed) navController.navigate("job/${n.id}")
        }
    }
    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(notices) },
        // the page's top bar: the sidebar's button and the network; on a screen opened from a tab, back too
        // (as the page's header bar has it; Android's back does the same)
        topBar = {
            val sub = current != null && Destination.entries.none { it.route == current.route }
            // the search is its own bar
            if (current?.route != "search") Column {
                TopBar(
                    domain.ifEmpty { session.membership.url.removePrefix("https://") },
                    back = sub,
                    onMenu = { menuOpen = !menuOpen },
                    bar = bar,
                    // Overview is the network itself: its name is its title
                    named = model.networkName?.name.takeIf { current?.route == Destination.Home.route },
                )
                NowBar(
                    down = model.downNow(),
                    waits = model.waitingNow(),
                    // (its own page says it with the same button)
                    pcs = model.pcsWaiting().filter { herePath.substringBefore('?') != "/desktops/${it.name}" },
                    onPc = model::openDesktop,
                    opened = model.startingNow(),
                    opening = model.awayOpening,
                    ended = model.awayEnded,
                    onUnlock = model::unlockHere,
                    silent = model.silentSince != null,
                    // (a screen with nothing on it yet is from no time)
                    seenAt = model.seenAt.takeIf { it > 0 && bar.waiting == 0 }?.let { java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(java.util.Date(it)) }.orEmpty(),
                    running = model.running.values.toList(),
                    onMachine = { name -> if (model.silentSince == null) model.openMachine(name) },
                    onJob = { navController.navigate("job/$it") },
                    joining = model.joinAsks.map { it.name },
                    onJoining = model::showJoin,
                    spare = model.spare,
                    onSpare = model::askTakeOver,
                    dialing = model.dials?.addresses.orEmpty().filter { it.may },
                    onDialing = model::askAllow,
                    // the job's own screen needs no bar
                    applying = model.applying?.takeUnless { b -> current?.route == "job/{id}" && navController.currentBackStackEntry?.arguments?.getString("id") == b.job },
                    onApplying = { b -> if (b.job.isNotEmpty()) navController.navigate("job/${b.job}") else { menuOpen = false; toTab(Destination.Home) } },
                    // a file of the download act: how far, then Open with and Share (install media have their own place)
                    fetch = model.mediaFetch?.takeIf { it.name.startsWith("file:") },
                    onFetchStop = model::stopMediaFetch,
                    onFetchAgain = { f -> model.fetchFile(f) },
                    onFetchSeen = model::mediaFetchSeen,
                )
            }
        },
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { destination ->
                    NavigationBarItem(
                        // the chosen one stands out as F-Droid's does: the indicator in the main color
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                        ),
                        // a machine's page belongs to Machines; Add machine to the tab it was opened from
                        selected = if (destination == Destination.More) menuOpen || (tabOf(current?.route) == destination.route) else !menuOpen && tabOf(current?.route) == destination.route,
                        // More opens the page's menu, as on the page; the other three are their tabs
                        onClick = { if (destination == Destination.More) menuOpen = !menuOpen else { menuOpen = false; toTab(destination) } },
                        icon = {
                            Icon(painterResource(destination.icon), contentDescription = null)
                        },
                        label = { Text(stringResource(destination.label)) },
                    )
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                // Kiwi draws from edge to edge, so nobody but Kiwi keeps the keyboard off the lower fields and Settings' Save bar
                .imePadding(),
        ) {
            val toMachine = { name: String ->
                if (model.placesFor(session.membership.url) != false) navController.navigate("place?to=" + Uri.encode("/hosts/$name")) else navController.navigate("${Destination.Machines.route}/$name")
            }
            val toJob = { id: String -> navController.navigate("job/$id") }
            // a page of the control node, inside the app
            val openPage = { path: String -> inApp.openUri(session.membership.url.trimEnd('/') + path) }
            // where the page's own links lead: Kiwi's screen for it where there is one, else the page itself
            val toPage = { to: String ->
                val route = kiwiRoute(to)
                val tab = Destination.entries.firstOrNull { it.route == route }
                when {
                    // a link to the Machines table with its filter: the tab, filtered so
                    // the Machines table with the link's filter, or none: a filter left from before would hide what it leads to
                    tab == Destination.Machines -> { model.query(machinesFilter(to).orEmpty()); toTab(tab) }
                    tab != null -> toTab(tab)
                    route != null -> navController.navigate(route)
                    to.startsWith("/") -> openPage(to)
                    // a page of the network: inside Kiwi, checked against the network's CA (the web view sends any other to the browser)
                    to.startsWith("https://") -> inApp.openUri(to)
                }
                Unit
            }
            // the secret store closed: the network password opens it, asked here (an older control
            // node: its login page inside Kiwi, and read again when that closes)
            val openStore: (() -> Unit)? = if (model.storeClosed) ({ model.askStore(true) }) else null
            if (model.storeAsking) {
                StorePasswordDialog(
                    model.storeOpening, model.storeProblem,
                    onOpen = { password -> model.openStore(password) { openingStore = true; openPage("/login") } },
                    onDismiss = { model.askStore(false) },
                    onForgot = { model.askForgotten(true) },
                )
            }
            model.emergency?.let { WhoAreYouDialog(it, model::nameEmergency, model::emergencyLater) }
            if (model.forgotten.step.isNotEmpty()) {
                ForgottenPasswordDialog(model.forgotten, model::newPassword, onNoKey = {
                    model.askForgotten(false)
                    model.askStore(false)
                    navController.navigate("${Destination.More.route}/both-lost") { launchSingleTop = true }
                }) { model.askForgotten(false) }
            }
            model.oldPhone?.let { OldPhoneDialog(it, model::oldPhoneAnswered) }
            model.oldPhoneLeft?.let { (name, what) -> OldPhoneLeftDialog(name, what, model::oldPhoneLeftClosed) }
            // the control page's places, drawn as the page draws them (kiwi-server 632); Kiwi's own screens
            // stay for what the phone does better: adding (a page with its steps), its VPN, its lock, Settings
            val placeRoute = { path: String -> "place?to=" + Uri.encode(path) }
            // Remove… of a machine: the page has it as a fold of its page, Kiwi asks here
            var removing by rememberSaveable { mutableStateOf("") }
            if (removing.isNotEmpty()) RemoveMachineDialog(removing, onRemove = { model.run("remove", listOf(removing), toJob); removing = "" }, onNo = { removing = "" })
            val openPlace: (String) -> Unit = { linked ->
                // a spot on the page that is a section of Kiwi's settings (Compliance's Documents for audits)
                val asked = settingsSpot(linked)
                // a spot on a place (a desktop's #install, /access#tor): the place opens there
                val spot = asked.substringAfter('#', "").takeIf { Regex("[A-Za-z0-9_-]{1,64}").matches(it) }?.let { "#$it" }.orEmpty()
                // a place on a page (/settings#documents): the page itself, as Kiwi has no place within one
                // and a setup step's "Fetch the install media" is a file: the place that has its Fetch
                val path = installMediaPlace(asked.substringBefore('#').ifEmpty { "/" })
                val job = Regex("^/jobs/([A-Za-z0-9._-]{1,80})$").find(path.substringBefore('?'))?.groupValues?.get(1)
                val route = kiwiRoute(path)
                val own = machineOwn(asked)
                when {
                    own is MachineOwn.Rebuild -> navController.navigate("machines/${own.name}/rebuild")
                    own is MachineOwn.Remove -> removing = own.name
                    own is MachineOwn.Move -> navController.navigate(own.route)
                    // pages of the control page that are no place: Kiwi has them itself
                    asked == "/recover" -> model.askForgotten(true)
                    asked == "/credential-reset" -> navController.navigate("${Destination.More.route}/both-lost") { launchSingleTop = true }
                    asked == "/controllers/recovery" -> navController.navigate("${Destination.More.route}/recovery-key")
                    asked == "/controllers/move" -> navController.navigate("${Destination.More.route}/rekey")
                    // the status page, for everyone on the network (HTML only): Kiwi's Service directory reads the same
                    path.substringBefore('?') in setOf("/status", "/start") -> navController.navigate("${Destination.More.route}/people")
                    path.substringBefore('?') == "/machines/add" -> navController.navigate("add/machine")
                    job != null -> toJob(job)
                    // an address that only shows something once (a LUKS password): shown here, Kiwi stays
                    path.startsWith("/api/") -> model.peekOnce(path)
                    path.startsWith("/machines") -> { model.machinesPlace(path); toTab(Destination.Machines) }
                    path == "/" || path == "/services" -> toTab(if (path == "/") Destination.Home else Destination.Services)
                    // Settings: Kiwi's own until the page's sections come as a place on every control node
                    route != null && (route.substringBefore('?').endsWith("settings") || route.endsWith("/snapshots")) -> navController.navigate(route)
                    else -> navController.navigate(placeRoute(path + spot))
                }
            }
            // a setup step's link: Kiwi's own Settings, or its place (install media, Devices); only an older control
            // node's page opens as a page, where a file cannot be fetched
            val openStep: (String) -> Unit = { path ->
                val settings = stepSettings(path)
                when {
                    settings != null -> navController.navigate("machines/$settings/settings")
                    model.placesFor(session.membership.url) != false -> openPlace(path)
                    else -> openPage(path)
                }
            }
            // a file of the control node: the phone asks where it goes, then Kiwi writes it there
            var saving by rememberSaveable { mutableStateOf("") }
            val savePlace = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { to ->
                if (to != null && saving.isNotEmpty()) model.saveFile(saving, to)
                saving = ""
            }
            val inviteTitle = stringResource(R.string.invite_controller)
            val inviteText = stringResource(R.string.invite_controller_text)
            val inviteNote = stringResource(R.string.invite_controller_note)
            var foundAsked by remember { mutableStateOf<io.github.derlocke_ng.kiwi.core.PageFound?>(null) }
            val placeWays = PlaceWays(
                act = { here, doing, then ->
                    // adding: Kiwi's own pages with their steps
                    val add = doing.takeIf { it.startsWith("add:") }?.let { kiwiRoute(it) }
                    // the Recovery plan's Move… is for a machine that is lost
                    val gone = Regex("^move-gone:([a-z0-9][a-z0-9-]{0,62})$").find(doing)?.groupValues?.get(1)
                    when {
                        gone != null -> navController.navigate(MachineOwn.Move(gone, gone = true).route)
                        add != null -> navController.navigate(add)
                        // Kiwi's own window with the QR code: the page's answer is a card of its own with a long text
                        doing == "add-controller" -> model.inviteController(inviteTitle, inviteText, inviteNote)
                        else -> model.placeAct(here, doing, then)
                    }
                },
                send = { here, act, typed, then ->
                    // a machine's backup opened: a screen of its own, which goes from folder to folder
                    val backup = io.github.derlocke_ng.kiwi.core.OpenBackup.askOf(act)
                    // Erase everywhere: the page's list with its ticks is no place, Kiwi's own screen shows it
                    val erased = (act.fields + typed).lastOrNull { it.first == "name" }?.second?.trim()?.lowercase()
                    if (backup != null) {
                        model.leaveBackup()
                        model.openBackup(backup, deeper = true)
                        navController.navigate("backup") { launchSingleTop = true }
                    } else if (act.path == "/accounts/erase/list" && erased != null && Regex("[a-z0-9_-]{2,32}").matches(erased)) {
                        navController.navigate("${Destination.More.route}/accounts/erase/$erased")
                    } else {
                        model.placeSend(here, act, typed, then)
                    }
                },
                open = openPlace,
                replace = { path ->
                    if (path.startsWith("/machines")) {
                        model.machinesPlace(path)
                    } else if (kiwiRoute(path)?.substringBefore('?')?.endsWith("settings") == true) {
                        openPlace(path)
                    } else if (navController.previousBackStackEntry?.arguments?.getString("to") == path) {
                        // a form's page sends back where it came from (New account → Accounts): back to it, read again
                        navController.popBackStack()
                        model.readPlace(path)
                    } else {
                        navController.navigate(placeRoute(path)) { navController.currentDestination?.id?.let { popUpTo(it) { inclusive = true } } }
                    }
                },
                openUri = { inApp.openUri(it) },
                page = openPage,
                job = toJob,
                busy = model.placeBusy,
                changes = model.changeCount,
                follow = model::followPlace,
                looks = model::lookAtLists,
                late = model::saidLate,
                fetch = { name -> model.fetchMedia(name) },
                fetchFile = model::fetchFile,
                save = { path ->
                    saving = path
                    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
                    val name = when {
                        path == io.github.derlocke_ng.kiwi.core.Places.NETWORK_BACKUP -> "kiwi-network-$day.tar"
                        path.startsWith("/settings/documents.zip") -> "audit-documents-$day.zip"
                        else -> path.substringBefore('?').substringAfterLast('/')
                    }
                    runCatching { savePlace.launch(name) }
                },
            )
            val placeSlot: @Composable (String, kotlinx.serialization.json.JsonObject) -> Unit = { name, part ->
                when (name) {
                    "picture" -> model.homePage?.map?.let { PageSection(stringResource(R.string.network_map)); MapView(it) { to ->
                        val site = io.github.derlocke_ng.kiwi.core.Pages.siteIn(to)
                        if (site != null) model.openInMap(site) else if (to.startsWith("/")) openPlace(to) else toPage(to)
                    } }
                    "details" -> part.a("data").firstOrNull()?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                        ?.substringAfterLast('/')?.let { name -> model.seen.network?.machines?.firstOrNull { it.name == name } }
                        ?.let { MachineDetails(it) }
                    "logins" -> part.a("data").firstOrNull()?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
                        ?.removePrefix("/api/hosts/")?.removeSuffix("/logins")?.takeIf { io.github.derlocke_ng.kiwi.core.isControllerName(it) }
                        ?.let { machine -> LoginsPart(machine, model.logins?.takeIf { it.first == machine }?.second) { show -> if (show) model.showLogins(machine) else model.hideLogins() } }
                    "next-step" -> part.a("data").firstOrNull()?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }?.substringAfter("machine=", "")
                        ?.let { machine -> model.steps.filter { it.machine == machine } }?.takeIf { it.isNotEmpty() }
                        ?.let { SetupSteps(it, { a, at -> model.runStep(a, at, toJob) }, openStep, title = part.s("title").ifEmpty { null }) }
                    "sshca-sign" -> {
                        LaunchedEffect(Unit) { model.readSshCa() }
                        SshSignPart(part.s("title").ifEmpty { stringResource(R.string.sshca) }, model.keys, model::signSshKey)
                    }
                    "use-code" -> PlaceSlots.useLink(model.placeShown["/devices/use"]?.value)?.let { Qr(it) }
                }
            }
            // the page's places, as this control node was found to serve them (now or at the last login); not known
            // yet: the place too (it shows its loading, or why it cannot), never Kiwi's own screens first and then a jump
            val usePlaces = model.placesFor(session.membership.url) != false
            if (menuOpen) {
                androidx.activity.compose.BackHandler { menuOpen = false }
            }
            // an area from the sidebar: the bar's three as their tabs, the rest from the start, as the page's menu
            LaunchedEffect(goArea) {
                val to = goArea ?: return@LaunchedEffect
                goArea = null
                when {
                    to == "/" -> toTab(Destination.Home)
                    to.startsWith("/machines") -> toTab(Destination.Machines)
                    to == "/services" -> toTab(Destination.Services)
                    to.startsWith("kiwi:") -> {
                        lastTab = Destination.More.route
                        navController.navigate(to.removePrefix("kiwi:")) { popUpTo(navController.graph.findStartDestination().id); launchSingleTop = true }
                    }
                    else -> {
                        lastTab = Destination.More.route
                        navController.popBackStack(navController.graph.findStartDestination().id, false)
                        val route = kiwiRoute(to)
                        when {
                            usePlaces -> openPlace(to)
                            route != null -> navController.navigate(route)
                            else -> openPage(to)
                        }
                    }
                }
            }
            val homeAdd: (String) -> Unit = { what ->
                when (what) {
                    "device" -> navController.navigate("add")
                    // at the kind tapped, as the page's + does
                    "phone", "pc" -> navController.navigate("add/kind/$what")
                    "node", "board", "master", "router" -> navController.navigate("add/machine/" + machineKind(what))
                    "controller" -> navController.navigate("add/controller")
                    "account" -> if (usePlaces) openPlace("/accounts") else navController.navigate("${Destination.More.route}/accounts")
                    "machine" -> navController.navigate("add/machine")
                    "app" -> navController.navigate("add/app")
                    "linked" -> navController.navigate("add/linked")
                    // anything else: the control page has it
                    else -> inApp.openUri(session.membership.url)
                }
            }
            model.shownOnce?.let { ShownOnceDialog(it, model::shownOnceSeen, model.shownAsCode) }
            // a new controller asks to join: over everything, the QR code that brought it too
            model.joinShown?.let { ask ->
                JoinAskDialog(ask, model.joinBusy, model.joinProblem, { model.answerJoin(true) }, { model.answerJoin(false) }, model::joinLater)
            }
            model.takeOver?.let { TakeOverDialog(it, model::takeOver, model::takeOverLater) }
            model.allowing?.let { AllowDialog(it, model.dials, model::allowOnce, model::allowLater) }
            model.switchAsk?.let { SwitchWaitsDialog(it.names, model::switchAnyway, model::switchLater) }
            // a job the control node did not start: said where it was asked for
            model.startProblem?.let { (problem, detail) ->
                AlertDialog(
                    onDismissRequest = model::startProblemSeen,
                    // its own window, over the line that says the control node is silent: said here too
                    text = { CompositionLocalProvider(LocalSilent provides false) { Trouble(problem, detail) } },
                    confirmButton = { androidx.compose.material3.OutlinedButton(onClick = model::startProblemSeen) { Text(stringResource(R.string.close)) } },
                )
            }
            // between the tabs a crossfade; a page opened slides in over the one it came from, as in F-Droid
            val tabs = Destination.entries.map { it.route }.toSet()
            fun tabToTab(a: NavBackStackEntry, b: NavBackStackEntry) = a.destination.route in tabs && b.destination.route in tabs
            // the tile's tap or a config shared into Kiwi: its VPN; a link file: Link a network
            LaunchedEffect(model.vpnAsked) {
                if (model.vpnAsked) {
                    model.vpnShown()
                    navController.navigate("${Destination.More.route}/vpn") { launchSingleTop = true }
                }
            }
            // a note of a machine waiting for unlock: its page, with Unlock disk
            LaunchedEffect(model.logAsked) {
                if (model.logAsked) {
                    model.logShown()
                    if (model.placesFor(session.membership.url) != false) navController.navigate("place?to=" + Uri.encode("/activity")) else navController.navigate("${Destination.More.route}/activity")
                }
            }
            LaunchedEffect(model.machineAsked) {
                model.machineAsked?.let {
                    model.machineShown()
                    toMachine(it)
                }
            }
            LaunchedEffect(model.desktopAsked) {
                model.desktopAsked?.let {
                    model.desktopShown()
                    openPlace("/desktops/$it")
                }
            }
            // a machine waiting for unlock is told by a note: Android asks once whether Kiwi may show notes
            val context = LocalContext.current
            val askNotes = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
            LaunchedEffect(model.watching) {
                if (model.watching && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                    androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val prefs = context.getSharedPreferences("watch-asked", android.content.Context.MODE_PRIVATE)
                        !prefs.getBoolean("asked", false) && prefs.edit().putBoolean("asked", true).commit()
                    }
                ) {
                    askNotes.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            LaunchedEffect(model.sharedLinkFile) {
                if (model.sharedLinkFile != null) navController.navigate("add/linked") { launchSingleTop = true }
            }
            NavHost(
                navController,
                startDestination = Destination.Home.route,
                enterTransition = { if (tabToTab(initialState, targetState)) fadeIn(tween(300)) else slideInHorizontally(tween(350)) { it } },
                exitTransition = {
                    if (tabToTab(initialState, targetState)) fadeOut(tween(300)) else slideOutHorizontally(tween(350)) { -it / 3 } + scaleOut(tween(350), 0.9f) + fadeOut(tween(350))
                },
                popEnterTransition = {
                    if (tabToTab(initialState, targetState)) fadeIn(tween(300)) else slideInHorizontally(tween(350)) { -it / 3 } + scaleIn(tween(350), 0.9f) + fadeIn(tween(350))
                },
                popExitTransition = { if (tabToTab(initialState, targetState)) fadeOut(tween(300)) else slideOutHorizontally(tween(350)) { it / 2 } + fadeOut(tween(350)) },
            ) {
                composable(Destination.Home.route) {
                    // this phone came onto the VPN: the card that waits for it is read again until the control node has seen it
                    val waits = model.steps.any { it.reached == false }
                    LaunchedEffect(vpn?.seen?.on, waits) {
                        while (waits && vpn?.seen?.on == true) {
                            kotlinx.coroutines.delay(5_000)
                            model.stepsAgain()
                        }
                    }
                    if (usePlaces) {
                        PlaceScreen(
                            "/", model.placeShown["/"], { model.readPlace("/") }, placeWays, placeSlot,
                            onCheckNow = { model.checkNow(); model.readPlace("/") },
                            actions = {
                                IconButton(onClick = { navController.navigate("search") }) { Icon(painterResource(R.drawable.ic_search), contentDescription = stringResource(R.string.search_hint)) }
                                if (model.mayAdd) AddMenu { what -> homeAdd(what) }
                            },
                            above = {
                                KiwiOwnTop(
                                    model.seen, openStore, { without -> model.publishRestored(without) }, model.publishing, model::haveIt, model.steps,
                                    { a, at -> model.runStep(a, at, toJob) }, openStep,
                                    me = session.membership.name,
                                    phoneVpn = vpn?.seen?.let { v -> phoneVpnBefore(model.steps, model.seen.network?.machines.orEmpty().any { it.role == "master" }, v.has, v.on, v.auto) },
                                    onVpn = { navController.navigate("${Destination.More.route}/vpn") },
                                    onRecovery = { navController.navigate("${Destination.More.route}/recovery-key") }.takeIf { model.recoveryOpen },
                                )
                            },
                        )
                        return@composable
                    }
                    HomeScreen(
                        model.seen, session.membership.url.removePrefix("https://"), { model.refresh() }, toMachine, toTab, model::haveIt,
                        onApplyAll = { names -> model.run("apply", names, toJob) },
                        table = model.overview,
                        onSite = { filter -> model.query(filter); toTab(Destination.Machines) },
                        onSearch = { navController.navigate("search") },
                        onUpdateAll = { model.run("update", emptyList(), toJob) },
                        steps = model.steps,
                        onStep = { a, at -> model.runStep(a, at, toJob) },
                        onPage = openStep,
                        onVpn = { navController.navigate("${Destination.More.route}/vpn") },
                        onPublishRestored = { without -> model.publishRestored(without) },
                        me = session.membership.name,
                        publishing = model.publishing,
                        page = model.homePage,
                        onTo = toPage,
                        onRun = { action, machine -> model.run(action, listOf(machine), toJob) },
                        onMute = model::mute,
                        onCheckNow = model::checkNow,
                        onOpenStore = openStore,
                        onUnlock = model::unlockHere,
                        onAdd = homeAdd,
                    )
                }
                composable("add/linked") {
                    var fresh by rememberSaveable { mutableStateOf(true) }
                    LaunchedEffect(Unit) { if (fresh) { model.linkAgain(); fresh = false } }
                    val shareTitle = stringResource(R.string.link_share)
                    LinkNetworkScreen(
                        model.linking, model.linkedNow, model.linkedAlready, model.linkProblem,
                        shared = model.sharedLinkFile, onShared = model::sharedLinkFileTaken,
                        // the link file goes out by the phone's share sheet: mail, a messenger, Files
                        onShare = {
                            model.shareLinkFile { card ->
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, card)
                                runCatching { browser.startActivity(Intent.createChooser(send, shareTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            }
                        },
                        onTake = model::takeLinkFile,
                        onApply = { hosts -> model.run("apply", hosts) { id -> navController.navigate("job/$id") } },
                        onShareSigned = { file, text ->
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, file).putExtra(Intent.EXTRA_TITLE, file)
                            runCatching { browser.startActivity(Intent.createChooser(send, file).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        },
                    )
                }
                composable("add/app") {
                    // an app runs on a machine: which one first, then its settings, where its apps are ticked
                    val pick = { name: String -> navController.popBackStack(); navController.navigate("add/app/$name") }
                    // only one it could be: no question
                    val only = model.seen.network?.machines.orEmpty().filter { !it.isMaster }.singleOrNull()?.name
                    if (only != null) LaunchedEffect(only) { pick(only) } else PickMachine(model.seen, pick)
                }
                composable("add/app/{name}") { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    val toSettings = { navController.popBackStack(); navController.navigate("${Destination.Machines.route}/$name/settings") }
                    // the catalogue comes with the form for a new machine; a control node without one: the machine's settings
                    LaunchedEffect(Unit) { if (model.machineForm.value == null) model.readMachineForm() }
                    val apps = model.machineForm.value?.apps
                    if (apps != null && apps.groups.isEmpty() || apps == null && model.machineForm.problem != null) {
                        LaunchedEffect(Unit) { toSettings() }
                    } else {
                        AddAppScreen(
                            name, model.settings, apps ?: io.github.derlocke_ng.kiwi.core.AppCatalogue(), model.settingsBusy, model.saved,
                            onRead = { model.readSettings(name) },
                            onSave = { changes -> model.saveSettings(name, changes, true, toJob) },
                            onSettings = toSettings,
                            onMachine = { navController.popBackStack(); toMachine(name) },
                        )
                    }
                }
                // the + menu's Node, Board, Master and Router open at their kind (kiwi-server's addflow kinds)
                for (route in listOf("add/machine", "add/machine/{kind}")) composable(route) { entry ->
                    var fresh by rememberSaveable { mutableStateOf(true) }
                    LaunchedEffect(Unit) { if (fresh) { model.machineAddAgain(); fresh = false } }
                    // left: the password that waits for the host key's yes goes with the screen
                    val activity = androidx.activity.compose.LocalActivity.current
                    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (activity?.isChangingConfigurations != true) model.machineKeyLeft() } }
                    AddMachineScreen(
                        model.machineForm, model.machineAdded, model.adding, model.machineWrong, model.machineProblem, model.machineHoster,
                        onRead = model::readMachineForm,
                        onAdd = { kind, way, fields, apps, checks -> model.addMachine(kind, way, fields, apps, checks) },
                        onHoster = { provider, keys -> model.machineHosterLogin(provider, keys) { url -> runCatching { browser.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } },
                        onStep = { a, at -> model.runStep(a, at, toJob) },
                        onPage = openStep,
                        onMachine = { name -> navController.popBackStack(); toMachine(name) },
                        startKind = entry.arguments?.getString("kind").orEmpty(),
                        failed = model.machineFailed,
                        onJob = toJob,
                    )
                    model.machineKey?.let { AdoptKeyDialog(it, onNo = model::machineKeyNot, onYes = model::machineKeyIs) }
                }
                // the + menu's Smartphone and PC or laptop open at their kind
                for (route in listOf("add", "add/kind/{kind}")) composable(route) { entry ->
                    // a new Add starts empty; turning the phone keeps what was given
                    var fresh by rememberSaveable { mutableStateOf(true) }
                    LaunchedEffect(Unit) { if (fresh) { model.addedSeen(); fresh = false } }
                    AddScreen(model.addChoices, model.added, model.adding, model.addProblem, false, model::readAdd, model::add, made = model.accountMade, onDone = { model.addedSeen(); navController.popBackStack() }, addedName = model.addedName, onVpn = model.onVpn, onWatch = model::watchOnVpn, startKind = entry.arguments?.getString("kind").orEmpty()) }
                composable("add/controller") {
                    // a new Add starts empty: what another Add gave once is not shown again here
                    var fresh by rememberSaveable { mutableStateOf(true) }
                    LaunchedEffect(Unit) { if (fresh) { model.addedSeen(); fresh = false } }
                    AddScreen(model.addChoices, model.added, model.adding, model.addProblem, true, model::readAdd, model::add, made = model.accountMade, onDone = { model.addedSeen(); navController.popBackStack() }, addedName = model.addedName, onVpn = model.onVpn, onWatch = model::watchOnVpn)
                }
                composable("search") {
                    val placed = model.overview?.groups.orEmpty().flatMap { g -> g.machines.map { it.name to if (g.masters) "" else g.site } }.toMap()
                    SearchScreen(
                        model.seen, model.recentSearches, model::searched, model::clearSearches,
                        onBack = { navController.popBackStack() },
                        onMachine = toMachine,
                        onService = { s -> inApp.openUri("https://" + s.address) },
                        onSite = { site -> model.query("site:" + slugOf(site)); toTab(Destination.Machines) },
                        sitesOf = { m -> placed[m.name] ?: m.site },
                        areas = everyArea(model.menuAreas),
                        onArea = { to -> navController.popBackStack(); openPlace(to) },
                        pageFound = model.pageFound,
                        onFindOnPage = model::findOnPage,
                        waits = model.waitingNow(),
                        onFound = { f ->
                            when (val act = f.act) {
                                is io.github.derlocke_ng.kiwi.core.Act.Open -> { navController.popBackStack(); openPlace(act.to) }
                                is io.github.derlocke_ng.kiwi.core.Act.Download -> placeWays.save(act.path)
                                is io.github.derlocke_ng.kiwi.core.Act.Fetch -> model.fetchFile(act)
                                // a job or a form the page sends: asked first, in the page's words where it has some
                                is io.github.derlocke_ng.kiwi.core.Act.Send -> foundAsked = f
                                else -> {}
                            }
                        },
                    )
                    foundAsked?.let { f ->
                        val act = f.act as io.github.derlocke_ng.kiwi.core.Act.Send
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { foundAsked = null },
                            text = { Text(act.confirm.ifEmpty { f.title.trimEnd('…') + "?" }) },
                            confirmButton = {
                                androidx.compose.material3.Button(onClick = {
                                    foundAsked = null
                                    model.placeSend("/", act, emptyList()) { sent ->
                                        when (sent) {
                                            is io.github.derlocke_ng.kiwi.core.Sent.Job -> toJob(sent.id)
                                            is io.github.derlocke_ng.kiwi.core.Sent.Place -> { navController.popBackStack(); openPlace(sent.to) }
                                            else -> {}
                                        }
                                    }
                                }) { Text(stringResource(R.string.yes)) }
                            },
                            dismissButton = { androidx.compose.material3.OutlinedButton(onClick = { foundAsked = null }) { Text(stringResource(R.string.cancel)) } },
                        )
                    }
                }
                composable(Destination.Services.route) {
                    if (usePlaces) {
                        PlaceScreen("/services", model.placeShown["/services"], { model.readPlace("/services") }, placeWays, placeSlot,
                            onCheckNow = { model.checkNow(); model.readPlace("/services") }, above = { openStore?.let { KiwiOwnTop(model.seen, it, null, false, {}, emptyList(), { _, _ -> }, {}) } })
                        return@composable
                    }
                    // what linked networks share comes with the registry
                    LaunchedEffect(Unit) { if (model.offered.value == null) model.readRegistry() }
                    ServicesScreen(
                        model.seen, { model.refresh(); model.readRegistry() }, model.overview, linked = model.offered.value?.linked.orEmpty(),
                        onVpn = { navController.navigate("${Destination.More.route}/vpn") },
                        page = model.servicesPage,
                        onTo = toPage,
                        onLogins = toMachine,
                        onCheckNow = model::checkNow,
                        onOpenStore = openStore,
                    )
                }
                composable(Destination.Machines.route) {
                    if (usePlaces) {
                        val path = model.machinesPath
                        PlaceScreen(path, model.placeShown[path], { model.readPlace(path) }, placeWays, placeSlot,
                            onCheckNow = { model.checkNow(); model.readPlace(path) }, above = { openStore?.let { KiwiOwnTop(model.seen, it, null, false, {}, emptyList(), { _, _ -> }, {}) } })
                        return@composable
                    }
                    MachinesScreen(
                        model.seen, { model.refreshTable() }, toMachine,
                        table = model.table.takeUnless { model.noTable }, tableQuery = model.tableQuery, onQuery = model::query,
                        onDesktop = { navController.navigate("${Destination.More.route}/computers") },
                        // as Kiwi Server's Machines: Update network… and Add machine beside the list
                        onUpdate = { model.run("update", emptyList(), toJob) },
                        onAddMachine = { navController.navigate("add/machine") },
                        starting = model.starting,
                        onVpn = { navController.navigate("${Destination.More.route}/vpn") },
                        onCheckNow = model::checkNow,
                        onOpenStore = openStore,
                    )
                }
                composable("${Destination.Machines.route}/{name}") { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    MachineScreen(
                        seen = model.seen,
                        name = name,
                        logins = model.logins?.takeIf { it.first == name }?.second,
                        // a pull reads the firmware offer and the parts' ways again too
                        onRefresh = { model.refresh(); model.readFirmware(name); model.readMoves(name); model.readNetboot(name) },
                        onLogins = { show -> if (show) model.showLogins(name) else model.hideLogins() },
                        onRun = { action -> model.run(action, listOf(name), toJob) },
                        starting = model.starting,
                        onSettings = { navController.navigate("${Destination.Machines.route}/$name/settings") },
                        onService = { container, op -> model.run("service", listOf(name), op, container, toJob) },
                        onSnapshots = { navController.navigate("${Destination.Machines.route}/$name/snapshots") },
                        firmware = model.firmware?.takeIf { it.first == name }?.second,
                        onReadFirmware = { model.readFirmware(name) },
                        onFirmware = { now, only -> model.run(if (now) "firmware-now" else "firmware", listOf(name), only, "", toJob) },
                        onRunPart = { action, part -> model.run(action, listOf(name), "", part, toJob) },
                        onDisks = { if (usePlaces) openPlace("/unlock") else navController.navigate("${Destination.More.route}/disks") },
                        moves = model.moves?.takeIf { it.first == name }?.second,
                        onReadMoves = { model.readMoves(name) },
                        onMove = { navController.navigate("${Destination.Machines.route}/$name/move") },
                        media = model.media?.takeIf { it.first == name }?.second,
                        fetch = model.mediaFetch?.takeIf { it.name == name },
                        onReadMedia = { model.readMedia(name) },
                        onMedia = { make -> model.makeMedia(name, make, toJob) },
                        onFetch = { model.fetchMedia(name) },
                        onStopFetch = model::stopMediaFetch,
                        onRebuild = { navController.navigate("${Destination.Machines.route}/$name/rebuild") },
                        onHistory = { navController.navigate("${Destination.Machines.route}/$name/history") },
                        netboot = model.netboot?.takeIf { it.first == name }?.second,
                        onReadNetboot = { model.readNetboot(name) },
                        onNetboot = { cancel, restart -> model.netboot(name, cancel, restart, toJob) },
                        // the machine the control page runs on cannot remove itself
                        seenHere = model.seen.network?.machines?.firstOrNull { it.name == name }?.modules?.contains("control") != false,
                    )
                }
                composable("${Destination.Machines.route}/{name}/rebuild") { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    RebuildScreen(
                        name, model.rebuild?.takeIf { it.first == name }?.second, { model.readRebuild(name) },
                        onStep = { a, at -> model.runStep(a, at, toJob) },
                        onPage = openStep,
                    )
                }
                composable(
                    "${Destination.Machines.route}/{name}/move?part={part}&to={to}&gone={gone}",
                    arguments = listOf("part", "to", "gone").map { androidx.navigation.navArgument(it) { defaultValue = "" } },
                ) { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    MoveScreen(
                        name, model.moves?.takeIf { it.first == name }?.second, model.movePlan, model.starting,
                        onRead = { model.readMoves(name) },
                        onPlan = { part, to, gone -> model.readMovePlan(name, part, to, gone) },
                        onForget = model::forgetMovePlan,
                        onMove = { part, to, gone -> model.run(if (gone) "move-gone" else "move", listOf(name, to), "", part) { job -> navController.popIfOn(entry); toJob(job) } },
                        onKeepReady = { part, to -> model.keepReady(name, part, to) { job -> navController.popIfOn(entry); toJob(job) } },
                        startPart = entry.arguments?.getString("part").orEmpty(),
                        startTo = entry.arguments?.getString("to").orEmpty(),
                        startGone = !entry.arguments?.getString("gone").isNullOrEmpty() || model.seen.look?.looksLost(name) == true,
                        choiceFailed = model.movesFailed == name,
                    )
                }
                composable("${Destination.Machines.route}/{name}/snapshots") { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    SnapshotsScreen(name, model.snapshots, model.starting, { model.readSnapshots(name) }, onRestoreAll = { model.run("restore", listOf(name), toJob) }) { part, time ->
                        model.run("restore", listOf(name), time, part, toJob)
                    }
                }
                composable(
                    "${Destination.Machines.route}/{name}/settings?section={section}",
                    arguments = listOf(androidx.navigation.navArgument("section") { defaultValue = "" }),
                ) { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    val section = entry.arguments?.getString("section").orEmpty()
                    SettingsScreen(name, model.settings, model.settingsBusy, model.saved, { model.readSettings(name, section.ifEmpty { null }) }, { changes, apply ->
                        model.saveSettings(name, changes, apply, toJob)
                    }, saves = model.settingsSaves, start = section.ifEmpty { null }, onOpen = placeWays.open)
                }
                composable("${Destination.More.route}/controllers") {
                    LaunchedEffect(Unit) { model.readInvites(); model.readStore(); model.readSshCa() }
                    ControllersScreen(
                        model.controllers, model.controllerRemoved, model.starting, { model.readControllers(); model.readInvites(); model.readStore() }, model::removeController,
                        invites = model.invites.value.orEmpty(), onWithdraw = model::withdrawInvite,
                        invitesBusy = model.invites.loading,
                        invitesProblem = model.invites.problem to model.invites.detail,
                        store = model.storeKeys,
                        onDeleteOldStore = model::deleteOldStore,
                        onRekey = { navController.navigate("${Destination.More.route}/rekey") },
                        keys = model.keys,
                        onSign = model::signSshKey,
                        onRotateKeys = { navController.navigate("${Destination.More.route}/controllers/lost") },
                        warning = model.controllerWarning,
                    )
                }
                composable("${Destination.More.route}/controllers/lost") {
                    RotateKeysScreen(
                        model.controllers, model.starting, model::readControllers, keys = model.keys, onPassword = model::changePassword,
                        onStep = { action, at, module -> model.run(action, emptyList(), at, module, toJob) },
                        onDevices = { if (usePlaces) openPlace("/devices") else navController.navigate("${Destination.More.route}/devices") },
                    ) { action, host, ring ->
                        // "Skip X": the same job with the machine named, as the page's forms
                        model.run(action, listOfNotNull(host.takeIf { it.isNotEmpty() }), "", ring, toJob)
                    }
                }
                composable("${Destination.More.route}/disks") {
                    UnlockScreen(model.disks, model.starting, model::readDisks) { action, host, ring ->
                        // a machine's own ring is named by the ring, as the page's buttons do; "for a while" by the machine
                        model.run(action, if (ring.isEmpty()) listOf(host) else emptyList(), "", ring, toJob)
                    }
                }
                composable("${Destination.More.route}/computers") {
                    val ordered = stringResource(R.string.computer_ordered)
                    val removedSaid = stringResource(R.string.desktop_removed)
                    ComputersScreen(
                        model.computers, model.computersBusy, model.computersSaid, model::readComputers,
                        { name, what -> model.orderComputer(name, what, ordered.format(name)) }, model::computerJoinCode, model.orders,
                        onDesktop = { navController.navigate("${Destination.More.route}/computers/$it") },
                        onRemove = { name -> model.removeComputer(name, removedSaid.format(name)) },
                    )
                }
                composable("${Destination.More.route}/computers/{name}") { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    val orderedSaid = stringResource(R.string.computer_ordered)
                    val removedSaid = stringResource(R.string.desktop_removed)
                    var removing by rememberSaveable { mutableStateOf(false) }
                    LaunchedEffect(name) { if (model.computers.value == null) model.readComputers() }
                    DesktopScreen(
                        name, model.desktopInstall?.takeIf { it.first == name }?.second, model.desktopWrong,
                        model.media?.takeIf { it.first == model.mediaKey(name, true) }?.second,
                        model.mediaFetch?.takeIf { it.name == model.mediaKey(name, true) },
                        model.starting,
                        onRead = { model.readDesktopInstall(name); model.readMedia(name, true) },
                        onSave = { changes, network, dhcp, ssid, password, noWifi -> model.saveDesktopInstall(name, changes, network, dhcp, ssid, password, noWifi) },
                        onMedia = { make -> model.makeMedia(name, make, toJob, desktop = true) },
                        onFetch = { model.fetchMedia(name, desktop = true) },
                        onStopFetch = model::stopMediaFetch,
                        computer = model.computers.value?.firstOrNull { it.name == name },
                        onOrder = { what -> model.orderComputer(name, what, orderedSaid.format(name)) },
                        // back to the list only once it is gone there; a refusal is said here
                        onRemove = { removing = true; model.removeComputer(name, removedSaid.format(name)) },
                        busy = model.computersBusy,
                        said = model.computersSaid?.takeIf { it.contains(name) },
                        problem = model.computers.problem,
                        detail = model.computers.detail,
                    )
                    // back only on the control node's yes (said only then); a refusal stays said here
                    LaunchedEffect(model.computersSaid) {
                        if (removing && model.computersSaid == removedSaid.format(name)) navController.popIfOn(entry)
                    }
                }
                composable("${Destination.More.route}/linked") {
                    LinkedScreen(model.linked, model.linkedBusy, model::readLinked, { navController.navigate("${Destination.More.route}/access/$it") }, model::saveLinked)
                }
                composable("${Destination.More.route}/sources") {
                    SourcesScreen(model.sources, model.sourcesBusy, model.sourcesSaid, model::readSources, model::source)
                }
                composable("${Destination.More.route}/access") {
                    AccessScreen(
                        access = model.access,
                        busy = model.accessBusy,
                        onRead = model::readAccess,
                        onWho = { navController.navigate("${Destination.More.route}/access/$it") },
                        onNew = { name, startAs -> model.changeAccess({ api -> Access.newGroup(api, name, startAs) }) },
                    )
                }
                composable("${Destination.More.route}/access/{name}") { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    // read anew: what is saved here is the whole of this group's reach, never an old copy of it
                    LaunchedEffect(Unit) { model.readAccess() }
                    val network = model.seen.network
                    WhoScreen(model.access, name, model.accessBusy, network?.exits?.get(name)?.takeIf { (network.masters.size) > 1 }.orEmpty()) { who ->
                        model.changeAccess({ api -> Access.save(api, who) }) { navController.popIfOn(entry) }
                    }
                }
                composable(
                    "${Destination.More.route}/settings?section={section}",
                    arguments = listOf(androidx.navigation.navArgument("section") { defaultValue = "" }),
                ) { entry ->
                    val section = entry.arguments?.getString("section").orEmpty()
                    SettingsScreen(null, model.settings, model.settingsBusy, model.saved, { model.readSettings(null, section.ifEmpty { null }) }, { changes, apply ->
                        model.saveSettings(null, changes, apply, toJob)
                    }, saves = model.settingsSaves, start = section.ifEmpty { null }, onDownload = placeWays.save, onOpen = placeWays.open)
                }
                composable("${Destination.More.route}/activity") {
                    // the page's Audit log by day; an older control node: its jobs and lines as before
                    if (model.noTimeline) {
                        ActivityScreen(model.activity, model::readActivity, toJob)
                    } else {
                        TimelineScreen(model.timelineOf(null), null, { model.readTimeline(it, null) }, toJob, onClose = { model.closeStore { model.lock() } }, closing = model.closing)
                    }
                }
                composable("${Destination.Machines.route}/{name}/history") { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    TimelineScreen(model.timelineOf(name), name, { model.readTimeline(it, name) }, toJob)
                }
                // a job of the control node, followed; it belongs to no tab
                composable("place?to={to}") { entry ->
                    val start = entry.arguments?.getString("to").orEmpty().takeIf { io.github.derlocke_ng.kiwi.core.Places.pathOk(it) } ?: "/"
                    // a machine's tabs (Overview, Services, Backups, Audit log) are one screen: a tab changes what is
                    // under its head, never a page opened on top (Settings is Kiwi's own screen: that one opens)
                    var path by rememberSaveable(start) { mutableStateOf(start) }
                    // a machine's install media being fetched into Downloads: how far, with Stop, above its page
                    val mediaOf = Regex("^/hosts/([a-z0-9][a-z0-9-]{0,62})/install-media$").find(path.substringBefore('?'))?.groupValues?.get(1)
                    PlaceScreen(path, model.placeShown[path], { model.readPlace(path) }, placeWays, placeSlot, onTab = { to ->
                        if (kiwiRoute(to.substringBefore('#'))?.substringBefore('?')?.endsWith("settings") == true) openPlace(to) else path = to
                    }, above = {
                        model.mediaFetch?.takeIf { mediaOf != null && it.name == model.mediaKey(mediaOf, false) }?.let { MediaFetchLine(it, model::stopMediaFetch) }
                    })
                }
                // (no argument says which: its question names a person's folders, and a route is written down for a Kiwi that ends)
                composable("backup") {
                    val look = model.backup
                    val leave = { navController.popBackStack(); model.leaveBackup() }
                    BackHandler { if (!model.backInBackup()) leave() }
                    // Kiwi was ended meanwhile, or the first look was cancelled: nothing to show
                    LaunchedEffect(look) { if (look.folders.isEmpty() && !look.asking && look.problem == null && navController.currentDestination?.route == "backup") navController.popBackStack() }
                    // before Android 10 no app may write into Downloads: the person says where
                    var chosen by remember { mutableStateOf<((android.net.Uri) -> Unit)?>(null) }
                    val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { to ->
                        val what = chosen
                        chosen = null
                        if (to != null && what != null) what(to)
                        // (Kiwi was ended while the person chose: the empty file goes again)
                        else if (to != null) runCatching { android.provider.DocumentsContract.deleteDocument(browser.contentResolver, to) }
                    }
                    model.muchOfBackup?.let { MuchDialog(it, model::muchOfBackupSaid) }
                    BackupScreen(
                        look,
                        BackupWays(
                            open = model::openBackup,
                            cancel = model::cancelBackup,
                            tick = model::tickInBackup,
                            download = { path, q, label, sized ->
                                if (android.os.Build.VERSION.SDK_INT >= 29) model.fetchFromBackup(path, q, label, sized = sized)
                                else { chosen = { to -> model.fetchFromBackup(path, q, label, to, sized) }; runCatching { saveAs.launch(label) } }
                            },
                        ),
                        placeWays, fetching = model.mediaFetch?.state == "running",
                    )
                }
                composable("job/{id}") { entry ->
                    val context = LocalContext.current
                    val jobId = entry.arguments?.getString("id").orEmpty()
                    JobScreen(
                        model.followed?.takeIf { it.id == jobId }, jobId, model::follow, model::unfollow,
                        shownLog = model.shownLog, onShow = { show -> model.showLog(jobId, show) },
                        onStop = model::stopJob,
                        // the new job in place of this one
                        onAgainById = { skip -> model.againById(jobId, skip) { id -> navController.navigate("job/$id") { navController.currentDestination?.id?.let { popUpTo(it) { inclusive = true } } } } },
                        onAgain = { action, hosts -> model.again(action, hosts) { id -> navController.navigate("job/$id") { navController.currentDestination?.id?.let { popUpTo(it) { inclusive = true } } } } },
                        onShare = { id ->
                            model.shareLog(id) { text ->
                                // the end of a long one: what a share takes has its limits
                                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(android.content.Intent.EXTRA_SUBJECT, "kiwi-$id.log")
                                    .putExtra(android.content.Intent.EXTRA_TEXT, text.takeLast(400_000))
                                runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
                            }
                        },
                    )
                }
                composable(Destination.More.route) {
                    val activity = androidx.activity.compose.LocalActivity.current
                    var noShots by remember { mutableStateOf(Screenshots.isBlocked(browser)) }
                    var moreNotes by remember { mutableStateOf(io.github.derlocke_ng.kiwi.unlock.Watcher.more(browser)) }
                    MoreScreen(
                        moreNotes = moreNotes,
                        onMoreNotes = { on -> moreNotes = on; io.github.derlocke_ng.kiwi.unlock.Watcher.setMore(browser, on) },
                        noShots = noShots,
                        onNoShots = { on ->
                            noShots = on
                            Screenshots.setBlocked(browser, on)
                            activity?.window?.let { Screenshots.block(it, on) }
                        },
                        state = session,
                        can = model::can,
                        onSetLock = model::setLock,
                        onLock = { model.lock() },
                        autoLock = model.autoLock,
                        onAutoLock = model::autoLockAfter,
                        onSetScreenLock = { setScreenLock(browser) },
                        onPeople = { navController.navigate("${Destination.More.route}/people") },
                        vpn = vpn?.seen ?: VpnSeen(),
                        onVpn = { navController.navigate("${Destination.More.route}/vpn") },
                        onAbout = { navController.navigate("${Destination.More.route}/about") },
                        onAppLog = { navController.navigate("${Destination.More.route}/log") },
                    )
                }
                composable("${Destination.More.route}/about") {
                    AboutScreen(
                        onText = { navController.navigate("${Destination.More.route}/about/$it") },
                        onLink = { runCatching { browser.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                    )
                }
                composable("${Destination.More.route}/log") {
                    AppLogScreen(model.appLog, onJob = { navController.navigate("job/$it") }, onClear = model::clearAppLog)
                }
                composable("${Destination.More.route}/about/{text}") { entry -> LicenceScreen(entry.arguments?.getString("text").orEmpty()) }
                composable("${Destination.More.route}/backups") {
                    BackupsScreen(
                        model.seen, model.starting, model::refresh,
                        onRun = { action, machine -> model.run(action, listOf(machine), toJob) },
                        onSnapshots = { navController.navigate("${Destination.Machines.route}/$it/snapshots") },
                    )
                }
                composable("${Destination.More.route}/help") {
                    HelpScreen { url -> runCatching { browser.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                }
                composable("${Destination.More.route}/recovery-key") { entry ->
                    // the recovery key goes from memory when the screen is left
                    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { model.newRecoveryClosed() } }
                    androidx.compose.runtime.LaunchedEffect(Unit) { if (model.storeKeys.value == null) model.readStore() }
                    NewRecoveryScreen(model.newRecovery, model.storeKeys, model::newRecoveryShow, model::newRecoveryTake) { navController.popIfOn(entry) }
                }
                composable("${Destination.More.route}/both-lost") { entry ->
                    // the recovery key goes from memory when the screen is left
                    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { model.bothLostClosed() } }
                    // (the store opened from here, or the wait over: looked at again)
                    LaunchedEffect(model.storeClosed) {
                        if (model.storeKeys.value == null) model.readStore()
                        while (true) { model.readReset(); kotlinx.coroutines.delay(60_000) }
                    }
                    BothLostScreen(
                        model.reset, model.bothLost,
                        BothLostWays(model::askReset, model::confirmReset, model::stopReset, model::bothLostShowKey, model::bothLostFinish) { navController.popIfOn(entry) },
                    )
                }
                composable("${Destination.More.route}/rekey") { entry ->
                    androidx.compose.runtime.LaunchedEffect(Unit) { if (model.storeKeys.value == null) model.readStore() }
                    // the recovery key goes from memory when the screen is left
                    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { model.rekeyClosed() } }
                    RekeyScreen(
                        rekey = model.rekey,
                        joinAgain = model.storeKeys.value?.joinAgain,
                        why = model.storeKeys.value?.why,
                        onShowKey = model::rekeyShowKey,
                        onRekey = model::rekeyNow,
                        onAskAgain = model::rekeyAskAgain,
                        onDone = { navController.popIfOn(entry) },
                        needsKiwiPassword = model.rekeyNeedsPassword,
                    )
                }
                composable("${Destination.More.route}/accounts") {
                    // busy also while the list is read anew: a request just accepted shows no Accept meanwhile
                    AccountsScreen(model.accounts, model.accountBusy || model.accounts.loading, model::readAccounts, model::account) {
                        navController.navigate("${Destination.More.route}/accounts/erase/$it")
                    }
                }
                composable("${Destination.More.route}/accounts/erase/{name}") { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    EraseScreen(name, model.erasePlan, model.accountBusy, { model.readErase(name) }, onRetention = { m ->
                        navController.navigate("${Destination.Machines.route}/$m/settings?section=mod%3Abackup-server")
                    }) { parts ->
                        model.erase(name, parts) { job -> navController.popIfOn(entry); toJob(job) }
                    }
                }
                composable("${Destination.More.route}/devices") {
                    DevicesScreen(
                        devices = model.devices,
                        thisPhone = vpn?.seen?.name.orEmpty(),
                        busy = model.devices.loading,
                        onRead = model::readDevices,
                        onAdd = { name, group, everything ->
                            model.addDevice(name, group, everything) { navController.navigate("${Destination.More.route}/devices/$it") }
                        },
                        onDevice = { navController.navigate("${Destination.More.route}/devices/$it") },
                        // its ⋮: the other tunnel (the device's screen shows its new config), Remove
                        onThrough = { name, toFull -> model.changeDevice(name, toFull); navController.navigate("${Destination.More.route}/devices/$name") },
                        onRemove = { name -> model.removeDevice(name) { model.readDevices() } },
                        // Kiwi Server's Devices has the desktops too
                        onDesktops = { navController.navigate("${Destination.More.route}/computers") },
                    )
                }
                composable("${Destination.More.route}/devices/{name}") { entry ->
                    val name = entry.arguments?.getString("name").orEmpty()
                    DisposableEffect(name) { onDispose { model.forgetDevice(name) } }
                    DeviceScreen(
                        name = name,
                        device = model.device,
                        thisPhone = name == vpn?.seen?.name,
                        blocks = vpn?.seen?.blocks == true,
                        onRead = { model.readDevice(name) },
                        onThrough = { everything ->
                            // this phone's own place: its new config goes to its running VPN too
                            if (vpn != null && name == vpn.seen.name) {
                                // and the page shows the new one once it is made
                                model.changeThrough(name, everything) { config, sum -> vpn.take(config, name, sum); model.readDevice(name) }
                            } else {
                                model.changeDevice(name, everything)
                            }
                        },
                        onRemove = { model.removeDevice(name) { navController.popIfOn(entry) } },
                    )
                }
                // the phone's VPN; here the control node can be asked to put the phone on it
                composable("${Destination.More.route}/vpn") {
                    if (vpn != null) {
                        LaunchedEffect(Unit) {
                            if (!vpn.seen.has && model.devices.value == null) model.readDevices()
                            if (!vpn.seen.has && model.addChoices.value == null) model.readAdd()
                            if (vpn.seen.name.isNotEmpty()) model.lookAtDevice(vpn.seen.name, vpn::removedThere, vpn::follow)
                        }
                        val known = model.devices
                        val may = model.addChoices
                        VpnPane(
                            vpn = vpn,
                            offered = model.sharedConfig,
                            scanned = model.sharedScanned,
                            onOffered = model::sharedConfigTaken,
                            adding = Adding(
                                name = session.membership.name,
                                devices = known.value?.devices.orEmpty(),
                                groups = known.value?.groups.orEmpty(),
                                // this phone manages the network: a group that opens the control page, not the network's usual one
                                defaultGroup = if (may.loading) "" else may.value?.ownGroup?.takeIf { it.isNotEmpty() } ?: known.value?.defaultGroup.orEmpty(),
                                closed = may.value?.takeIf { it.ownGroup.isNotEmpty() }?.groups.orEmpty().filterNot { it.admin }.map { it.name }.toSet(),
                                busy = known.loading || may.loading,
                                problem = known.problem,
                                detail = known.detail,
                            ),
                            ask = model::addThisPhone,
                            change = model::changeThrough,
                            home = homeOf(session.membership.url, session.membership.caPem, model.seen.network?.domain.orEmpty()),
                        )
                    }
                }
                // what the people who use the network see, on the phone of the one who runs it
                composable("${Destination.More.route}/people") {
                    LaunchedEffect(Unit) { if (model.offered.value == null) model.readRegistry() }
                    val letIn = model.offered.value?.status?.takeIf { session.membership.pin == null && it.isNotEmpty() }
                        ?.let { io.github.derlocke_ng.kiwi.core.UseCode.of(it, session.membership.caPem) }
                    NetworkScreen(session.membership.url, null, model.offered, model::readRegistry, { url, _ -> inApp.openUri(url) }, null, letIn = letIn)
                }
            }
            // the page's menu, over the screen and above the bottom bar, as the page's More opens it
            if (menuOpen) {
                MenuPanel(model.menuAreas, herePath, onClose = { menuOpen = false }, name = model.networkName) { to ->
                    menuOpen = false
                    goArea = to
                }
            }
        }
    }
    }
    open?.let { url ->
        val host = Uri.parse(url).host.orEmpty()
        // the network's names: those of its domain, and the ones outside it that the fleet or the registry names
        val outside = model.seen.network?.services.orEmpty().map { it.address.substringBefore('/').lowercase() }.toSet() +
            model.offered.value?.names.orEmpty().filterNot { it.startsWith("*.") }
        val linked = model.offered.value?.linkedCas.orEmpty()
        val names = listOfNotNull("*.$domain".takeIf { domain.isNotEmpty() }) + outside + linked.map { "*." + it.first }
        // a first machine's page before it has a name: at its address, by its own certificate
        val pinned = session.membership.pinnedAt()
        Web(
            url = url,
            title = if (host == pinned?.first) "" else host.substringBefore('.'),
            caPem = session.membership.caPem,
            names = names,
            ofNetwork = { name -> name.lowercase().let { (domain.isNotEmpty() && it.endsWith(".$domain")) || it in outside || it == pinned?.first } },
            lookup = model.lookup,
            others = linked,
            pinned = pinned,
        ) {
            open = null
            if (openingStore) {
                openingStore = false
                model.refresh()
            }
        }
    }
    }
}

/** Where a first machine is reached before its page has a name, and the certificate it was joined by; null: the page has its name. */
private fun io.github.derlocke_ng.kiwi.core.Membership.pinnedAt(): Pair<String, ByteArray>? =
    pinBytes?.let { pin -> Uri.parse(url).host?.lowercase()?.let { it to pin } }

/** One short vibration: what was waited for is there, also for who looked away. Without a vibrator, nothing. */
private fun vibrateOnce(context: android.content.Context) {
    @Suppress("DEPRECATION")
    val vibrator = context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
    runCatching { vibrator?.takeIf { it.hasVibrator() }?.vibrate(android.os.VibrationEffect.createOneShot(250, android.os.VibrationEffect.DEFAULT_AMPLITUDE)) }
}

/** Back from [entry] once what it started is done: only if the owner is still on it. */
private fun androidx.navigation.NavController.popIfOn(entry: androidx.navigation.NavBackStackEntry) {
    if (currentBackStackEntry?.id == entry.id) popBackStack()
}

/** A network by a name of it and its CA, for the VPN to know its sites by. */
private fun homeOf(url: String, caPem: String, domain: String = ""): Home? = Uri.parse(url).host?.takeIf { it.isNotEmpty() }?.let { Home(it, caPem, domain) }

/** After the app stopped by itself: what it said, to copy and pass on. */
@Composable
private fun CrashReport(text: String, onSeen: () -> Unit) {
    val context = LocalContext.current
    val label = stringResource(R.string.app_name)
    AlertDialog(
        onDismissRequest = onSeen,
        title = { Text(stringResource(R.string.crash_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.crash_what))
                SelectionContainer {
                    Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.Button(onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText(label, text))
            }) {
                Text(stringResource(R.string.copy))
            }
        },
        dismissButton = { androidx.compose.material3.OutlinedButton(onClick = onSeen) { Text(stringResource(R.string.close)) } },
    )
}

/**
 * What waits for Android's answer about the local network: one question at a time, and kept apart from the screen that
 * asked, which Android may make anew while its dialog is open (another theme, the font's size). After Kiwi's process
 * ended it is gone, and the screen that asked is there to tap again.
 */
internal object LocalNetworkAsked {
    @Volatile
    var then: (() -> Unit)? = null
}

/**
 * Runs what talks to the control node, after the phone was asked to let the app onto the local
 * network where it has to be asked (Android 17 and newer). A no does not stop it: the control
 * node may be reached another way, and if not, the problem says what to allow.
 */
@Composable
internal fun rememberOnLocalNetwork(): (then: () -> Unit) -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val then = LocalNetworkAsked.then
        LocalNetworkAsked.then = null
        then?.invoke()
    }
    return { then ->
        val allowed = Build.VERSION.SDK_INT < SessionViewModel.LOCAL_NETWORK_SINCE ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
        if (allowed) {
            then()
        } else {
            LocalNetworkAsked.then = then
            ask.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
}

/**
 * The app's one header bar: the kiwi at the top left (it opens the menu, as More does), or back on a
 * screen opened from another; the shown screen's title and line (Home · checked 01:20, quince ·
 * quince.example); its buttons at the right (search, +, ⋮). Kiwi and the network where a screen
 * says nothing.
 */
@Composable
internal fun TopBar(network: String, back: Boolean, onMenu: () -> Unit, bar: BarState = BarState(), named: String? = null) {
    val dispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(60.dp).padding(start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (back) {
                IconButton(onClick = { dispatcher?.onBackPressed() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
            } else {
                IconButton(onClick = onMenu) {
                    Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colorResource(R.color.icon_rim)), contentAlignment = Alignment.Center) {
                        androidx.compose.foundation.Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = stringResource(R.string.menu), Modifier.size(52.dp))
                    }
                }
            }
            Column(Modifier.weight(1f).padding(start = 6.dp)) {
                Text(
                    named ?: bar.shown ?: if (back) "" else stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                val line = if (bar.shown != null) bar.shownSub else if (!back) network else ""
                if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            bar.actions?.invoke(this)
        }
    }
}

/** Every area but the bar's three, from the control node's own menu where it gives it, else Kiwi's copy. */
@Composable
internal fun everyArea(areas: List<io.github.derlocke_ng.kiwi.core.AreaEntry>?): List<io.github.derlocke_ng.kiwi.core.AreaEntry> =
    (areas ?: listOf(
        io.github.derlocke_ng.kiwi.core.AreaEntry("/activity", stringResource(R.string.activity), "pulse", ""),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/devices", stringResource(R.string.devices), "phone", stringResource(R.string.area_access)),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/accounts", stringResource(R.string.accounts), "people", stringResource(R.string.area_access)),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/access", stringResource(R.string.access), "shield", stringResource(R.string.area_access)),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/federation", stringResource(R.string.linked), "link", stringResource(R.string.area_access)),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/backups", stringResource(R.string.backups), "box", stringResource(R.string.area_safety)),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/recovery", stringResource(R.string.recovery), "buoy", stringResource(R.string.area_safety)),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/unlock", stringResource(R.string.unlock_picture), "lock", stringResource(R.string.area_safety)),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/controllers", stringResource(R.string.controllers), "screen", stringResource(R.string.area_more)),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/settings", stringResource(R.string.defaults), "sliders", stringResource(R.string.area_more)),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/modules", stringResource(R.string.sources), "stack", stringResource(R.string.area_more)),
        io.github.derlocke_ng.kiwi.core.AreaEntry("/help", stringResource(R.string.help), "help", stringResource(R.string.area_more)),
    )).filter { it.to !in setOf("/", "/machines", "/services") }

/**
 * The page's menu on a phone (its More): over the screen, above the bottom bar, every area but the
 * bar's three under its group in small capitals, from the control node's own menu where it gives it
 * (else Kiwi's copy), then this phone's own. [here] is marked; a tap beside it closes it.
 */
@Composable
internal fun MenuPanel(areas: List<io.github.derlocke_ng.kiwi.core.AreaEntry>?, here: String, onClose: () -> Unit, name: io.github.derlocke_ng.kiwi.core.NetworkName? = null, onGo: (String) -> Unit) {
    val list = everyArea(areas)
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f)).clickable(interactionSource = null, indication = null, onClick = onClose)) {
        Surface(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).heightIn(max = 680.dp)
                .clickable(interactionSource = null, indication = null) {},
            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 10.dp)) {
                // as at the top of the page's sidebar
                if (name != null) Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                    Text(name.name, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if (name.node.isNotEmpty()) Text(name.node, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                // two beside each other: every area in sight at once, none below an edge nobody scrolls to
                val groups = list.map { it.group }.distinct()
                groups.forEach { group ->
                    if (group.isNotEmpty()) MenuHeading(group)
                    MenuPairs(list.filter { it.group == group }.map { a -> MenuEntry(a.title, a.icon, here == a.to || here.startsWith(a.to + "?") || here.startsWith(a.to + "/")) { onGo(a.to) } })
                }
                MenuHeading(stringResource(R.string.this_phone))
                MenuPairs(
                    listOf(
                        MenuEntry(stringResource(R.string.vpn), "phone", false) { onGo("kiwi:${Destination.More.route}/vpn") },
                        MenuEntry(stringResource(R.string.people), "grid", false) { onGo("kiwi:${Destination.More.route}/people") },
                        MenuEntry(stringResource(R.string.lock_and_notes), "lock", false) { onGo("kiwi:${Destination.More.route}") },
                        MenuEntry(stringResource(R.string.about), "help", false) { onGo("kiwi:${Destination.More.route}/about") },
                    ),
                )
            }
        }
    }
}

/** A group's word in the page's menu: small capitals, dimmed. */
@Composable
private fun MenuHeading(title: String) {
    Text(
        title.uppercase(), Modifier.padding(start = 18.dp, top = 12.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = androidx.compose.ui.unit.TextUnit(0.06f, androidx.compose.ui.unit.TextUnitType.Em),
    )
}

private class MenuEntry(val title: String, val icon: String, val on: Boolean, val go: () -> Unit)

@Composable
private fun MenuPairs(entries: List<MenuEntry>) {
    entries.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth()) {
            pair.forEach { MenuRow(it.title, it.icon, it.on, Modifier.weight(1f), it.go) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** An entry of the page's menu: its line drawing and its word, the one shown marked. */
@Composable
private fun MenuRow(title: String, icon: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.padding(horizontal = 4.dp).height(46.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
            .background(if (on) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AreaIcons[icon], contentDescription = null, Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.SemiBold else null)
    }
}

/** The + menu's entry (areas.py's ADD) as the kind of the control node's Add a machine form (addflow's KINDS). */
internal fun machineKind(entry: String): String = when (entry) {
    "node" -> "home"
    "master" -> "rented"
    else -> entry
}

/** The phone's own page for a screen lock, or where its security settings are. */
private fun setScreenLock(context: android.content.Context) {
    runCatching { context.startActivity(Intent(android.app.admin.DevicePolicyManager.ACTION_SET_NEW_PASSWORD).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

/** Joining by the person's login, whichever step it is at: from the lock's "Join as controller again", or a network this phone uses. */
@Composable
private fun LoginJoinHere(model: SessionViewModel, onLocalNetwork: (() -> Unit) -> Unit, onScan: (() -> Unit)?) {
    val here = LocalContext.current
    // looked at again when the owner comes back from the phone's settings
    var screenLock by remember { mutableStateOf(model.can(Lock.ScreenLock)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        screenLock = model.can(Lock.ScreenLock)
        onPauseOrDispose { }
    }
    model.loginJoin?.let { login ->
        LoginJoinScreen(
            login, model.known?.caPem.orEmpty(), model.lookup, Build.MODEL, screenLock, { setScreenLock(here) }, onScan = onScan,
            onLogin = { name, password -> onLocalNetwork { model.loginAsk(name, password) } },
            onElsewhere = model::loginElsewhere, onRecovery = model::loginRecovery, onKey = model::loginRecoveryKey, onCancel = model::loginCancel,
        )
    }
}
