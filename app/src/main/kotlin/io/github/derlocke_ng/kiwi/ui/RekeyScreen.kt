package io.github.derlocke_ng.kiwi.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.RekeyShown
import io.github.derlocke_ng.kiwi.core.Rekey

/**
 * Rekey to hybrid, as the control page's: what happens, then the new recovery key (shown once,
 * kept out of screenshots), its last 8 characters and the control page password, then the rekey.
 */
@Composable
fun RekeyScreen(
    rekey: RekeyShown,
    joinAgain: List<String>?,
    why: String?,
    onShowKey: () -> Unit,
    onRekey: (typed: String, password: String, kiwiPassword: String?) -> Unit,
    onAskAgain: () -> Unit,
    onDone: () -> Unit,
    needsKiwiPassword: Boolean = false,
) {
    val secret = rekey.recovery
    if (secret != null) {
        val window = LocalActivity.current?.window
        DisposableEffect(window) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Title(stringResource(R.string.rekey_title))
        when (rekey.step) {
            "done" -> {
                Text(stringResource(R.string.rekey_done), fontWeight = FontWeight.SemiBold)
                if (rekey.dropped.isNotEmpty()) Text(stringResource(R.string.rekey_dropped, rekey.dropped.joinToString(", ")))
                if (rekey.locksGone) Text(stringResource(R.string.rekey_locks_gone))
                Text(stringResource(R.string.rekey_same_password), color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = onDone) { Text(stringResource(R.string.close)) }
            }
            "unknown" -> {
                Text(stringResource(R.string.rekey_unknown))
                Trouble(rekey.problem, rekey.said)
                if (rekey.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Button(onClick = onAskAgain, enabled = !rekey.busy) { Text(stringResource(R.string.rekey_ask_again)) }
            }
            else -> if (secret == null) {
                Text(stringResource(R.string.rekey_what))
                Bullet(stringResource(R.string.rekey_recovery))
                Bullet(
                    when {
                        joinAgain == null -> stringResource(R.string.rekey_others)
                        joinAgain.isEmpty() -> stringResource(R.string.rekey_nobody)
                        else -> stringResource(R.string.rekey_these, joinAgain.joinToString(", "))
                    },
                )
                Bullet(stringResource(R.string.rekey_same_password))
                Bullet(stringResource(R.string.rekey_old_stays))
                why?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(onClick = onShowKey, enabled = why == null) { Text(stringResource(R.string.rekey_show_key)) }
            } else {
                var typed by remember { mutableStateOf("") }
                var password by remember { mutableStateOf("") }
                var kiwiPassword by remember { mutableStateOf("") }
                Text(stringResource(R.string.rekey_write_down), fontWeight = FontWeight.SemiBold)
                Card(Modifier.fillMaxWidth()) {
                    Text(secret, Modifier.padding(16.dp), fontFamily = FontFamily.Monospace)
                }
                Text(stringResource(R.string.rekey_nothing_yet), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it.take(12) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.rekey_last8)) },
                    isError = typed.length >= 8 && !Rekey.typedRight(secret, typed),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.rekey_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                )
                // Kiwi's own password, where its lock is set and Kiwi was opened another way: the new key goes under it too
                if (needsKiwiPassword) {
                    OutlinedTextField(
                        value = kiwiPassword,
                        onValueChange = { kiwiPassword = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.rekey_kiwi_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    )
                }
                if (rekey.problem != null) {
                    Trouble(rekey.problem, rekey.said)
                } else {
                    rekey.said?.let { Text(it.ifEmpty { stringResource(R.string.rekey_refused) }, color = MaterialTheme.colorScheme.error) }
                }
                if (rekey.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Button(
                    onClick = { onRekey(typed, password, kiwiPassword.takeIf { needsKiwiPassword }) },
                    enabled = !rekey.busy && Rekey.typedRight(secret, typed) && password.isNotEmpty() && (!needsKiwiPassword || kiwiPassword.isNotEmpty()),
                ) { Text(stringResource(R.string.rekey_do)) }
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Text("•  $text")
}
