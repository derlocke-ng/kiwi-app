package io.github.derlocke_ng.kiwi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.AddMachineForm
import io.github.derlocke_ng.kiwi.core.AdoptKey
import io.github.derlocke_ng.kiwi.core.AddWay
import io.github.derlocke_ng.kiwi.core.AddedMachine
import io.github.derlocke_ng.kiwi.core.FormField
import io.github.derlocke_ng.kiwi.core.HosterSignIn
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.StepAction

/**
 * Add a machine, as the control page's (kiwi-server 577): what it is (at home, rented, a board,
 * a router…), how it gets its system, then the page's own form for that way. What it gave is its
 * next step, with its buttons (make its install media, install it at the hoster…).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddMachineScreen(
    form: Shown<AddMachineForm>,
    added: AddedMachine?,
    busy: Boolean,
    wrong: Map<String, String>,
    problem: Pair<Problem, String?>?,
    hoster: HosterSignIn?,
    onRead: () -> Unit,
    onAdd: (kind: String, way: AddWay, fields: Map<String, String>, apps: Map<String, List<String>>, checks: Map<String, Boolean>) -> Unit,
    onHoster: (provider: String, keys: Map<String, String>) -> Unit,
    onStep: (StepAction, String) -> Unit,
    onPage: (String) -> Unit,
    onMachine: (String) -> Unit,
    /** The kind tapped in the + menu (home, rented, board, router): its step first, the others one Back away. */
    startKind: String = "",
    /** It was not taken over: why, and its job. */
    failed: Pair<String, String>? = null,
    onJob: (String) -> Unit = {},
) {
    LaunchedEffect(Unit) { if (form.value == null) onRead() }
    var kind by rememberSaveable { mutableStateOf(startKind) }
    var wayName by rememberSaveable { mutableStateOf("") }
    // a kind with one way needs no question about it, as when it is tapped here
    LaunchedEffect(form.value, kind) {
        if (wayName.isEmpty()) form.value?.kinds?.firstOrNull { it.kind == kind }?.ways?.singleOrNull()?.let { wayName = it.way }
    }
    BackHandler(enabled = kind.isNotEmpty() && added == null) { if (wayName.isNotEmpty()) wayName = "" else kind = "" }
    // each step begins at its top: what was added stood above the screen where the form had been scrolled down to its button (1 Jan 2027)
    val scroll = rememberScrollState()
    LaunchedEffect(kind, wayName, added?.name, failed) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title(stringResource(R.string.add_machine))
        if (added != null) {
            Text(stringResource(R.string.machine_added, added.name), style = MaterialTheme.typography.titleMedium)
            failed?.let { (why, job) ->
                Text(stringResource(R.string.adopt_failed), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                if (why.isNotEmpty()) Text(why.removePrefix(added.name + ": ").replaceFirstChar(Char::uppercase), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { onJob(job) }) { Text(stringResource(R.string.adopt_open_job)) }
            }
            if (added.joinCode.isNotEmpty()) {
                // a code shown once: kept out of screenshots
                KeepOutOfScreenshots()
                Text(stringResource(R.string.add_enrol_how))
                Card(Modifier.fillMaxWidth()) { Text(added.joinCode, Modifier.padding(16.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.headlineSmall) }
            }
            added.next?.let { Column(Modifier.padding(horizontal = 0.dp)) { SetupSteps(listOf(it), onStep, onPage) } }
            if (added.kind == "machine") OutlinedButton(onClick = { onMachine(added.name) }) { Text(stringResource(R.string.open_machine, added.name)) }
            return@Column
        }
        Trouble(form.problem, form.detail)
        if (form.loading && form.value == null) {
            BigLoading(Modifier.padding(top = 48.dp))
            return@Column
        }
        val f = form.value ?: return@Column
        val chosen = f.kinds.firstOrNull { it.kind == kind }
        val way = chosen?.ways?.firstOrNull { it.way == wayName }
        when {
            chosen == null -> {
                Text(stringResource(R.string.add_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
                f.kinds.forEach { k -> Choice(k.title, k.text) { kind = k.kind; if (k.ways.size == 1) wayName = k.ways[0].way } }
            }
            way == null -> {
                Text(chosen.title, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.add_how), color = MaterialTheme.colorScheme.onSurfaceVariant)
                chosen.ways.forEach { w -> Choice(w.title, w.text) { wayName = w.way } }
            }
            else -> WayForm(chosen.kind, way, f, busy, wrong, problem, hoster, onAdd, onHoster)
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

/** A way's form, field by field as the page has it; the rarer fields under More settings. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WayForm(
    kind: String,
    way: AddWay,
    f: AddMachineForm,
    busy: Boolean,
    wrong: Map<String, String>,
    problem: Pair<Problem, String?>?,
    hoster: HosterSignIn?,
    onAdd: (kind: String, way: AddWay, fields: Map<String, String>, apps: Map<String, List<String>>, checks: Map<String, Boolean>) -> Unit,
    onHoster: (String, Map<String, String>) -> Unit,
) {
    // a password is never kept with the screen's state; the rest starts as the page's defaults
    val values = remember(way) { mutableStateMapOf<String, String>().apply { way.fields.forEach { if (it.type != "apps" || it.default.isNotEmpty()) put(it.name, it.default) } } }
    var more by rememberSaveable { mutableStateOf(false) }
    Text(way.title, style = MaterialTheme.typography.titleMedium)
    if (way.text.isNotEmpty()) Text(way.text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // the sign-in at the hoster gives its handle; a server of its list is chosen
    hoster?.handle?.takeIf { it.isNotEmpty() }?.let { h -> way.fields.firstOrNull { it.type == "sign-in" }?.let { values[it.name] = h } }
    way.fields.filter { !it.advanced }.forEach { field -> Field(field, values, wrong[field.name], busy, hoster, f.apps, way.fields.filter { it.type == "apps" }.map { it.name }, way.way.takeIf { w -> f.providers.any { it.provider == w } } ?: f.providers.firstOrNull()?.provider.orEmpty(), onHoster) }
    val advanced = way.fields.filter { it.advanced }
    if (advanced.isNotEmpty()) {
        TextButton(onClick = { more = !more }) { Text(stringResource(if (more) R.string.settings_less else R.string.settings_more_n, advanced.size)); androidx.compose.material3.Icon(if (more) androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp else androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown, contentDescription = null) }
        if (more) advanced.forEach { field -> Field(field, values, wrong[field.name], busy, hoster, f.apps, way.fields.filter { it.type == "apps" }.map { it.name }, f.providers.firstOrNull()?.provider.orEmpty(), onHoster) }
    }
    problem?.let { (p, d) -> Trouble(p, d.takeIf { wrong.isEmpty() || it != null }) }
    if (busy) {
        if (way.form == "debian" && f.asksKey) Text(stringResource(R.string.adopt_reaching), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    val missing = way.fields.any { it.required && it.type != "check" && values[it.name].isNullOrBlank() }
    Button(
        onClick = {
            // the owner's own ticks only: left out, they are the preset's
            val apps = way.fields.filter { it.type == "apps" && it.name in values }.associate { it.name to f.apps.ticked(values[it.name], null) }
            val fields = way.fields.filter { it.type != "apps" && it.type != "check" }.associate { it.name to values[it.name].orEmpty() }
            // every check sent as true or false, so one turned off is off and not the server's default
            val checks = way.fields.filter { it.type == "check" }.associate { it.name to (values[it.name] in setOf("true", "1", "on")) }
            onAdd(kind, way, fields, apps, checks)
        },
        enabled = !busy && !missing,
    ) { Text(stringResource(R.string.add_do)) }
}

/** One field of the page's form, by its type. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Field(field: FormField, values: MutableMap<String, String>, wrong: String?, busy: Boolean, hoster: HosterSignIn?, apps: io.github.derlocke_ng.kiwi.core.AppCatalogue, appFields: List<String>, provider: String, onHoster: (String, Map<String, String>) -> Unit) {
    val value = values[field.name].orEmpty()
    when (field.type) {
        "choice" -> Column {
            Label(field, wrong)
            // the preset picked anew starts the apps' ticks again, as in Kiwi Server
            val pick = { v: String -> if (values[field.name] != v) { values[field.name] = v; if (field.name == "preset") appFields.forEach(values::remove) } }
            field.choices.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { pick(c.value) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = value == c.value, onClick = { pick(c.value) })
                    Column {
                        Text(c.label)
                        if (c.help.isNotEmpty()) Text(c.help, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        "check" -> ListItem(
            modifier = Modifier.turns(value == "true" || value == "1" || value == "on", enabled = !busy, onChange = { values[field.name] = if (it) "true" else "" }),
            headlineContent = { Text(field.label) },
            supportingContent = (wrong ?: field.help.takeIf { it.isNotEmpty() })?.let { { Text(it, color = if (wrong != null) MaterialTheme.colorScheme.error else Color.Unspecified) } },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InfoMark(field.info)
                    Switch(checked = value == "true" || value == "1" || value == "on", onCheckedChange = null, enabled = !busy)
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        "apps" -> if (apps.groups.isNotEmpty()) {
            AppPicker(field.label, field.help, wrong, apps, apps.ticked(values[field.name], values["preset"])) { values[field.name] = it }
        } else Column {
            Label(field, wrong)
            val on = value.split(',').filter { it.isNotBlank() }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field.choices.forEach { c ->
                    FilterChip(
                        selected = c.value in on,
                        onClick = { values[field.name] = (if (c.value in on) on - c.value else on + c.value).joinToString(",") },
                        label = { Text(c.label) },
                    )
                }
            }
        }
        "sign-in" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(field, wrong)
            if (hoster == null || hoster.state == "failed") {
                HosterAsk(field.keys, enabled = !busy && provider.isNotEmpty()) { onHoster(provider, it) }
                if (hoster?.error?.isNotEmpty() == true) Text(hoster.error, color = MaterialTheme.colorScheme.error)
            } else if (hoster.state != "listed") {
                if (hoster.userCode.isNotEmpty()) Text(stringResource(R.string.first_hoster_code, hoster.userCode), fontFamily = FontFamily.Monospace)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Text(stringResource(R.string.hoster_signed_in), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        "server" -> Column {
            Label(field, wrong)
            hoster?.servers.orEmpty().forEach { s ->
                Row(Modifier.fillMaxWidth().clickable { values[field.name] = s.id }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = value == s.id, onClick = { values[field.name] = s.id })
                    Text("${s.name} · ${s.address}")
                }
            }
        }
        else -> Column {
            if (field.type == "password") KeepOutOfScreenshots()
            OutlinedTextField(
                value = value,
                onValueChange = { values[field.name] = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(field.label + if (field.required) " *" else "") },
                placeholder = field.placeholder.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
                supportingText = (wrong ?: shortHelp(field.help).first.takeIf { it.isNotEmpty() })?.let { { Text(it) } },
                trailingIcon = shortHelp(field.help).second.takeIf { it.isNotEmpty() }?.let { { InfoMark(it) } },
                isError = wrong != null,
                enabled = !busy,
                singleLine = true,
                visualTransformation = if (field.type == "password") PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = if (field.type == "password") KeyboardType.Password else KeyboardType.Text),
            )
            if (field.suggestions.isNotEmpty() && value.isEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    field.suggestions.take(5).forEach { s -> AssistChip(onClick = { values[field.name] = s }, label = { Text(s) }) }
                }
            }
        }
    }
}

@Composable
private fun Label(field: FormField, wrong: String?) {
    Text(field.label, fontWeight = FontWeight.SemiBold)
    (wrong ?: field.help.takeIf { it.isNotEmpty() })?.let {
        Text(it, color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * "SSH host key", over the form: the key the machine shows, compared with the one on the machine itself. Its password was not sent yet, and goes
 * to no machine with another key. The other kinds of keys stand behind a fold, as on the page.
 */
@Composable
fun AdoptKeyDialog(ask: AdoptKey, onNo: () -> Unit, onYes: (fingerprint: String) -> Unit) {
    var one by remember(ask) { mutableStateOf(ask.keys.first()) }
    var others by remember(ask) { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onNo,
        title = { Text(stringResource(R.string.adopt_key)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.adopt_key_compare))
                // (another machine had the address, or the key changed since the last look)
                if (ask.why.isNotEmpty()) Text(ask.why, color = MaterialTheme.colorScheme.error)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(AdoptKey.kind(one), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(AdoptKey.sent(one), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (ask.keys.size > 1) {
                    TextButton(onClick = { others = !others }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                        Text(stringResource(R.string.adopt_key_others))
                        androidx.compose.material3.Icon(if (others) androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp else androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown, contentDescription = null)
                    }
                    if (others) ask.keys.forEach { key ->
                        Row(Modifier.fillMaxWidth().clickable { one = key }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = key == one, onClick = { one = key })
                            Text(AdoptKey.kind(key))
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.adopt_key_there), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Text("ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.adopt_key_hoster), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { Button(onClick = { onYes(AdoptKey.sent(one)) }) { Text(stringResource(R.string.adopt_key_go)) } },
        dismissButton = { OutlinedButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Which machine an app goes on: the machines that are not masters, their apps under each. */
@Composable
fun PickMachine(seen: io.github.derlocke_ng.kiwi.Seen, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Title(stringResource(R.string.add_app))
        Text(stringResource(R.string.add_app_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        seen.network?.machines.orEmpty().filter { !it.isMaster }.forEach { m ->
            Choice(m.name, m.hostname) { onPick(m.name) }
        }
    }
}

/**
 * The sign-in at a hosting provider: its page opens in the browser, or, where it has none for that, the [keys] it asks for are typed
 * here. They go once to the control node, are in no saved state, and gone from the fields as they are sent.
 */
@Composable
internal fun HosterAsk(keys: List<io.github.derlocke_ng.kiwi.core.HosterKey>, enabled: Boolean, onGo: (Map<String, String>) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val typed = remember(keys) { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    if (keys.any { it.secret }) KeepOutOfScreenshots()
    keys.forEach { k ->
        OutlinedTextField(
            value = typed[k.key].orEmpty(),
            onValueChange = { typed[k.key] = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(k.title) },
            supportingText = shortHelp(k.help).first.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
            trailingIcon = shortHelp(k.help).second.takeIf { it.isNotEmpty() }?.let { { InfoMark(it) } },
            enabled = enabled,
            singleLine = true,
            visualTransformation = if (k.secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = if (k.secret) KeyboardType.Password else KeyboardType.Ascii),
        )
    }
    OutlinedButton(
        onClick = { val all = typed.toMap(); typed.clear(); onGo(all) },
        enabled = enabled && keys.all { typed[it.key].orEmpty().isNotBlank() },
    ) { Text(stringResource(if (keys.isEmpty()) R.string.first_hoster else R.string.hoster_go)) }
}
