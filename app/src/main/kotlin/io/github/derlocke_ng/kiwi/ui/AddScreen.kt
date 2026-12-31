package io.github.derlocke_ng.kiwi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.AddChoices
import io.github.derlocke_ng.kiwi.SessionViewModel
import io.github.derlocke_ng.kiwi.core.Added
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.isDeviceName

/**
 * One Add, as the control page's (kiwi-server 563): what it is first (Smartphone, PC or laptop;
 * a PC's way), then its name, its group (with what that group may reach) and whether it is a
 * controller; what comes back is shown once.
 */
@Composable
fun AddScreen(
    choices: Shown<AddChoices>,
    added: Added?,
    busy: Boolean,
    problem: Pair<Problem, String?>?,
    startAsController: Boolean,
    onRead: () -> Unit,
    onAdd: (kind: String, name: String, group: String, manage: Boolean, everything: Boolean, person: String?) -> Unit,
    onDone: () -> Unit,
    /** Whether what was added for another phone is on the VPN yet, and asking it. */
    addedName: String = "",
    onVpn: SessionViewModel.OnVpn? = null,
    onWatch: (String) -> Unit = {},
    /** The kind tapped in the + menu (phone, pc): its step first, the others one Back away. */
    startKind: String = "",
) {
    LaunchedEffect(Unit) { onRead() }
    if (added != null) {
        // shown once: Back leaves it as Close does
        BackHandler { onDone() }
        Given(added, onDone, addedName, onVpn, onWatch)
        return
    }
    var kind by rememberSaveable { mutableStateOf(startKind) }
    var way by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = kind.isNotEmpty()) { if (way.isNotEmpty()) way = "" else kind = "" }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title(
            stringResource(
                when {
                    startAsController -> R.string.add_title_controller
                    kind == "phone" -> R.string.add_title_phone
                    kind == "pc" -> R.string.add_title_pc
                    else -> R.string.add_title
                },
            ),
        )
        Trouble(choices.problem, choices.detail)
        if (choices.loading && choices.value == null) {
            BigLoading(Modifier.padding(top = 48.dp))
            return@Column
        }
        val c = choices.value ?: return@Column
        when {
            kind.isEmpty() -> {
                Text(stringResource(R.string.add_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
                c.kinds.forEach { k -> Choice(k.title, k.text) { kind = k.kind } }
            }
            kind == "pc" && way.isEmpty() -> {
                Text(stringResource(R.string.add_how), color = MaterialTheme.colorScheme.onSurfaceVariant)
                c.pcWays.forEach { k -> Choice(k.title, k.text) { way = k.kind } }
            }
            else -> Details(c, if (kind == "pc") way else kind, startAsController, busy, problem, onAdd)
        }
    }
}

@Composable
private fun Choice(title: String, text: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        androidx.compose.foundation.layout.Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                if (text.isNotEmpty()) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * A device: its name, whose it is, whether it may manage the network (a controller, from the start: the owner, 30 Dec 2026), and its group.
 * A controller stands in a group that opens the admin pages: the switch chooses one, it is never off because of the group. The traffic is
 * asked only where it is a computer's own VPN.
 */
@Composable
private fun Details(
    c: AddChoices,
    kind: String,
    asController: Boolean,
    busy: Boolean,
    problem: Pair<Problem, String?>?,
    onAdd: (kind: String, name: String, group: String, manage: Boolean, everything: Boolean, person: String?) -> Unit,
) {
    // (one of which it is not known whether it opens them is offered too: the control node refuses it with its reason)
    val admins = c.groups.filter { it.admin || it.unknown }
    // (a managed desktop is run by the network: it manages nothing)
    val mayManage = kind != "managed" && admins.isNotEmpty()
    var manage by rememberSaveable { mutableStateOf(asController) }
    val controller = manage && mayManage
    val groups = if (controller) admins else c.groups
    var name by rememberSaveable { mutableStateOf("") }
    var chosen by rememberSaveable { mutableStateOf("") }
    val group = chosen.takeIf { n -> groups.any { it.name == n } } ?: if (controller) c.ownGroup.ifEmpty { groups.first().name } else c.defaultGroup.ifEmpty { groups.firstOrNull()?.name.orEmpty() }
    var everything by rememberSaveable { mutableStateOf(true) }
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.lowercase() },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.add_name)) },
        supportingText = { Text(stringResource(R.string.add_name_what)) },
        isError = name.isNotEmpty() && (!isDeviceName(name) || name.endsWith("-join")),
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
    )
    // whose it is, as the page's form asks: a controller's is another question than a device's
    val asked = if (controller) c.controller else c.device
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    val whose = asked?.let { f -> person?.takeIf { f.fits(it) || f.choices.isEmpty() } ?: f.default }
    if (asked != null) Whose(asked, whose.orEmpty()) { person = it }
    if (kind != "managed") {
        ListItem(
            modifier = Modifier.turns(controller, enabled = mayManage, onChange = { manage = it }),
            headlineContent = { Text(stringResource(R.string.add_controller)) },
            supportingContent = { Text(stringResource(if (mayManage) R.string.add_controller_what else R.string.add_controller_needs)) },
            trailingContent = { Switch(checked = controller, onCheckedChange = null, enabled = mayManage) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
    Text(stringResource(R.string.add_group), fontWeight = FontWeight.SemiBold)
    groups.forEach { g ->
        Row(Modifier.fillMaxWidth().clickable { chosen = g.name }, verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = g.name == group, onClick = { chosen = g.name })
            Column {
                Text(g.name)
                if (g.says.isNotEmpty()) Text(g.says, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    // a phone's traffic is Kiwi's to decide (everything); a computer's own VPN is asked
    if (kind == "vpn") {
        Text(stringResource(R.string.add_traffic), fontWeight = FontWeight.SemiBold)
        listOf(true to R.string.vpn_everything, false to R.string.vpn_network).forEach { (all, label) ->
            Row(Modifier.fillMaxWidth().clickable { everything = all }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = everything == all, onClick = { everything = all })
                Text(stringResource(label))
            }
        }
    }
    problem?.let { (p, detail) -> Trouble(p, detail) }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    Button(
        onClick = { onAdd(kind, name, group, controller, everything, whose) },
        // (asked for a controller and none can be: never a plain device in its place)
        enabled = !busy && (mayManage || !asController) && isDeviceName(name) && !name.endsWith("-join") && group.isNotEmpty() && (asked == null || asked.fits(whose.orEmpty())),
    ) { Text(stringResource(R.string.add_do)) }
}

/** Whose the new device is, in the control node's words: one of the accounts, or a name typed, those named before a tap away. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Whose(f: io.github.derlocke_ng.kiwi.core.PersonField, value: String, onChange: (String) -> Unit) {
    if (f.choices.isNotEmpty()) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) { ChoiceRow(f.label, "", f.choices, value, info = f.help, onChange = onChange) }
        return
    }
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.lowercase()) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(f.label) },
        supportingText = f.help.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
        isError = !f.fits(value),
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
    )
    if (f.suggestions.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        f.suggestions.forEach { n -> androidx.compose.material3.FilterChip(selected = n == value, onClick = { onChange(n) }, label = { Text(n) }) }
    }
}

/** What Add gave, once: the code to scan or type; kept out of screenshots. */
@Composable
internal fun Given(added: Added, onDone: () -> Unit, name: String = "", onVpn: SessionViewModel.OnVpn? = null, onWatch: (String) -> Unit = {}) {
    KeepOutOfScreenshots()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title(stringResource(R.string.add_given))
        // a master that was not told of it: it gets it with its next update, in the control node's words (kiwi-server 2.444)
        if (added.said.isNotEmpty()) Text(added.said, color = State.Warn.tone().color, fontWeight = FontWeight.SemiBold)
        when {
            added.link.isNotEmpty() -> {
                Text(stringResource(R.string.add_phone_how))
                Qr(added.link)
                OnVpnRow(name, onVpn, onWatch)
                added.until?.let { Text(stringResource(R.string.add_once_until), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            }
            added.config.isNotEmpty() -> {
                Text(stringResource(if (added.ownKey) R.string.add_own_key else R.string.add_config_how))
                if (!added.ownKey) Qr(added.config)
                // another phone's: whether it is on the VPN yet (one whose key Kiwi made here is, when Kiwi says so)
                if (!added.ownKey) OnVpnRow(name, onVpn, onWatch)
                if (added.invite.isNotEmpty()) {
                    Text(stringResource(R.string.add_invite_how), fontWeight = FontWeight.SemiBold)
                    Qr(added.invite)
                }
            }
            added.joinCode.isNotEmpty() -> {
                Text(stringResource(R.string.add_enrol_how))
                Card(Modifier.fillMaxWidth()) { Text(added.joinCode, Modifier.padding(16.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.headlineSmall) }
                if (added.invite.isNotEmpty()) {
                    Text(stringResource(R.string.add_invite_how), fontWeight = FontWeight.SemiBold)
                    Qr(added.invite)
                }
            }
        }
        OutlinedButton(onClick = onDone) { Text(stringResource(R.string.close)) }
    }
}

@Composable
internal fun Qr(text: String) {
    val code = remember(text) { qrOf(text) } ?: return
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(
            bitmap = code,
            contentDescription = null,
            filterQuality = FilterQuality.None,
            modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(12.dp),
        )
    }
}

/** "Waiting for NAME on the VPN…" until it is, as the page says after the QR code (kiwi-server 722). */
@Composable
private fun OnVpnRow(name: String, onVpn: SessionViewModel.OnVpn?, onWatch: (String) -> Unit) {
    if (name.isEmpty()) return
    LaunchedEffect(name) { onWatch(name) }
    val (text, state) = when (onVpn ?: return) {
        SessionViewModel.OnVpn.Waiting -> stringResource(R.string.add_vpn_waiting, name) to null
        SessionViewModel.OnVpn.There -> stringResource(R.string.add_vpn_there, name) to State.Ok
        SessionViewModel.OnVpn.NotYet -> stringResource(R.string.add_vpn_not_yet, name) to State.Warn
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state == null) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Dot(state)
        Text(text, fontWeight = if (state == State.Ok) FontWeight.SemiBold else FontWeight.Normal)
    }
}
