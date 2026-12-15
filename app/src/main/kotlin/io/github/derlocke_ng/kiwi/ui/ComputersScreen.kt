package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Computer
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone
import java.text.DateFormat
import java.util.Date

/**
 * People's computers the network looks after: whether each one's agent reports, what it runs;
 * its system updated, its profile applied again, a join code for one that has not joined.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComputersScreen(
    computers: Shown<List<Computer>>,
    busy: Boolean,
    said: String?,
    onRead: () -> Unit,
    onOrder: (name: String, what: String) -> Unit,
    onJoinCode: (name: String) -> Unit,
    orders: Map<String, io.github.derlocke_ng.kiwi.core.Order> = emptyMap(),
    onDesktop: ((name: String) -> Unit)? = null,
    onRemove: ((name: String) -> Unit)? = null,
) {
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    removing?.let { name ->
        ConfirmAction(R.string.desktop_remove_ask, name, onYes = { removing = null; onRemove?.invoke(name) }, onNo = { removing = null })
    }
    LaunchedEffect(Unit) { onRead() }
    PullRefresh(loading = computers.loading, onRefresh = onRead, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Title(stringResource(R.string.computers))
                Text(stringResource(R.string.computers_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
            Trouble(computers.problem, computers.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            said?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            val list = computers.value ?: return@Column
            if (list.isEmpty()) Text(stringResource(R.string.computers_none), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            // where each one reports from, as the Machines page places it: by site, elsewhere last
            val bySite = list.groupBy { it.where }.toSortedMap(compareBy<String>({ it == "elsewhere" }, { it.lowercase() }, { it }))
            val elsewhere = stringResource(R.string.elsewhere)
            bySite.forEach { (site, here) ->
            if (bySite.size > 1 || site == "elsewhere") {
                Text(
                    stringResource(R.string.site_of, if (site == "elsewhere") elsewhere else site.ifEmpty { "?" }, here.size),
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            here.forEach { c ->
                // a desktop's row opens its page, as Kiwi Server's
                Card(onClick = { onDesktop?.invoke(c.name) }, enabled = onDesktop != null, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Dot(if (c.clock != null) State.Bad else if (c.unsynced) State.Warn else if (c.state == "on") State.Ok else State.Unknown)
                            Text(c.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                        }
                        // its clock is off: why nothing comes from it, before when something last did
                        c.clockWords()?.let { Text(it, color = (if (c.clock != null) State.Bad else State.Warn).tone().color, style = MaterialTheme.typography.bodySmall) }
                        val seen = c.seen?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it * 1000)) }
                        Text(
                            listOfNotNull(
                                when (c.state) {
                                    "on" -> stringResource(R.string.computer_on)
                                    "away" -> stringResource(R.string.computer_away, seen.orEmpty())
                                    // it reports, and is refused for its clock
                                    else -> stringResource(R.string.computer_never).takeIf { c.clock == null }
                                },
                                c.os.takeIf { it.isNotEmpty() },
                                stringResource(R.string.computer_managed).takeIf { c.managed },
                                c.boxOf.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.computer_box_of, it) },
                            ).joinToString(" · "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        orders[c.name]?.let { o ->
                            val what = stringResource(if (o.what == "update") R.string.computer_update else R.string.computer_profile)
                            val came = when (o.state) {
                                "ok" -> stringResource(R.string.order_done)
                                "failed" -> stringResource(R.string.order_failed)
                                "gone" -> stringResource(R.string.order_gone)
                                else -> stringResource(R.string.order_waiting)
                            }
                            Text(
                                listOf("$what: $came", o.said).filter { it.isNotEmpty() }.joinToString(" · "),
                                color = if (o.state == "failed" || o.state == "gone") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        // not enrolled yet: its code in sight; else the control page's ⋮ for a desktop
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (c.state == "never") OutlinedButton(onClick = { onJoinCode(c.name) }, enabled = !busy) { Text(stringResource(R.string.computer_join_code)) }
                            // not enrolled yet: its install media are what it needs
                            if (c.state == "never" && onDesktop != null) OutlinedButton(onClick = { onDesktop(c.name) }) { Text(stringResource(R.string.media)) }
                            Spacer(Modifier.weight(1f))
                            if (c.state != "never") {
                                RowMenu(
                                    listOf(
                                        stringResource(R.string.computer_update) to { onOrder(c.name, "update") },
                                        stringResource(R.string.computer_profile) to { onOrder(c.name, "profile") },
                                        stringResource(R.string.computer_join_code) + "…" to { onJoinCode(c.name) },
                                    ) + listOfNotNull(
                                        onDesktop?.let { stringResource(R.string.desktop_open) to { it(c.name) } },
                                        onRemove?.let { stringResource(R.string.remove) + "…" to { removing = c.name } },
                                    ),
                                    enabled = !busy,
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}
