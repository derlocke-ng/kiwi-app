package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Partner

/**
 * The networks this one is linked to: what is shared with each (changed under who may reach
 * what), who of it may come, and the ways to the Internet through it or it through this one.
 * A new one is linked with + → Linked network (LinkNetworkScreen).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkedScreen(linked: Shown<List<Partner>>, busy: Boolean, onRead: () -> Unit, onShared: (String) -> Unit, onSave: (Partner) -> Unit) {
    LaunchedEffect(Unit) { onRead() }
    PullRefresh(loading = linked.loading, onRefresh = onRead, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Title(stringResource(R.string.linked))
                Text(stringResource(R.string.linked_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
            Trouble(linked.problem, linked.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            val partners = linked.value ?: return@Column
            if (partners.isEmpty()) Text(stringResource(R.string.linked_none), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            partners.forEach { p -> PartnerCard(p, busy, onShared, onSave) }
            Text(stringResource(R.string.linked_after), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PartnerCard(p: Partner, busy: Boolean, onShared: (String) -> Unit, onSave: (Partner) -> Unit) {
    var from by remember(p) { mutableStateOf(p.from.joinToString(" ")) }
    var exit by remember(p) { mutableStateOf(p.exit) }
    var groups by remember(p) { mutableStateOf(p.exitGroups.joinToString(" ")) }
    var internet by remember(p) { mutableStateOf(p.internet) }
    val now = p.copy(from = from.split(' ').filter { it.isNotBlank() }, exit = exit, exitGroups = groups.split(' ').filter { it.isNotBlank() }, internet = internet)
    val plain = ListItemDefaults.colors(containerColor = Color.Transparent)
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(p.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.linked_names, p.domain.ifEmpty { "?" }, p.mesh), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.linked_shared, p.share.joinToString(", ").ifEmpty { stringResource(R.string.nothing) }))
                OutlinedButton(onClick = { onShared(p.name) }) { Text(stringResource(R.string.linked_change_shared)) }
                if (p.caMark.isNotEmpty()) {
                    Text(stringResource(R.string.linked_ca, p.caMark, p.caWhy), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                } else if (p.caWhy.isNotEmpty()) {
                    // not taken here: why, as the page says it
                    Text(stringResource(R.string.linked_ca_not, p.caWhy), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    from, { from = it }, Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text(stringResource(R.string.linked_from)) },
                    supportingText = { Text(stringResource(R.string.linked_from_what, p.name)) },
                    enabled = !busy, singleLine = true,
                )
            }
            ListItem(
                modifier = Modifier.turns(exit, enabled = !busy, onChange = { exit = it }),
                headlineContent = { Text(stringResource(R.string.linked_exit, p.name)) },
                supportingContent = { Text(stringResource(R.string.linked_exit_what)) },
                trailingContent = { Switch(checked = exit, onCheckedChange = null, enabled = !busy) },
                colors = plain,
            )
            if (exit) {
                OutlinedTextField(
                    groups, { groups = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    label = { Text(stringResource(R.string.linked_exit_groups)) },
                    supportingText = { Text(stringResource(R.string.linked_exit_groups_what)) },
                    enabled = !busy, singleLine = true,
                )
            }
            ListItem(
                modifier = Modifier.turns(internet, enabled = !busy, onChange = { internet = it }),
                headlineContent = { Text(stringResource(R.string.linked_internet, p.name)) },
                supportingContent = { Text(stringResource(R.string.linked_internet_what)) },
                trailingContent = { Switch(checked = internet, onCheckedChange = null, enabled = !busy) },
                colors = plain,
            )
            Button(onClick = { onSave(now) }, enabled = !busy && now != p, modifier = Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.save)) }
        }
    }
}
