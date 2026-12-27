package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.AppCatalogue
import io.github.derlocke_ng.kiwi.core.Change
import io.github.derlocke_ng.kiwi.core.Saved
import io.github.derlocke_ng.kiwi.core.SettingsForm
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone

/**
 * + → App: what a machine can run, by category, each with what it is for and an Add beside it, as an app store has it;
 * what is picked is saved and applied together. It went to the machine's settings before, at their top, and the apps
 * were somewhere below. The control node knows the catalogue (`/api/machines/add`) and what runs ([form]).
 */
@Composable
fun AddAppScreen(
    host: String,
    form: Shown<SettingsForm>,
    apps: AppCatalogue,
    busy: Boolean,
    saved: Saved?,
    onRead: () -> Unit,
    onSave: (Map<String, Change>) -> Unit,
    onSettings: () -> Unit,
    onMachine: () -> Unit = {},
) {
    LaunchedEffect(host) { onRead() }
    val field = form.value?.takeIf { it.host == host }?.groups?.flatMap { it.fields }?.firstOrNull { it.type == "modules" }
    val here = field?.let { it.modules ?: it.inheritedModules }.orEmpty()
    var ticked by rememberSaveable(host) { mutableStateOf(listOf<String>()) }
    // one that was added meanwhile is here, not picked any more
    val picked = ticked.filter { it !in here }
    // what the last tap added, said at the foot until something else is picked: the end of it, not silence
    var sent by rememberSaveable(host) { mutableStateOf(listOf<String>()) }
    var query by rememberSaveable(host) { mutableStateOf("") }
    val q = query.trim()
    val groups = apps.groups.map { g -> g.category to g.apps.filter { q.isEmpty() || it.label.contains(q, true) || it.help.contains(q, true) || it.value.contains(q, true) } }
        .filter { it.second.isNotEmpty() }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Title(stringResource(R.string.add_app), host)
                    OutlinedTextField(
                        query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
                        placeholder = { Text(stringResource(R.string.app_find)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    )
                }
                Trouble(form.problem, form.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            if (field == null || groups.isEmpty() && q.isEmpty()) {
                if (form.problem == null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
                return@LazyColumn
            }
            groups.forEach { (category, list) ->
                item(key = "c $category") {
                    Text(
                        category, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    )
                }
                items(list, key = { "a $category ${it.value}" }) { a ->
                    val on = a.value in picked
                    ListItem(
                        headlineContent = { Text(a.label) },
                        supportingContent = if (a.help.isEmpty()) null else ({ Text(a.help) }),
                        leadingContent = { Letter(a.label, State.Unknown.tone()) },
                        trailingContent = {
                            when {
                                a.value in here -> Text(stringResource(R.string.app_here), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                                on -> Button(onClick = { ticked = ticked - a.value }, enabled = !busy) { Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.app_picked)) }
                                else -> FilledTonalButton(onClick = { ticked = ticked + a.value; sent = emptyList() }, enabled = !busy) { Text(stringResource(R.string.app_pick)) }
                            }
                        },
                    )
                }
            }
            if (groups.isEmpty()) item { Text(stringResource(R.string.search_none), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        val refused = saved?.takeIf { it.error != null || it.wrong.isNotEmpty() }
        val added = sent.takeIf { !busy && refused == null && picked.isEmpty() && it.isNotEmpty() && here.containsAll(it) }
        if (added != null) Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.Check, contentDescription = null)
                val names = apps.groups.flatMap { it.apps }.filter { it.value in added }.joinToString(", ") { it.label }
                Text(stringResource(R.string.app_added, names, host), Modifier.weight(1f))
                androidx.compose.material3.OutlinedButton(onClick = onMachine) { Text(host) }
            }
        }
        if (picked.isNotEmpty() || refused != null) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                refused?.let { s ->
                    // an app that needs something set first says so: its settings are one tap away
                    Text(s.error ?: s.wrong.values.firstOrNull().orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { sent = picked; field?.let { f -> onSave(mapOf(f.name to Change.Modules(here + picked))) } },
                        enabled = !busy && field != null && picked.isNotEmpty(),
                    ) { Text(pluralStringResource(R.plurals.app_add_n, picked.size.coerceAtLeast(1), picked.size)) }
                    if (refused != null) OutlinedButton(onClick = onSettings, enabled = !busy) { Text(stringResource(R.string.settings)) }
                }
            }
        }
    }
}
