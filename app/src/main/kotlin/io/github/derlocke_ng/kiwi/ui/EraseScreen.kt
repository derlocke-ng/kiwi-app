package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.ErasePlan
import io.github.derlocke_ng.kiwi.core.EraseRow

/**
 * Erase a person everywhere: each part of the network was asked what it keeps of the account;
 * the ticked parts delete it, then the account goes, as a job. Cannot be undone.
 */
@Composable
fun EraseScreen(
    name: String,
    plan: Shown<ErasePlan>,
    busy: Boolean,
    onRead: () -> Unit,
    /** The backup server's retention, where it is set (its settings). */
    onRetention: (machine: String) -> Unit = {},
    onErase: (parts: List<String>) -> Unit,
) {
    LaunchedEffect(name) { if (plan.value?.name != name) onRead() }
    val seen = plan.value?.takeIf { it.name == name }
    var ticked by remember(seen) { mutableStateOf(seen?.rows.orEmpty().filter { it.choosable && it.tick }.map { it.key }.toSet()) }
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking) ConfirmAction(R.string.confirm_erase, name, onYes = { asking = false; onErase(ticked.toList()) }, onNo = { asking = false })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Title(stringResource(R.string.erase_title, name))
            Text(stringResource(R.string.erase_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (plan.loading) {
            Text(stringResource(R.string.erase_asking), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }
        Trouble(plan.problem, plan.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (seen == null) return@Column
        seen.error?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        if (!seen.anything && seen.error == null) Text(stringResource(R.string.erase_nothing, name), Modifier.padding(16.dp))
        seen.rows.forEach { r ->
            ListItem(
                headlineContent = { Text("${r.label} · ${r.machine}") },
                supportingContent = { Text(said(r), color = if (r.error || r.why.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) },
                leadingContent = if (r.choosable) {
                    { Checkbox(checked = r.key in ticked, enabled = !busy, onCheckedChange = { on -> ticked = if (on) ticked + r.key else ticked - r.key }) }
                } else {
                    null
                },
            )
        }
        Text(
            listOf(
                if (seen.backups.isNotEmpty()) stringResource(R.string.erase_backups, seen.backups) else stringResource(R.string.erase_no_backups),
                stringResource(R.string.erase_audit),
            ).joinToString(" "),
            Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall,
        )
        // how long they keep it is set at that backup server
        if (seen.backups.isNotEmpty() && seen.backupsAt.isNotEmpty()) {
            OutlinedButton({ onRetention(seen.backupsAt) }, Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.erase_retention)) }
        }
        if (seen.failing.isNotEmpty()) {
            Text(stringResource(R.string.erase_failing, seen.failing.joinToString(", ")), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (seen.anything) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
            Button(
                onClick = { asking = true },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                modifier = Modifier.padding(16.dp),
            ) {
                Text(stringResource(R.string.erase_it, name))
            }
        }
    }
}

/** What a part keeps of the person, and why it is not ticked by itself. */
@Composable
private fun said(r: EraseRow): String = when {
    r.error -> stringResource(R.string.erase_no_answer)
    r.found == null -> r.what
    r.found == false -> stringResource(R.string.nothing)
    else -> listOfNotNull(
        r.what,
        when (r.why) {
            "retention" -> stringResource(R.string.erase_retention)
            "own" -> stringResource(R.string.erase_own)
            "orgs" -> stringResource(R.string.erase_orgs)
            else -> null
        },
    ).joinToString(" · ")
}
