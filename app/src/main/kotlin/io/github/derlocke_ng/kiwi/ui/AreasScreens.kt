package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Seen

/**
 * Backups, as Kiwi Server's: each machine with the backup app (Back up now, Bring something back)
 * and each machine that keeps the others' backups (Prune now). What a machine's page has, for all.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupsScreen(seen: Seen, starting: Boolean, onRefresh: () -> Unit, onRun: (action: String, machine: String) -> Unit, onSnapshots: (machine: String) -> Unit) {
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    asking?.let { m -> ConfirmAction(R.string.confirm_prune, m, onYes = { asking = null; onRun("prune", m) }, onNo = { asking = null }) }
    Refreshing(seen, onRefresh) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) { Title(stringResource(R.string.backups)) }
            Trouble(seen.problem, seen.detail, Modifier.padding(horizontal = 16.dp))
            val machines = seen.network?.machines.orEmpty().filter { it.phase !in FRESH }
            val backed = machines.filter { "backup" in it.modules }
            if (seen.network != null && backed.isEmpty()) {
                Text(stringResource(R.string.backups_nowhere), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            backed.forEach { m ->
                Text(m.name, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { onRun("save", m.name) }, enabled = !starting) { Text(stringResource(R.string.save_now)) }
                    OutlinedButton(onClick = { onSnapshots(m.name) }) { Text(stringResource(R.string.bring_something_back)) }
                }
            }
            // the machines that keep the others' backups
            machines.forEach { m ->
                val store = seen.look?.health?.get(m.name)?.backupStore ?: return@forEach
                Text(stringResource(R.string.backups_repository, m.name), Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.backups_keeps, store.clients.joinToString(", ") { (c, n) -> "$c ($n)" }) +
                        (store.freeKib?.let { " · " + stringResource(R.string.backups_free, it / 1024 / 1024) } ?: ""),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { asking = m.name }, enabled = !starting, modifier = Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.prune_now)) }
            }
        }
    }
}

/** Help, as Kiwi Server's: the documentation, each page opened in the browser. */
@Composable
fun HelpScreen(onOpen: (url: String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Title(stringResource(R.string.help))
            Text(stringResource(R.string.help_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DOCS.forEach { (title, about, page) ->
            ListItem(
                headlineContent = { Text(stringResource(title)) },
                supportingContent = about?.let { { Text(stringResource(it)) } },
                trailingContent = { Icon(AreaIcons["out"], contentDescription = null) },
                modifier = Modifier.clickable { onOpen(DOCS_AT + page) },
            )
        }
    }
}

private const val DOCS_AT = "https://github.com/${io.github.derlocke_ng.kiwi.BuildConfig.KIWI_ORG}/kiwi-server/blob/main/"

/** Kiwi Server's Help, in its order and words. */
private val DOCS = listOf(
    Triple(R.string.doc_start, R.string.doc_start_what, "docs/first-network.md"),
    Triple(R.string.doc_using, R.string.doc_using_what, "docs/using.md"),
    Triple(R.string.doc_machines, R.string.doc_machines_what, "docs/machines.md"),
    Triple(R.string.doc_network, R.string.doc_network_what, "docs/network.md"),
    Triple(R.string.backups, R.string.doc_backups_what, "docs/backups.md"),
    Triple(R.string.area_safety, R.string.doc_recovery_what, "docs/recovery.md"),
    Triple(R.string.doc_security, R.string.doc_security_what, "docs/security.md"),
    Triple(R.string.doc_control, R.string.doc_control_what, "docs/control.md"),
    Triple(R.string.doc_gui, R.string.doc_gui_what, "docs/gui.md"),
)
