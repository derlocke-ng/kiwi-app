package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.RekeyShown
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Recovery
import io.github.derlocke_ng.kiwi.core.Rekey
import io.github.derlocke_ng.kiwi.core.StoreKeys

/** The forgotten network password: the recovery key, and a new one typed twice. */
@Composable
internal fun ForgottenPasswordDialog(asked: RekeyShown, onSet: (recovery: String, new: String) -> Unit, onNoKey: (() -> Unit)? = null, onDismiss: () -> Unit) {
    KeepOutOfScreenshots()
    var recovery by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!asked.busy) onDismiss() },
        title = { Text(stringResource(R.string.forgot_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ForgottenPasswordForm(asked, recovery, { recovery = it }, new, { new = it }, again) { again = it }
                // both lost: another way, which takes a day
                onNoKey?.let { OutlinedButton(onClick = it, enabled = !asked.busy) { Text(stringResource(R.string.both_lost_no_key)) } }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSet(recovery, new) },
                enabled = !asked.busy && Recovery.looksRight(recovery) && new.trim().length >= Recovery.PASSWORD_LEAST && new == again,
            ) { Text(stringResource(R.string.forgot_set)) }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss, enabled = !asked.busy) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun ForgottenPasswordForm(
    asked: RekeyShown,
    recovery: String,
    onRecovery: (String) -> Unit,
    new: String,
    onNew: (String) -> Unit,
    again: String,
    onAgain: (String) -> Unit,
) {
    OutlinedTextField(
        value = recovery,
        onValueChange = onRecovery,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.recovery_key)) },
        supportingText = { Text(stringResource(R.string.recovery_key_starts)) },
        isError = recovery.length >= 15 && !Recovery.looksRight(recovery),
        enabled = !asked.busy,
        maxLines = 4,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
    )
    PasswordField(new, stringResource(R.string.forgot_new), !asked.busy, stringResource(R.string.forgot_new_least), onNew)
    PasswordField(again, stringResource(R.string.forgot_again), !asked.busy, onChange = onAgain)
    if (again.isNotEmpty() && !new.startsWith(again)) Text(stringResource(R.string.forgot_differ), color = MaterialTheme.colorScheme.error)
    if (asked.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    Trouble(asked.problem, asked.said)
}

/** A new recovery key in place of the old one: made on this phone, shown once, taken once its last 8 characters are typed back. */
@Composable
internal fun NewRecoveryScreen(shown: RekeyShown, store: Shown<StoreKeys>, onShowKey: () -> Unit, onTake: (typed: String, password: String) -> Unit, onDone: () -> Unit) {
    val secret = shown.recovery
    if (secret != null) KeepOutOfScreenshots()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Title(stringResource(R.string.recovery_new))
        when {
            shown.step == "done" -> {
                Text(stringResource(R.string.recovery_new_done), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.recovery_new_old), color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onDone) { Text(stringResource(R.string.close)) }
            }
            // in place but not for everything yet, or no answer came: whoever throws the old one away now may have none that opens
            shown.step == "both" -> {
                Text(stringResource(R.string.recovery_new_both), fontWeight = FontWeight.SemiBold)
                shown.said?.takeIf { it.isNotEmpty() }?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                OutlinedButton(onClick = onDone) { Text(stringResource(R.string.close)) }
            }
            secret == null -> {
                Text(stringResource(R.string.recovery_new_what))
                Text(stringResource(R.string.recovery_new_old), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Trouble(store.problem, store.detail)
                if (store.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                // its kind is the store's: not known, no key is made
                Button(onClick = onShowKey, enabled = store.value != null) { Text(stringResource(R.string.rekey_show_key)) }
            }
            else -> {
                var typed by remember { mutableStateOf("") }
                var password by remember { mutableStateOf("") }
                KeyWrittenDown(secret, stringResource(R.string.recovery_new_nothing_yet), typed) { typed = it }
                PasswordField(password, stringResource(R.string.rekey_password), !shown.busy) { password = it }
                if (shown.problem != null) Trouble(shown.problem, shown.said) else shown.said?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (shown.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Button(onClick = { onTake(typed, password) }, enabled = !shown.busy && Rekey.typedRight(secret, typed) && password.isNotEmpty()) {
                    Text(stringResource(R.string.recovery_new_do))
                }
            }
        }
    }
}
