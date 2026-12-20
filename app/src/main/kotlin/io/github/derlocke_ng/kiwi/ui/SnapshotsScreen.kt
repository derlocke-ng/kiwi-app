package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Snapshots

/**
 * Bring something back on a machine: each part with its snapshots, newest first, and where
 * each is kept. One brought back replaces what the part has now; the part stops for a moment.
 */
@Composable
fun SnapshotsScreen(host: String, snapshots: Shown<Snapshots>, busy: Boolean, onRead: () -> Unit, onRestoreAll: (() -> Unit)? = null, onRestore: (part: String, time: String) -> Unit) {
    // read anew each time: a backup or a prune since changes which is the newest
    LaunchedEffect(host) { onRead() }
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    asking?.let { what ->
        val (part, time) = what.split(' ', limit = 2)
        ConfirmAction(R.string.confirm_restore_part, part, host, shortTime(time), onYes = { asking = null; onRestore(part, time) }, onNo = { asking = null })
    }
    var askingAll by rememberSaveable { mutableStateOf(false) }
    val all = snapshots.value?.takeIf { it.host == host && !snapshots.loading }
    if (askingAll && all != null && onRestoreAll != null) {
        // what is replaced, and by what: each app with the day its newest snapshot is from
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { askingAll = false },
            title = { Text(stringResource(R.string.confirm_restore, host)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    all.parts.forEach { (part, times) -> Text(stringResource(R.string.part_from, part, times.maxOf { it.time }.let(::shortTime))) }
                    if (all.missed.isNotEmpty()) Text(stringResource(R.string.backups_missed, all.missed.joinToString(", ")), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { askingAll = false; onRestoreAll() }) { Text(stringResource(R.string.restore_all), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { askingAll = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Title(stringResource(R.string.bring_back_on, host))
            Text(stringResource(R.string.bring_back_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (snapshots.loading) {
            Text(stringResource(R.string.asking_backups), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }
        Trouble(snapshots.problem, snapshots.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (snapshots.problem != null && !snapshots.loading) {
            androidx.compose.material3.OutlinedButton(onClick = onRead, modifier = Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.try_again)) }
        }
        // none shown while it is read anew: a list from before is not restored from
        val seen = snapshots.value?.takeIf { it.host == host && !snapshots.loading } ?: return@Column
        if (seen.missed.isNotEmpty()) {
            Text(stringResource(R.string.backups_missed, seen.missed.joinToString(", ")), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
        }
        // a backup machine that did not answer may have some: nothing found is no "none yet" then
        if (seen.missed.isNotEmpty()) androidx.compose.material3.OutlinedButton(onClick = onRead, modifier = Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.try_again)) }
        if (seen.parts.isEmpty() && seen.missed.isEmpty()) Text(stringResource(R.string.no_snapshots), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        seen.parts.forEach { (part, times) ->
            Text(part, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            times.forEach { s ->
                ListItem(
                    headlineContent = { Text(shortTime(s.time)) },
                    supportingContent = { Text(stringResource(R.string.kept_on, s.servers.joinToString(", "))) },
                    trailingContent = { OutlinedButton(onClick = { asking = "$part ${s.time}" }, enabled = !busy) { Text(stringResource(R.string.bring_back)) } },
                )
            }
        }
        if (seen.parts.isNotEmpty() && onRestoreAll != null) {
            OutlinedButton(onClick = { askingAll = true }, enabled = !busy, modifier = Modifier.padding(16.dp)) { Text(stringResource(R.string.restore_all) + "…") }
        }
    }
}

/** A snapshot's time as a person reads it: 2026-12-08 02:00. */
private fun shortTime(time: String): String = time.take(16).replace('T', ' ')
