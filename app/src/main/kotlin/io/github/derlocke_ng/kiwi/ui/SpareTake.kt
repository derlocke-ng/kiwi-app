package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.SessionViewModel
import io.github.derlocke_ng.kiwi.core.SpareSeen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** When the spare's copy of the network is from: "22 Dec 10:12", by the phone's clock. */
internal fun copyTime(spare: SpareSeen): String =
    spare.copyAt?.let { SimpleDateFormat("d MMM HH:mm", Locale.ENGLISH).format(Date(it * 1000)) }.orEmpty()

/**
 * The control node is silent and its spare can go on in its place: asked with the control page's password, then each step
 * in the spare's words. Nothing takes over by itself: a person looked first.
 */
@Composable
internal fun TakeOverDialog(ask: SessionViewModel.TakeOver, onTake: (password: String, anyway: Boolean) -> Unit, onLater: () -> Unit) {
    KeepOutOfScreenshots()
    var password by remember { mutableStateOf("") }
    val go = { if (password.isNotEmpty() && !ask.running) onTake(password, ask.busy) }
    AlertDialog(
        onDismissRequest = { if (!ask.running) onLater() },
        title = { Text(stringResource(if (ask.running) R.string.spare_takes else R.string.spare_ask, ask.spare.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (ask.running) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(ask.step.ifEmpty { stringResource(R.string.spare_waits_for_it) })
                } else {
                    TakeOverAsk(ask, password, { password = it }, go)
                }
            }
        },
        confirmButton = {
            if (!ask.running) {
                Button(onClick = go, enabled = password.isNotEmpty()) { Text(stringResource(if (ask.busy) R.string.spare_anyway else R.string.spare_take)) }
            }
        },
        dismissButton = { TextButton(onClick = onLater) { Text(stringResource(if (ask.running) R.string.close else R.string.cancel)) } },
    )
}

/** What is asked before a takeover, without its window: pictures cannot be drawn of a field in one. */
@Composable
internal fun TakeOverAsk(ask: SessionViewModel.TakeOver, password: String, onPassword: (String) -> Unit, go: () -> Unit) {
    Text(stringResource(R.string.spare_copy, copyTime(ask.spare)))
    Text(stringResource(R.string.spare_old_one), color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
        value = password,
        onValueChange = onPassword,
        label = { Text(stringResource(R.string.spare_password)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { go() }),
        modifier = Modifier.fillMaxWidth(),
    )
    // its own window, over the line that says the control node is silent: said here too
    // busy: one sentence of what it means, and the control node's own words of what it does under it
    if (ask.busy) {
        Text(stringResource(R.string.spare_anyway_what), color = MaterialTheme.colorScheme.error)
        ask.problem?.second?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    } else {
        ask.problem?.let { (p, detail) -> CompositionLocalProvider(LocalSilent provides false) { Trouble(p, detail) } }
    }
}
