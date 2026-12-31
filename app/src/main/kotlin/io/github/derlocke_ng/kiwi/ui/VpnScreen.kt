package io.github.derlocke_ng.kiwi.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import io.github.derlocke_ng.kiwi.ui.theme.tone
import io.github.derlocke_ng.kiwi.core.State
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Icon
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.Home
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.Through
import io.github.derlocke_ng.kiwi.core.Where
import io.github.derlocke_ng.kiwi.core.Wire
import io.github.derlocke_ng.kiwi.core.isDeviceName
import io.github.derlocke_ng.kiwi.vpn.KiwiVpn
import io.github.derlocke_ng.kiwi.vpn.VpnSeen
import java.text.DateFormat
import java.util.Date

/**
 * What the control node offers for putting this phone on the VPN: only where the phone is a
 * controller and logged in. Without it a config comes from a device's QR code.
 */
data class Adding(
    val name: String,
    /** The devices the control node has already: a name among them is a place to take over. */
    val devices: List<String> = emptyList(),
    val groups: List<String> = emptyList(),
    val defaultGroup: String = "",
    /** The groups that do not open the control page: in one, this phone could not manage the network over the VPN. */
    val closed: Set<String> = emptySet(),
    val busy: Boolean = false,
    val problem: Problem? = null,
    val detail: String? = null,
)

/**
 * The phone's VPN with what the phone itself has to be asked: whether the app may be its VPN,
 * and the camera for a QR code. Where there is a control node to ask ([adding]), [ask] has it
 * make this phone's place and [change] has it change what goes through the VPN; each hands
 * the config it got on.
 */
@Composable
fun VpnPane(
    vpn: KiwiVpn,
    adding: Adding? = null,
    ask: (name: String, group: String, everything: Boolean, then: (config: String, sum: String) -> Unit) -> Unit = { _, _, _, _ -> },
    change: (name: String, everything: Boolean, then: (config: String, sum: String) -> Unit) -> Unit = { _, _, _ -> },
    home: Home? = null,
    offered: String? = null,
    /** Read by Kiwi's own camera a moment ago, not handed over by another app. */
    scanned: Boolean = false,
    onOffered: () -> Unit = {},
    /** This phone manages the network, and Kiwi is locked: what is changed at the control node waits for that. */
    locked: Boolean = false,
    /** And nobody opened it: no names or addresses of the network are shown either. */
    shut: Boolean = false,
) {
    val context = LocalContext.current
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { answer ->
        if (answer.resultCode == Activity.RESULT_OK) vpn.switch(true) else vpn.declined()
    }
    // what finishes after the pane is gone (a device made, a config taken) asks nothing any more:
    // the owner switches it on here the next time
    var here by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { here = false } }
    val switchOn = {
        val question = vpn.consent()
        if (question == null) vpn.switch(true) else if (here) allow.launch(question)
    }
    // on by itself: the phone is asked for a note to show (the service that watches says so), then whether the app may be its VPN
    val allowByItself = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { answer ->
        if (answer.resultCode == Activity.RESULT_OK) vpn.byItself(home) else vpn.declined()
    }
    val byItself = {
        val question = vpn.consent()
        if (question == null) vpn.byItself(home) else if (here) allowByItself.launch(question)
    }
    val notes = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { byItself() }
    val onLocalNetwork = rememberOnLocalNetwork()
    var scanning by rememberSaveable { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed -> scanning = allowed }
    // a config shared into Kiwi comes from any app: shown, and taken only when the owner says so;
    // one without a key of its own is refused (only the control node's configs for this phone are so)
    var sharedOffer by remember { mutableStateOf<Pair<String, Wire>?>(null) }
    // while Kiwi is locked the VPN there is goes on and off, and nobody replaces it or takes it away (the owner, 28 Dec 2026)
    // (one that cannot be read at this moment is there too)
    val fixed = locked && (vpn.seen.has || vpn.seen.unread)
    LaunchedEffect(offered) {
        val config = offered ?: return@LaunchedEffect
        // (it waits for Kiwi to be unlocked)
        if (fixed) return@LaunchedEffect
        onOffered()
        val wire = runCatching { Wire.parse(config) }.getOrNull() ?: return@LaunchedEffect
        if (wire.privateKey.isNotBlank()) sharedOffer = config to wire
    }
    sharedOffer?.let { (config, wire) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { sharedOffer = null },
            title = { Text(stringResource(R.string.vpn_shared_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (scanned) R.string.vpn_scanned_what else R.string.vpn_shared_what, wire.peers.joinToString(", ") { it.endpoint }))
                    Text(stringResource(if (wire.through == Through.Everything) R.string.vpn_everything else R.string.vpn_network))
                    if (vpn.seen.has) Text(stringResource(R.string.vpn_shared_replaces), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    sharedOffer = null
                    vpn.take(config, "") { taken -> if (taken) switchOn() }
                }) { Text(stringResource(R.string.vpn_shared_use)) }
            },
            dismissButton = { androidx.compose.material3.OutlinedButton(onClick = { sharedOffer = null }) { Text(stringResource(R.string.not_now)) } },
        )
    }
    if (scanning) {
        BackHandler { scanning = false }
        Box(Modifier.fillMaxSize()) {
            // anything that is no config is looked past
            Scanner(
                onText = { text ->
                    if (scanning && runCatching { Wire.parse(text) }.isSuccess) {
                        scanning = false
                        vpn.take(text, "") { taken -> if (taken) switchOn() }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Column(
                Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.vpn_scan_how), color = Color.White)
                Button(onClick = { scanning = false }) { Text(stringResource(R.string.cancel)) }
            }
        }
        return
    }
    // back from the phone's settings: whether it blocks may have changed there
    androidx.lifecycle.compose.LifecycleResumeEffect(vpn) {
        vpn.lookAgain()
        onPauseOrDispose { }
    }
    VpnScreen(
        seen = vpn.seen,
        adding = adding,
        onSwitch = { on -> if (on) switchOn() else vpn.switch(false) },
        onThrough = { through -> change(vpn.seen.name, through == Through.Everything) { config, sum -> vpn.take(config, vpn.seen.name, sum) } },
        onAdd = { name, group, through ->
            ask(name, group, through == Through.Everything) { config, sum -> vpn.take(config, name, sum) { taken -> if (taken) switchOn() } }
        },
        onScan = { camera.launch(Manifest.permission.CAMERA) },
        onForget = vpn::forget,
        // always-on and blocking are the phone's own settings
        mayBeByItself = home != null,
        onByItself = { on ->
            val asks = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            // its sites are looked for on the Wi-Fi itself, which Android 17 asks the owner about
            if (!on) vpn.byItself(null) else onLocalNetwork { if (asks) notes.launch(Manifest.permission.POST_NOTIFICATIONS) else byItself() }
        },
        onPhoneSettings = { runCatching { context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
        onAutoAgain = vpn::inSight,
        locked = locked,
        shut = shut,
    )
}

/** The phone's VPN: on or off, what goes through it, its masters; or the ways to get a place on it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VpnScreen(
    seen: VpnSeen,
    adding: Adding?,
    onSwitch: (Boolean) -> Unit,
    onThrough: (Through) -> Unit,
    onAdd: (name: String, group: String, through: Through) -> Unit,
    onScan: () -> Unit,
    onForget: () -> Unit,
    onPhoneSettings: () -> Unit = {},
    mayBeByItself: Boolean = false,
    onByItself: (Boolean) -> Unit = {},
    onAutoAgain: () -> Unit = {},
    locked: Boolean = false,
    shut: Boolean = false,
) {
    var forgetting by rememberSaveable { mutableStateOf(false) }
    // off by hand on a phone that blocks everything without a VPN: asked first
    var offing by rememberSaveable { mutableStateOf(false) }
    if (offing) {
        ConfirmAction(R.string.vpn_off_blocks_ask, onYes = { offing = false; onSwitch(false) }, onNo = { offing = false })
    }
    // a split tunnel on such a phone: Android blocks all that goes beside the VPN, the Internet with it
    var splitting by rememberSaveable { mutableStateOf(false) }
    if (splitting) {
        ConfirmAction(R.string.vpn_split_blocks_ask, onYes = { splitting = false; onThrough(Through.Network) }, onNo = { splitting = false })
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) { Title(stringResource(R.string.vpn)) }
        if (!seen.has) {
            var name by rememberSaveable { mutableStateOf(adding?.name.orEmpty()) }
            var group by rememberSaveable(adding?.defaultGroup) { mutableStateOf(adding?.defaultGroup.orEmpty()) }
            var through by rememberSaveable { mutableStateOf(Through.Network) }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.vpn_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (adding != null) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.vpn_name)) },
                        isError = !isDeviceName(name),
                        enabled = !adding.busy,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                    )
                    // a device by that name is on the VPN already: its place is taken over as it is
                    val there = name in adding.devices
                    if (there) {
                        Text(stringResource(R.string.vpn_there, name), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        if (adding.groups.size > 1) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                adding.groups.forEach { g ->
                                    FilterChip(selected = g == group, onClick = { group = g }, label = { Text(g) }, enabled = !adding.busy)
                                }
                            }
                        }
                        if (group in adding.closed) Text(stringResource(R.string.vpn_group_closed), color = MaterialTheme.colorScheme.error)
                        Column {
                            for (way in Through.entries) {
                                ThroughRow(way, selected = through == way, enabled = !adding.busy && through != way) { through = way }
                            }
                        }
                    }
                    Trouble(adding.problem, adding.detail)
                    if (adding.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Button(onClick = { onAdd(name, group, through) }, enabled = !adding.busy && !seen.busy && isDeviceName(name)) {
                        Text(stringResource(if (there) R.string.vpn_take_over else R.string.vpn_add))
                    }
                }
                Trouble(seen.problem, seen.detail)
                // one is kept that stays closed: the way out, where it never opens again
                if (seen.unread) OutlinedButton(onClick = { forgetting = true }, enabled = !locked && !seen.busy) { Text(stringResource(R.string.vpn_forget)) }
                OutlinedButton(onClick = onScan, enabled = adding?.busy != true && !seen.busy && !(locked && seen.unread)) { Text(stringResource(R.string.vpn_scan)) }
            }
        } else {
            val where = when (seen.where.takeIf { seen.auto }) {
                Where.Site -> stringResource(if (seen.held) R.string.where_site_held else R.string.where_site)
                Where.Mobile -> stringResource(R.string.where_mobile)
                Where.Elsewhere -> stringResource(R.string.where_elsewhere)
                Where.Nowhere -> stringResource(R.string.where_nowhere)
                null -> ""
            }
            VpnHead(seen, where, names = !shut, onAgain = if (locked) ({}) else onForget) { on -> if (!on && seen.blocks) offing = true else onSwitch(on) }
            // on, and everything through it: what the owner set the phone to is as it should be, and no warning
            if (seen.blocks && seen.on && seen.through == Through.Everything) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.vpn_tight)) },
                    supportingContent = { Text(stringResource(R.string.vpn_tight_what)) },
                    trailingContent = { Icon(AreaIcons["out"], contentDescription = null) },
                    modifier = Modifier.clickable(onClick = onPhoneSettings),
                )
            } else if (seen.blocks) {
                val warn = State.Warn.tone()
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = warn.container, contentColor = warn.onContainer),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.vpn_blocks), fontWeight = FontWeight.SemiBold)
                        Text(stringResource(if (seen.through == Through.Network) R.string.vpn_blocks_split else R.string.vpn_blocks_what))
                        OutlinedButton(onClick = onPhoneSettings) { Text(stringResource(R.string.vpn_phone_settings)) }
                    }
                }
            }
            ListItem(
                modifier = Modifier.turns(seen.auto, enabled = !locked && !seen.busy && (mayBeByItself || seen.auto), onChange = onByItself),
                headlineContent = { Text(stringResource(R.string.vpn_auto)) },
                supportingContent = { Text(stringResource(if (mayBeByItself || seen.auto) if (seen.hasHome) R.string.vpn_auto_what_home else R.string.vpn_auto_what else R.string.vpn_auto_needs)) },
                trailingContent = { Switch(checked = seen.auto, onCheckedChange = null, enabled = !locked && !seen.busy && (mayBeByItself || seen.auto)) },
            )
            // the phone did not let it start: nothing watches where the phone is, so it is said, with a way to start it
            if (seen.autoRefused) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.vpn_auto_refused), Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    FilledTonalButton(onClick = onAutoAgain) { Text(stringResource(R.string.try_again)) }
                }
            }
            if (seen.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Trouble(seen.problem, seen.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

            Heading(R.string.vpn_through)
            // it is the device's setting on the control node: changed there, by this phone where it may ask
            val mayAsk = adding != null && seen.name.isNotEmpty()
            for (way in Through.entries) {
                ThroughRow(way, selected = seen.through == way, enabled = mayAsk && !seen.busy && !adding.busy && seen.through != way) {
                    if (way == Through.Network && seen.blocks) splitting = true else onThrough(way)
                }
            }
            // full tunnel, and the phone lets everything past it while it restarts: only Android can hold that back
            if (seen.on && seen.through == Through.Everything && !seen.blocks) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.vpn_past)) },
                    supportingContent = { Text(stringResource(R.string.vpn_past_what)) },
                    trailingContent = { Icon(AreaIcons["out"], contentDescription = null) },
                    modifier = Modifier.clickable(onClick = onPhoneSettings),
                )
            }
            if (!mayAsk) {
                Text(
                    // (a place Kiwi made itself has no code: its key is on this phone alone)
                    text = stringResource(if (locked && seen.name.isNotEmpty()) R.string.vpn_through_unlock else R.string.vpn_through_where),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                if (adding.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Trouble(adding.problem, adding.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }

            // no master heard of: a clock that is off may be why (a problem above says it there)
            val answered = seen.masters.any { m -> m.heard?.let { System.currentTimeMillis() - it < Wire.STALE_MS } == true }
            val clock = seen.on && seen.atHome == null && !answered && seen.problem?.mayBeTheClock() != true
            // (whose network this is, and where, is nobody's business who only holds the phone)
            if (shut) {
                if (clock) PhoneClockNote(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            } else {
                seen.atHome?.let { node ->
                    Heading(R.string.vpn_home)
                    // (where the Internet leaves is the node's own way out, often a master: not said here)
                    ListItem(headlineContent = { Text(node.called) }, supportingContent = { Text(stringResource(R.string.vpn_answers)) })
                }
                Heading(R.string.masters)
                if (clock) PhoneClockNote(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                seen.masters.forEachIndexed { i, master ->
                    val fresh = master.heard?.let { System.currentTimeMillis() - it < Wire.STALE_MS } == true
                    val heard = when {
                        !seen.on -> stringResource(R.string.vpn_off)
                        seen.atHome != null -> stringResource(R.string.vpn_rests)
                        seen.quiet -> stringResource(R.string.vpn_does_not_answer)
                        fresh -> stringResource(R.string.vpn_answers)
                        master.heard != null -> stringResource(R.string.vpn_silent_since, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(master.heard)))
                        else -> stringResource(R.string.vpn_not_heard)
                    }
                    val exit = seen.through == Through.Everything && i == seen.exit && seen.atHome == null
                    ListItem(
                        headlineContent = { Text(master.called) },
                        supportingContent = { Text(if (exit) heard + " · " + stringResource(R.string.vpn_exit) else heard) },
                    )
                }
                Heading(R.string.vpn_phone)
                Text(
                    (listOf(seen.name) + seen.addresses).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
            }
            ListItem(
                headlineContent = { Text(stringResource(R.string.vpn_phone_settings)) },
                supportingContent = { Text(stringResource(R.string.vpn_phone_what)) },
                modifier = Modifier.clickable(onClick = onPhoneSettings),
            )
            if (locked) {
                Text(stringResource(R.string.vpn_locked), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                OutlinedButton(onClick = { forgetting = true }, enabled = !seen.busy, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.vpn_forget))
                }
            }
        }
    }
    if (forgetting) {
        AlertDialog(
            onDismissRequest = { forgetting = false },
            title = { Text(stringResource(R.string.vpn_forget_title)) },
            text = { Text(if (seen.name.isEmpty()) stringResource(R.string.vpn_forget_what) else stringResource(R.string.vpn_forget_what_named, seen.name)) },
            confirmButton = { androidx.compose.material3.Button(colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.error, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onError), onClick = { forgetting = false; onForget() }) { Text(stringResource(R.string.remove)) } },
            dismissButton = { androidx.compose.material3.OutlinedButton(onClick = { forgetting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** How the phone's VPN stands, in one word. */
internal enum class Stands { Off, Connecting, Silent, Connected }

/** [waited]: how long it has been on, as this screen saw it. A master that shook hands lately is an answer. */
internal fun stands(seen: VpnSeen, now: Long, waited: Long): Stands = when {
    !seen.on -> Stands.Off
    seen.atHome != null -> Stands.Connected
    seen.quiet -> Stands.Silent
    seen.masters.any { m -> m.heard?.let { now - it < Wire.STALE_MS } == true } -> Stands.Connected
    seen.busy || waited < CONNECTS_MS -> Stands.Connecting
    else -> Stands.Silent
}

/** Every master silent for so long: the page says that the phone may have been removed. */
private const val SILENT_LONG_MS = 90_000L

/** So long a tunnel may take to its first answer before nobody is said to answer. */
private const val CONNECTS_MS = 20_000L

/**
 * What whoever opens this page wants to know, at a glance: connected or not, and what goes through it. It began as a
 * list of settings with a handshake's time in it.
 */
@Composable
private fun VpnHead(seen: VpnSeen, where: String, names: Boolean, onAgain: () -> Unit, onSwitch: (Boolean) -> Unit) {
    // looked at again by itself: an answer grows old without anything else changing
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    // a new tunnel (split or full chosen) has heard of nobody yet: it connects anew, and nobody has failed to answer
    val began = remember(seen.on, seen.through, seen.masters.none { it.heard != null }) { System.currentTimeMillis() }
    LaunchedEffect(seen.on) { while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(2_000) } }
    val stands = stands(seen, now, now - began)
    val silentFrom = remember(stands == Stands.Silent) { System.currentTimeMillis() }
    // the control node said so; the tunnel shows it, too
    val removed = seen.removed && (stands == Stands.Silent || stands == Stands.Connecting)
    val tone = when (stands) {
        Stands.Connected -> State.Ok.tone()
        Stands.Silent -> State.Warn.tone()
        else -> State.Unknown.tone()
    }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape).background(tone.container), contentAlignment = Alignment.Center) {
                Icon(androidx.compose.material.icons.Icons.Filled.Lock, contentDescription = null, tint = tone.onContainer)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(
                        if (removed) R.string.vpn_removed else when (stands) {
                            Stands.Off -> R.string.vpn_disconnected
                            Stands.Connecting -> R.string.vpn_connecting
                            Stands.Silent -> R.string.vpn_silent
                            Stands.Connected -> R.string.vpn_connected
                        },
                    ),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                )
                val master = (seen.atHome ?: seen.masters.getOrNull(seen.exit))?.called.orEmpty()
                Text(
                    when {
                        stands == Stands.Off && seen.auto && seen.where == Where.Site -> stringResource(R.string.vpn_sub_site)
                        stands == Stands.Off -> stringResource(R.string.vpn_sub_off)
                        removed -> stringResource(R.string.vpn_sub_removed)
                        // long enough for a master that restarts: the phone itself may be the reason
                        stands == Stands.Silent && now - silentFrom > SILENT_LONG_MS -> stringResource(R.string.vpn_sub_silent_long)
                        // tried on the emulator: the Internet by address goes on beside a split tunnel, its names are the masters'
                        stands == Stands.Silent -> stringResource(if (seen.through == Through.Network) R.string.vpn_sub_silent_split else R.string.vpn_sub_silent)
                        stands == Stands.Connecting -> stringResource(R.string.vpn_sub_connecting)
                        !names -> stringResource(if (seen.through == Through.Everything) R.string.vpn_sub_full_shut else R.string.vpn_sub_split)
                        seen.through == Through.Everything && master.isNotEmpty() -> stringResource(R.string.vpn_sub_full, master)
                        seen.atHome != null -> stringResource(R.string.vpn_sub_home, master)
                        else -> stringResource(R.string.vpn_sub_split)
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (where.isNotEmpty()) Text(where, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                // its config opens nothing any more: off the phone with it, and the ways onto the VPN are shown
                if (removed) Button(onClick = onAgain, enabled = !seen.busy, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.vpn_add_again)) }
            }
            // by itself, it is not switched by hand: a greyed switch that is on looked like one that is off
            if (!seen.auto) Switch(checked = seen.on, onCheckedChange = onSwitch, enabled = !seen.busy)
        }
    }
}

/** One of the two things that can go through the VPN, to choose. */
@Composable
internal fun ThroughRow(way: Through, selected: Boolean, enabled: Boolean, onChoose: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(if (way == Through.Network) R.string.vpn_network else R.string.vpn_everything)) },
        supportingContent = { Text(stringResource(if (way == Through.Network) R.string.vpn_network_what else R.string.vpn_everything_what)) },
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        modifier = Modifier.clickable(enabled = enabled, onClick = onChoose),
    )
}
