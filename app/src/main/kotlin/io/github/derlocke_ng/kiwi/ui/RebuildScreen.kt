package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.SetupCard
import io.github.derlocke_ng.kiwi.core.StepAction

/** Remove…: what goes and what stays, and the one button that does it. */
@Composable
internal fun RemoveMachineDialog(name: String, onRemove: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(stringResource(R.string.remove_machine_title, name)) },
        text = { Text(stringResource(R.string.remove_machine_what)) },
        confirmButton = {
            Button(onClick = onRemove, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) {
                Text(stringResource(R.string.remove))
            }
        },
        dismissButton = { TextButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A machine that is lost or was replaced: its first install's steps again, as the control page's Rebuild. */
@Composable
fun RebuildScreen(
    name: String,
    cards: Shown<List<SetupCard>>?,
    onRead: () -> Unit,
    onStep: (StepAction, String) -> Unit,
    onPage: (String) -> Unit,
) {
    LaunchedEffect(name) { onRead() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Title(stringResource(R.string.rebuild) + " " + name)
            Text(stringResource(R.string.rebuild_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Trouble(cards?.problem, cards?.detail, Modifier.padding(16.dp))
        if (cards == null || (cards.loading && cards.value == null)) {
            BigLoading(Modifier.height(320.dp))
            return@Column
        }
        cards.value?.takeIf { it.isNotEmpty() }?.let { SetupSteps(it, onStep, onPage) }
    }
}
