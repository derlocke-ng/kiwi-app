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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.AccessView
import io.github.derlocke_ng.kiwi.core.MachineReach
import io.github.derlocke_ng.kiwi.core.Reach
import io.github.derlocke_ng.kiwi.core.Who

private fun kindLabel(kind: String): Int = when (kind) {
    "network" -> R.string.who_network
    "lan" -> R.string.who_lan
    else -> R.string.who_group
}

/** Everyone a rule is about: the VPN's groups, the linked networks, the home network's groups; and a new group. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccessScreen(access: Shown<AccessView>, busy: Boolean, onRead: () -> Unit, onWho: (String) -> Unit, onNew: (name: String, startAs: String) -> Unit) {
    LaunchedEffect(Unit) { onRead() }
    PullRefresh(loading = access.loading, onRefresh = onRead, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Title(stringResource(R.string.access))
                Text(stringResource(R.string.access_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
            Trouble(access.problem, access.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            val seen = access.value ?: return@Column
            seen.who.forEach { w ->
                ListItem(
            modifier = Modifier.turns(on, enabled = enabled && !busy, onChange = set),
                    overlineContent = { Text(stringResource(kindLabel(w.kind)) + if (w.range.isNotEmpty()) " · ${w.range}" else "") },
                    headlineContent = { Text(w.name) },
                    supportingContent = { Text(stringResource(R.string.may_reach, w.says.ifEmpty { "–" })) },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    modifier = Modifier.clickable { onWho(w.name) },
                )
            }
            Heading(R.string.group_new)
            var name by rememberSaveable { mutableStateOf("") }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.lowercase() },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.group_name)) },
                    enabled = !busy,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                )
                val ok = Regex("[a-z0-9][a-z0-9-]{0,30}").matches(name) && seen.who.none { it.name == name }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onNew(name, "apps"); name = "" }, enabled = !busy && ok) { Text(stringResource(R.string.group_apps)) }
                    OutlinedButton(onClick = { onNew(name, "nothing"); name = "" }, enabled = !busy && ok) { Text(stringResource(R.string.group_nothing)) }
                }
            }
        }
    }
}

/**
 * What one group or linked network may reach: everything, every app, or per machine all of
 * it or some of its services; for a group of the VPN also its devices' reach to each other, the
 * Internet and the admin pages. Saved as a whole, as the page saves it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhoScreen(access: Shown<AccessView>, name: String, busy: Boolean, exit: String = "", onSave: (Who) -> Unit) {
    val seen = access.value
    val who = seen?.who?.firstOrNull { it.name == name }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Title(name)
            if (who != null) Text(stringResource(kindLabel(who.kind)) + if (who.range.isNotEmpty()) " · ${who.range}" else "", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
        Trouble(access.problem, access.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (who == null || seen == null) return@Column
        var reach by remember(who) { mutableStateOf(Reach.of(who.reach, seen.machines)) }
        var peers by remember(who) { mutableStateOf(who.peers) }
        var internet by remember(who) { mutableStateOf(who.internet) }
        var admin by remember(who) { mutableStateOf(who.admin) }
        if (who.kind == "group" && exit.isNotEmpty()) {
            Text(stringResource(R.string.who_exit, exit), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        if (who.devices.isNotEmpty()) {
            Text(stringResource(R.string.who_devices, who.devices.joinToString(", ")), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }

        Heading(R.string.may_reach_title)
        @Composable
        fun Toggle(title: Int, what: Int, on: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) = ListItem(
            headlineContent = { Text(stringResource(title)) },
            supportingContent = { Text(stringResource(what)) },
            trailingContent = { Switch(checked = on, onCheckedChange = null, enabled = enabled && !busy) },
        )
        Toggle(R.string.reach_all, R.string.reach_all_what, reach.all) { reach = reach.copy(all = it) }
        if (!reach.all) {
            Toggle(R.string.reach_apps, R.string.reach_apps_what, reach.apps) { reach = reach.copy(apps = it) }
            Toggle(R.string.reach_nodes, R.string.reach_nodes_what, reach.nodes) { reach = reach.copy(nodes = it) }
            seen.machines.filter { !it.master }.forEach { m ->
                val own = reach.machines[m.name] ?: MachineReach()
                val part = if (reach.nodes) own.copy(whole = true) else own
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = part.whole, enabled = !busy && !reach.nodes, onCheckedChange = { on ->
                            reach = reach.copy(machines = reach.machines + (m.name to part.copy(whole = on)))
                        })
                        Text(m.name, fontWeight = FontWeight.SemiBold)
                        Text(" · " + stringResource(if (part.whole) R.string.reach_whole else R.string.reach_some), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!part.whole && m.services.isNotEmpty()) {
                        FlowRow(Modifier.padding(start = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            m.services.forEach { s ->
                                FilterChip(
                                    selected = s in part.services,
                                    enabled = !busy,
                                    onClick = {
                                        val next = if (s in part.services) part.services - s else part.services + s
                                        reach = reach.copy(machines = reach.machines + (m.name to part.copy(services = next)))
                                    },
                                    label = { Text("$s.${m.name}") },
                                )
                            }
                        }
                    }
                    if (part.ports.isNotEmpty()) {
                        Text(stringResource(R.string.reach_ports, part.ports.joinToString(", ")), Modifier.padding(start = 48.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (reach.other.isNotEmpty()) {
                Text(stringResource(R.string.reach_other, reach.other.joinToString(", ")), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (who.kind == "group") {
            Heading(R.string.who_also)
            Toggle(R.string.who_peers, R.string.who_peers_what, peers) { peers = it }
            Toggle(R.string.who_internet, R.string.who_internet_what, internet) { internet = it }
        }
        if (who.kind != "network") Toggle(R.string.who_admin, R.string.who_admin_what, admin) { admin = it }

        val now = who.copy(reach = reach.list(), peers = peers, internet = internet, admin = admin)
        Button(
            onClick = { onSave(now) },
            // not while it is read anew: saved is the whole reach, and only the newest is saved over
            enabled = !busy && !access.loading && (now.reach.toSet() != who.reach.toSet() || now.peers != who.peers || now.internet != who.internet || now.admin != who.admin),
            modifier = Modifier.padding(16.dp),
        ) {
            Text(stringResource(R.string.save))
        }
        Text(stringResource(R.string.access_after), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}
