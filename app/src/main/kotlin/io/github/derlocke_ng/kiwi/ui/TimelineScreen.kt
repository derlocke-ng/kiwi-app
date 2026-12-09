package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.core.Timeline
import io.github.derlocke_ng.kiwi.core.TimelineItem

/**
 * The Audit log as the control page draws it (kiwi-server 585): its filters, then day by day what
 * was done and by whom, a job opened from its line. For a [machine] its own Audit log, with what
 * the machine remembers itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(timeline: Shown<Timeline>, machine: String?, onRead: (show: String) -> Unit, onJob: (id: String) -> Unit, onClose: (() -> Unit)? = null, closing: Boolean = false) {
    val asking = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (asking.value) ConfirmAction(R.string.store_close_ask, onYes = { asking.value = false; onClose?.invoke() }, onNo = { asking.value = false })
    LaunchedEffect(machine) { onRead(timeline.value?.show ?: "all") }
    val shown = timeline.value
    PullToRefreshBox(isRefreshing = timeline.loading && shown != null, onRefresh = { onRead(shown?.show ?: "all") }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 16.dp)) {
                    Title(if (machine != null) stringResource(R.string.audit_log_of, machine) else stringResource(R.string.activity))
                }
            }
            if (shown != null && shown.filters.size > 1) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        shown.filters.forEach { (key, label) ->
                            FilterChip(selected = shown.show == key, onClick = { onRead(key) }, label = { Text(label) }, enabled = !timeline.loading)
                        }
                    }
                }
            }
            item { Trouble(timeline.problem, timeline.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            if (timeline.loading && shown == null) {
                item { BigLoading(Modifier.padding(top = 96.dp)) }
                return@LazyColumn
            }
            if (shown == null) return@LazyColumn
            if (machine != null && !shown.ownAnswered) {
                item {
                    Text(
                        stringResource(R.string.audit_log_own_missing, machine),
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (shown.days.isEmpty()) item { NothingYet() }
            shown.days.forEach { day ->
                item(key = "day-" + day.day) {
                    Text(day.day, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                }
                items(day.items) { i -> Line(i, showMachines = machine == null, onJob = onJob) }
            }
            // as the page's Audit log: the secret store closed at once, for a controller that went astray
            if (onClose != null) {
                item {
                    androidx.compose.material3.OutlinedButton(onClick = { asking.value = true }, enabled = !closing, modifier = Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.store_close))
                    }
                }
            }
        }
    }
}

@Composable
private fun Line(i: TimelineItem, showMachines: Boolean, onJob: (id: String) -> Unit) {
    ListItem(
        headlineContent = { Text(if (showMachines && i.machines.isNotEmpty()) i.what + " " + i.machines.joinToString(", ") else i.what) },
        supportingContent = {
            Text(
                listOf(i.detail, listOf(i.clock, i.who).filter { it.isNotEmpty() }.joinToString(" · ")).filter { it.isNotEmpty() }.joinToString("\n"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = i.badge.takeIf { it.isNotEmpty() }?.let { badge ->
            {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dot(toneOf(i.state))
                    Text(badge, style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (i.job.isNotEmpty()) Modifier.clickable { onJob(i.job) } else Modifier,
    )
}

/** The timeline's states: ok, failed, running, waiting. */
private fun toneOf(state: String): State = when (state) {
    "ok" -> State.Ok
    "failed" -> State.Bad
    "running" -> State.Warn
    else -> State.Unknown
}
