package io.github.derlocke_ng.kiwi.ui.people

import io.github.derlocke_ng.kiwi.ui.PhoneClockNote
import io.github.derlocke_ng.kiwi.ui.PullRefresh
import io.github.derlocke_ng.kiwi.ui.mayBeTheClock
import io.github.derlocke_ng.kiwi.ui.VpnCard
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.Icons
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import io.github.derlocke_ng.kiwi.core.UseCode
import io.github.derlocke_ng.kiwi.core.Visit
import io.github.derlocke_ng.kiwi.ui.Qr
import io.github.derlocke_ng.kiwi.ui.Scanner
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.GameServer
import io.github.derlocke_ng.kiwi.core.Offer
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.Registry
import io.github.derlocke_ng.kiwi.core.Running
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.Dot
import io.github.derlocke_ng.kiwi.ui.Heading
import io.github.derlocke_ng.kiwi.ui.Letter
import io.github.derlocke_ng.kiwi.ui.Page
import io.github.derlocke_ng.kiwi.ui.Title
import io.github.derlocke_ng.kiwi.ui.text
import io.github.derlocke_ng.kiwi.ui.theme.tone
import java.text.DateFormat
import java.util.Date

/*
 * The part for the people who use a network. Nothing here knows of a controller, its key or
 * the control node's API: it shows what the network's registry offers.
 */

private val Gutter = 16.dp

/** A problem in the words of someone who does not run the network. */
@StringRes
private fun Problem.textForPeople(): Int = when (this) {
    Problem.NoName, Problem.NoAnswer, Problem.BlankAddress -> R.string.problem_nothing_there
    Problem.NotTrusted -> R.string.page_not_trusted
    else -> text()
}

@Composable
private fun Trouble(problem: Problem?, detail: String?, modifier: Modifier = Modifier) {
    if (problem == null) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(problem.textForPeople()), color = MaterialTheme.colorScheme.error)
        if (detail != null) {
            io.github.derlocke_ng.kiwi.ui.Detail(problem, detail)
        }
        if (problem.mayBeTheClock()) PhoneClockNote()
    }
}

/**
 * Neither in a network nor using one. Whoever was handed a QR code scans it, and Kiwi knows what it is for ([ScanAny]);
 * the ways without one stand under it.
 */
@Composable
fun StartScreen(onUse: () -> Unit, onRun: () -> Unit, onVpn: () -> Unit = {}, onStart: () -> Unit = {}, vpnOn: Boolean = false, onScan: () -> Unit = {}, problem: io.github.derlocke_ng.kiwi.core.Problem? = null, onAgain: () -> Unit = {}) {
    Page {
        // a phone that is in a network, and what it keeps of it cannot be read: said, before it looks like a new one
        if (problem != null) {
            io.github.derlocke_ng.kiwi.ui.Trouble(problem, null)
            androidx.compose.material3.OutlinedButton(onClick = onAgain) { Text(stringResource(R.string.try_again)) }
        }
        Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(88.dp).clip(CircleShape).background(androidx.compose.ui.res.colorResource(R.color.icon_rim)), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, Modifier.size(128.dp))
            }
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.start_tagline), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        Button(onClick = onScan, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_scan), contentDescription = null)
            Text(stringResource(R.string.start_scan), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
        }
        Text(stringResource(R.string.start_scan_what), Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(stringResource(R.string.start_or), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Way(Icons.Filled.Add, R.string.start_new, R.string.start_new_what, onStart)
            androidx.compose.material3.HorizontalDivider()
            Way(Icons.Filled.Build, R.string.start_run, R.string.start_run_what, onRun)
            androidx.compose.material3.HorizontalDivider()
            Way(Icons.Filled.Home, R.string.start_use, R.string.start_use_what, onUse)
            androidx.compose.material3.HorizontalDivider()
            // away from home the network is reached only over its VPN
            Way(Icons.Filled.Lock, R.string.vpn, if (vpnOn) R.string.vpn_on else R.string.start_vpn_what, onVpn)
        }
    }
}

@Composable
private fun Way(icon: ImageVector, @StringRes title: Int, @StringRes what: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(what), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The camera for any code of a Kiwi network; one that is none, or an invite too old, is said and the next looked for. */
@Composable
fun ScanAny(onCancel: () -> Unit, onFound: (io.github.derlocke_ng.kiwi.core.Scanned) -> Unit) {
    var allowed by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> if (yes) allowed = true else onCancel() }
    androidx.compose.runtime.LaunchedEffect(Unit) { camera.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = onCancel)
    if (!allowed) return
    var said by remember { mutableStateOf<Int?>(null) }
    var done by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Scanner(
            onText = { text ->
                if (!done) when (val s = io.github.derlocke_ng.kiwi.core.Scanned.of(text)) {
                    null -> said = R.string.scan_unknown
                    is io.github.derlocke_ng.kiwi.core.Scanned.No -> said = s.problem.text()
                    else -> { done = true; onFound(s) }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.5f)).safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(said ?: R.string.scan_any_how), color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Button(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
    }
}

/**
 * Find a network: by its QR code, which names its CA, or by a name of it. With a name alone anyone on the way could
 * answer: [found] is then shown by its CA's code, to compare, and [onSame] says whether it is the one.
 */
@Composable
fun FindScreen(
    state: Session.Out,
    onFind: (name: String) -> Unit,
    around: Shown<List<String>> = Shown(),
    onLook: () -> Unit = {},
    found: Visit? = null,
    onSame: (Boolean) -> Unit = {},
) {
    var name by rememberSaveable { mutableStateOf("") }
    var scanning by rememberSaveable { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed -> scanning = allowed }
    if (scanning) {
        BackHandler { scanning = false }
        Box(Modifier.fillMaxSize()) {
            Scanner(
                onText = { text -> if (scanning && UseCode.parse(text) != null) { scanning = false; onFind(text) } },
                modifier = Modifier.fillMaxSize(),
            )
            Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.find_scan_how), color = Color.White)
                Button(onClick = { scanning = false }) { Text(stringResource(R.string.cancel)) }
            }
        }
        return
    }
    if (found != null) {
        BackHandler { onSame(false) }
        CompareNetwork(found, onSame)
        return
    }
    Page {
        Text(stringResource(R.string.start_use), style = MaterialTheme.typography.headlineLarge)
        Text(stringResource(R.string.find_scan_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = { camera.launch(Manifest.permission.CAMERA) }, enabled = !state.busy) { Text(stringResource(R.string.first_scan)) }
        Text(stringResource(R.string.find_or), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Text(stringResource(R.string.find_how), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.find_name)) },
            enabled = !state.busy,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { if (name.isNotBlank()) onFind(name) }),
        )
        Trouble(state.problem, state.detail)
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        OutlinedButton(onClick = { onFind(name) }, enabled = !state.busy && name.isNotBlank()) {
            Text(stringResource(R.string.find))
        }
        // or the network's machines on this Wi-Fi are asked: each leads to its network's status page
        OutlinedButton(onClick = onLook, enabled = !state.busy && !around.loading) { Text(stringResource(R.string.look_around)) }
        if (around.loading) {
            Text(stringResource(R.string.looking_around), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Trouble(around.problem, around.detail)
        around.value?.let { found ->
            if (found.isEmpty()) Text(stringResource(R.string.around_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            found.forEach { at ->
                val host = at.removePrefix("https://")
                Card(onClick = { onFind(host) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(host, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.around_use), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** For someone who wants to use the network: its QR code to scan in Kiwi, and the code to compare. */
@Composable
private fun LetIn(code: UseCode, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.let_in), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.let_in_what), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
            Qr(code.text)
            Text(stringResource(R.string.let_in_how), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
            code.lines.forEach { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleLarge) }
        }
    }
}

/** The network found, by its CA's code as the control page shows it: the same, or not. */
@Composable
private fun CompareNetwork(found: Visit, onSame: (Boolean) -> Unit) {
    Page {
        Text(stringResource(R.string.compare_network), style = MaterialTheme.typography.headlineLarge)
        Text(found.url.removePrefix("https://"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // eight groups of four, two in a line, as the control page writes it
                UseCode.linesOf(found.caMark).forEach { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleLarge) }
            }
        }
        Text(stringResource(R.string.compare_network_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onSame(true) }) { Text(stringResource(R.string.first_same)) }
            OutlinedButton(onClick = { onSame(false) }) { Text(stringResource(R.string.first_not_same)) }
        }
    }
}

/**
 * What the network offers: how it is in one card, its services, its game servers, and the way
 * to an account. [caMark] and [onLeave] are for a phone that uses the network; one that joined
 * its fleet has neither, and [letIn] instead: the network's code, for someone who wants to use it. Only a controller
 * has it to show: its CA was checked by its own invite.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkScreen(
    at: String,
    caMark: String?,
    offered: Shown<Registry>,
    onRefresh: () -> Unit,
    onOpen: (url: String, title: String) -> Unit,
    onLeave: (() -> Unit)?,
    onVpn: (() -> Unit)? = null,
    letIn: UseCode? = null,
    /** To manage the network from this phone, by its person's login; asked only where the registry names the control page. */
    onManage: (() -> Unit)? = null,
    vpnOn: Boolean = false,
) {
    val registry = offered.value
    var leaving by rememberSaveable { mutableStateOf(false) }
    val account = stringResource(R.string.account)
    val status = stringResource(R.string.status_page)
    val gamePage = stringResource(R.string.game_page)
    Surface(Modifier.fillMaxSize()) {
        PullRefresh(loading = offered.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item { Column(Modifier.padding(horizontal = Gutter)) { Title(if (io.github.derlocke_ng.kiwi.ui.LocalBar.current.there) stringResource(R.string.people) else registry?.network ?: at.removePrefix("https://")) } }
                item { Trouble(offered.problem, offered.detail, Modifier.padding(horizontal = Gutter, vertical = 8.dp)) }
                if (registry != null) {
                    item { Summary(registry) }
                    if (registry.join.isNotEmpty() || registry.status.isNotEmpty()) {
                        item {
                            Row(Modifier.padding(horizontal = Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (registry.join.isNotEmpty()) Button(onClick = { onOpen(registry.join, account) }) { Text(account) }
                                if (registry.status.isNotEmpty()) OutlinedButton(onClick = { onOpen(registry.status, status) }) { Text(status) }
                            }
                        }
                    }
                    if (registry.services.isNotEmpty()) {
                        item { Heading(R.string.nav_services) }
                        // by place: two services may share an address, and a key twice crashes the list
                        itemsIndexed(registry.services, key = { i, o -> "offer $i ${o.url}" }) { _, offer ->
                            // the service's own app where it is on the phone, else its page
                            val app = rememberApp(offer.android)
                            OfferCard(offer, app != null, Modifier.padding(horizontal = Gutter, vertical = 4.dp), registry.services.count { it.label == offer.label } > 1) {
                                if (app == null || !app()) onOpen(offer.url, offer.label)
                            }
                        }
                    }
                    // what linked networks share: under each one's name
                    registry.linked.forEachIndexed { li, l ->
                        if (l.services.isEmpty()) return@forEachIndexed
                        item(key = "linked $li") {
                            Text(
                                stringResource(R.string.shared_by, l.network),
                                Modifier.padding(start = Gutter, end = Gutter, top = 16.dp, bottom = 4.dp),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        itemsIndexed(l.services, key = { i, o -> "linked $li $i ${o.url}" }) { _, offer ->
                            val app = rememberApp(offer.android)
                            OfferCard(offer, app != null, Modifier.padding(horizontal = Gutter, vertical = 4.dp), l.services.count { it.label == offer.label } > 1) {
                                if (app == null || !app()) onOpen(offer.url, offer.label)
                            }
                        }
                    }
                    if (registry.games.isNotEmpty()) {
                        item { Heading(R.string.games) }
                        itemsIndexed(registry.games, key = { i, g -> "game $i ${g.name}" }) { _, game ->
                            GameCard(game, Modifier.padding(horizontal = Gutter, vertical = 4.dp))
                        }
                        if (registry.play.isNotEmpty()) {
                            item {
                                OutlinedButton(onClick = { onOpen(registry.play, gamePage) }, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp)) {
                                    Text(gamePage)
                                }
                            }
                        }
                    }
                }
                if (letIn != null) item { LetIn(letIn, Modifier.padding(horizontal = Gutter).padding(top = 24.dp)) }
                if (caMark != null && onLeave != null) {
                    item {
                        Column(Modifier.padding(horizontal = Gutter).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            val manage = onManage?.takeIf { registry?.controlPage?.isNotEmpty() == true }
                            if (onVpn != null || manage != null) Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                                if (onVpn != null) Way(Icons.Filled.Lock, R.string.vpn, if (vpnOn) R.string.vpn_on else R.string.start_vpn_what, onVpn)
                                if (onVpn != null && manage != null) androidx.compose.material3.HorizontalDivider()
                                if (manage != null) Way(Icons.Filled.Build, R.string.manage_network, R.string.manage_network_what, manage)
                            }
                            OutlinedButton(onClick = { leaving = true }) { Text(stringResource(R.string.leave)) }
                            // to compare with the control page's, in groups as it stands there
                            Text(
                                text = at.removePrefix("https://") + "\n" + stringResource(R.string.network_ca, caMark.uppercase().chunked(4).joinToString(" ")),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
    if (leaving && onLeave != null) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.leave_title)) },
            text = { Text(stringResource(R.string.leave_what)) },
            confirmButton = { androidx.compose.material3.Button(colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.error, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onError), onClick = { leaving = false; onLeave() }) { Text(stringResource(R.string.leave)) } },
            dismissButton = { androidx.compose.material3.OutlinedButton(onClick = { leaving = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** How the network's services are, in one card: green when all work, amber when some do not. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Summary(registry: Registry) {
    val all = registry.services.size
    val failing = registry.services.count { !it.ok }
    val tone = (if (all == 0) State.Unknown else if (failing > 0) State.Warn else State.Ok).tone()
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.onContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = when {
                    all == 0 -> stringResource(R.string.offers_none)
                    failing > 0 -> pluralStringResource(R.plurals.offers_some_fail, all, failing, all)
                    else -> pluralStringResource(R.plurals.offers_all_work, all, all)
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            registry.checked?.let { at ->
                Text(
                    text = stringResource(R.string.asked_at, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(at * 1000))),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** [twice]: another service here has the same name (a Pastebin on two machines), so its address tells them apart. */
@Composable
private fun OfferCard(offer: Offer, hasApp: Boolean, modifier: Modifier = Modifier, twice: Boolean = false, onClick: () -> Unit) {
    val state = if (!offer.checked) State.Unknown else if (offer.ok) State.Ok else State.Bad
    Card(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Letter(offer.label, state.tone(), 48.dp)
            Column(Modifier.weight(1f)) {
                Text(offer.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = offer.about.ifEmpty { offer.host },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (twice && offer.about.isNotEmpty()) Text(offer.host, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                if (hasApp) Text(stringResource(R.string.in_its_app), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!offer.checked) {
                    Text(stringResource(R.string.not_checked_here), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                } else if (!offer.ok) {
                    Text(stringResource(R.string.works_not), color = state.tone().color, style = MaterialTheme.typography.labelMedium)
                }
                val locale = LocalLocale.current.platformLocale
                offer.uptime?.let {
                    Text(
                        text = stringResource(R.string.uptime, String.format(locale, if (it >= 99.95) "%.0f" else "%.1f", it)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

/**
 * The way to open a service's own Android app, where it is on this phone: null where it is not
 * (or the registry names none). The call says whether the app opened.
 */
@Composable
private fun rememberApp(pkg: String): (() -> Boolean)? {
    val context = LocalContext.current
    if (pkg.isEmpty()) return null
    val open = remember(pkg) { runCatching { context.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() } ?: return null
    return { runCatching { context.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
}

/** A game server: a tap copies the address a player types into the game. */
@Composable
private fun GameCard(game: GameServer, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val (state, label) = when (game.state) {
        Running.Yes -> State.Ok to R.string.game_running
        Running.Asleep -> State.Ok to R.string.game_asleep
        Running.Stopped -> State.Bad to R.string.game_stopped
        Running.Unknown -> State.Unknown to R.string.game_unknown
    }
    Card(
        onClick = { context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(game.name, game.address)) },
        enabled = game.address.isNotEmpty(),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (game.title.isEmpty()) game.name else game.title + " · " + game.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
            )
            if (game.address.isNotEmpty()) Text(game.address, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Dot(state)
                Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
