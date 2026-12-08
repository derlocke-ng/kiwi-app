package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Change
import io.github.derlocke_ng.kiwi.core.Field
import io.github.derlocke_ng.kiwi.core.Saved
import io.github.derlocke_ng.kiwi.core.SettingsForm

/**
 * The settings of one machine ([host]) or of every machine (null), as the control page's form
 * has them: the everyday ones, and the rest behind More. Only what is changed here is sent,
 * with Save or Save & apply; the control node checks every value.
 */
@Composable
fun SettingsScreen(
    host: String?,
    form: Shown<SettingsForm>,
    busy: Boolean,
    saved: Saved?,
    onRead: () -> Unit,
    onSave: (changes: Map<String, Change>, apply: Boolean) -> Unit,
) {
    LaunchedEffect(host) { onRead() }
    // only this machine's form: one of another machine, read before, is not shown here
    val read = form.value?.takeIf { it.host == host }
    // what the owner changed, until the form is read again (after a save)
    val edits = remember(read) { mutableStateMapOf<String, Change>() }
    var more by rememberSaveable(host) { mutableStateOf(false) }
    val wrong = saved?.wrong.orEmpty()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Title(host ?: stringResource(R.string.settings_every))
                Text(
                    stringResource(if (host == null) R.string.settings_every_what else R.string.settings_what),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (form.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
            Trouble(form.problem, form.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            if (read == null) return@Column
            read.groups.forEach { group ->
                val fields = group.fields.filter { more || (!group.advanced && !it.more) }
                if (fields.isEmpty()) return@forEach
                Text(
                    group.title,
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium,
                )
                fields.forEach { f ->
                    FieldRow(f, edits[f.name], host != null, wrong[f.name], enabled = !busy) { change ->
                        if (change == null) edits.remove(f.name) else edits[f.name] = change
                    }
                }
            }
            TextButton(onClick = { more = !more }, modifier = Modifier.padding(8.dp)) {
                Text(stringResource(if (more) R.string.settings_less else R.string.settings_more))
            }
        }
        HorizontalDivider()
        Surface {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                val said = when {
                    saved == null -> null
                    saved.wrong.isNotEmpty() -> saved.error ?: stringResource(R.string.settings_not_saved)
                    saved.error != null -> saved.error
                    else -> stringResource(R.string.settings_saved, saved.saved)
                }
                said?.let { Text(it, color = if (saved?.wrong?.isNotEmpty() == true || saved?.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { onSave(edits.toMap(), true) }, enabled = !busy && edits.isNotEmpty()) { Text(stringResource(R.string.save_apply)) }
                    OutlinedButton(onClick = { onSave(edits.toMap(), false) }, enabled = !busy && edits.isNotEmpty()) { Text(stringResource(R.string.save)) }
                }
            }
        }
    }
}

/** One setting, by its kind; [change] is what the owner made of it here, or null. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldRow(f: Field, change: Change?, ofOne: Boolean, wrong: String?, enabled: Boolean, onChange: (Change?) -> Unit) {
    // what the field says when nothing is set here: what every machine has
    val inherited = f.inherited?.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.settings_inherited, it) }
    val supporting = wrong ?: listOfNotNull(f.help.takeIf { it.isNotEmpty() }, inherited.takeIf { f.value == null && ofOne }).joinToString(" ")
    when {
        f.type == "bool" -> {
            val on = (change as? Change.Yes)?.on ?: (f.shown == "yes" || f.shown == "true")
            ListItem(
                headlineContent = { Text(f.label) },
                supportingContent = supporting.takeIf { it.isNotEmpty() }?.let { { Text(it, color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) } },
                trailingContent = {
                    Switch(checked = on, enabled = enabled, onCheckedChange = { now ->
                        val was = f.shown == "yes" || f.shown == "true"
                        onChange(if (now == was) null else Change.Yes(now))
                    })
                },
            )
        }
        f.type == "enum" -> {
            var choosing by remember { mutableStateOf(false) }
            val current = (change as? Change.Text)?.text ?: f.shown
            ListItem(
                headlineContent = { Text(f.label) },
                supportingContent = {
                    Text(
                        listOfNotNull(f.choices.firstOrNull { it.value == current }?.label ?: current.ifEmpty { "–" }, wrong ?: f.help.takeIf { it.isNotEmpty() }).joinToString(" · "),
                        color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                modifier = Modifier.clickable(enabled = enabled) { choosing = true },
            )
            if (choosing) {
                AlertDialog(
                    onDismissRequest = { choosing = false },
                    title = { Text(f.label) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            val choices = f.choices.map { it.value to it.label } + if (ofOne && f.value != null) listOf("" to stringResource(R.string.settings_as_every)) else emptyList()
                            choices.forEach { (value, label) ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        choosing = false
                                        onChange(if (value == (f.value ?: "")) null else Change.Text(value))
                                    }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = value == current || (value.isEmpty() && change == Change.Text("")), onClick = null)
                                    Text(label, Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
        }
        f.type == "modules" -> {
            val chosen = (change as? Change.Modules)?.names ?: f.modules ?: f.inheritedModules.orEmpty()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(f.label, style = MaterialTheme.typography.bodyLarge)
                if (supporting.isNotEmpty()) Text(supporting, color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    f.choices.forEach { c ->
                        FilterChip(
                            selected = c.value in chosen,
                            enabled = enabled,
                            onClick = {
                                val next = if (c.value in chosen) chosen - c.value else chosen + c.value
                                val was = f.modules ?: f.inheritedModules.orEmpty()
                                onChange(if (next.toSet() == was.toSet()) null else Change.Modules(next))
                            },
                            label = { Text(c.label) },
                        )
                    }
                }
            }
        }
        f.secret -> {
            val typed = (change as? Change.Text)?.text.orEmpty()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                OutlinedTextField(
                    value = typed,
                    onValueChange = { onChange(if (it.isEmpty()) null else Change.Text(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(f.label) },
                    supportingText = {
                        Text(
                            wrong ?: when {
                                change == Change.Clear -> stringResource(R.string.settings_cleared)
                                f.set -> stringResource(R.string.settings_secret_set)
                                else -> f.help
                            },
                        )
                    },
                    isError = wrong != null,
                    enabled = enabled && change != Change.Clear,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                )
                if (f.set) {
                    TextButton(onClick = { onChange(if (change == Change.Clear) null else Change.Clear) }, enabled = enabled) {
                        Text(stringResource(if (change == Change.Clear) R.string.settings_keep else R.string.settings_clear))
                    }
                }
            }
        }
        else -> {
            val text = (change as? Change.Text)?.text ?: f.value.orEmpty()
            OutlinedTextField(
                value = text,
                onValueChange = { now -> onChange(if (now == f.value.orEmpty()) null else Change.Text(now)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).let { if (f.multiline) it.height(140.dp) else it },
                label = { Text(f.label) },
                placeholder = (f.inherited ?: f.placeholder).takeIf { it.isNotEmpty() }?.let { { Text(it) } },
                supportingText = supporting.takeIf { it.isNotEmpty() || !f.editable }?.let {
                    { Text(if (!f.editable) stringResource(R.string.settings_on_the_page) else it) }
                },
                isError = wrong != null,
                enabled = enabled && f.editable,
                singleLine = !f.multiline,
                keyboardOptions = KeyboardOptions(keyboardType = if (f.type == "int") KeyboardType.Number else KeyboardType.Text, autoCorrectEnabled = false),
            )
        }
    }
}
