package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.DiskOpens
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone

/**
 * Who opens whom: how each machine's encrypted disk opens after a restart, in the page's
 * words, those that would wait for a person after a power cut first; a machine's own ring
 * switched on or off, or on for a while.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UnlockScreen(disks: Shown<List<DiskOpens>>, busy: Boolean, onRead: () -> Unit, onJob: (action: String, host: String, ring: String) -> Unit) {
    LaunchedEffect(Unit) { onRead() }
    var ringOff by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    ringOff?.let { ring ->
        ConfirmAction(R.string.ring_off_ask, ring, onYes = { ringOff = null; onJob("ring-off", "", ring) }, onNo = { ringOff = null })
    }
    PullToRefreshBox(isRefreshing = disks.loading, onRefresh = onRead, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Title(stringResource(R.string.unlock_picture))
                Text(stringResource(R.string.unlock_picture_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Trouble(disks.problem, disks.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            // read for the first time: the big indicator, as F-Droid shows it
            if (disks.loading && disks.value == null) {
                BigLoading(Modifier.height(320.dp))
                return@Column
            }
            val rows = disks.value ?: return@Column
            // what a restart does, as the control node says it (kiwi-server 625): waiting for a machine that is down,
            // for a person, or starting empty in memory are each said; an older control node: attention only
            fun after(d: DiskOpens) = d.afterRestart.ifEmpty { if (d.attention) "waits" else "" }
            rows.sortedWith(compareBy({ after(it) !in setOf("waits", "you", "empty") }, { it.name })).forEach { d ->
                val waits = after(d) in setOf("waits", "you", "empty")
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Dot(if (waits) State.Warn else if (d.way == "not encrypted") State.Unknown else State.Ok)
                            Text(d.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                        }
                        when (after(d)) {
                            "waits" -> R.string.waits_after_power_cut
                            "you" -> R.string.after_restart_you
                            else -> null
                        }?.let { Text(stringResource(it), color = State.Warn.tone().color, style = MaterialTheme.typography.labelLarge) }
                        if (after(d) == "empty") {
                            Text(
                                if (d.refill.isNotEmpty()) stringResource(R.string.after_restart_empty, d.refill) else stringResource(R.string.after_restart_empty_none),
                                color = State.Warn.tone().color, style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        Text(d.line)
                        if (d.needs.isNotEmpty()) Text(stringResource(R.string.disk_needs, d.needs.joinToString(", ")), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (d.ring.isNotEmpty()) {
                                if (!d.ringOn) OutlinedButton(onClick = { onJob("ring-window", d.name, d.ring) }, enabled = !busy) { Text(stringResource(R.string.ring_window, d.window.coerceIn(1, 120))) }
                                // off is asked first: it is the ring's, for every machine whose disk opens by it
                                OutlinedButton(onClick = { if (d.ringOn) ringOff = d.ring else onJob("ring-on", d.name, d.ring) }, enabled = !busy) {
                                    Text(stringResource(if (d.ringOn) R.string.ring_off else R.string.ring_on))
                                }
                            }
                            if (d.canWindow) OutlinedButton(onClick = { onJob("window", d.name, "") }, enabled = !busy) { Text(stringResource(R.string.open_for_a_while, d.window.coerceIn(1, 120))) }
                        }
                    }
                }
            }
        }
    }
}
