package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import io.github.derlocke_ng.kiwi.core.ControllerRow

/**
 * The computers that manage the network, as the control page's Controllers: each with Remove,
 * never this phone; then, for one that was lost or stolen, the keys it saw replaced.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControllersScreen(
    rows: Shown<List<ControllerRow>>,
    removed: String?,
    busy: Boolean,
    onRead: () -> Unit,
    onRemove: (name: String) -> Unit,
    onRun: (action: String) -> Unit,
) {
    LaunchedEffect(Unit) { onRead() }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    removing?.let { name ->
        ConfirmAction(R.string.controller_remove_ask, name, onYes = { removing = null; onRemove(name) }, onNo = { removing = null })
    }
    var replacing by rememberSaveable { mutableStateOf<String?>(null) }
    replacing?.let { action ->
        ConfirmAction(
            if (action == "rotate") R.string.rotate_ask else R.string.rotate_seed_ask,
            onYes = { replacing = null; onRun(action) },
            onNo = { replacing = null },
        )
    }
    PullToRefreshBox(isRefreshing = rows.loading, onRefresh = onRead, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Title(stringResource(R.string.controllers))
                Text(stringResource(R.string.controllers_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Trouble(rows.problem, rows.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            removed?.let {
                Text(
                    stringResource(R.string.controller_removed, it),
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            rows.value?.forEach { c ->
                ListItem(
                    headlineContent = { Text(c.name, fontWeight = FontWeight.SemiBold) },
                    supportingContent = (if (c.me) stringResource(R.string.this_phone) else c.words).takeIf { it.isNotEmpty() }?.let { { Text(it) } },
                    trailingContent = if (c.removable) {
                        { TextButton(onClick = { removing = c.name }, enabled = !busy && !rows.loading) { Text(stringResource(R.string.remove)) } }
                    } else {
                        null
                    },
                )
            }
            Heading(R.string.lost_or_stolen)
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.lost_or_stolen_what))
                    Text(stringResource(R.string.rotate_title), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.rotate_what), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { replacing = "rotate" }, enabled = !busy) { Text(stringResource(R.string.rotate)) }
                    Text(stringResource(R.string.rotate_seed_title), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.rotate_seed_what), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { replacing = "rotate-seed" }, enabled = !busy) { Text(stringResource(R.string.rotate_seed)) }
                }
            }
        }
    }
}
