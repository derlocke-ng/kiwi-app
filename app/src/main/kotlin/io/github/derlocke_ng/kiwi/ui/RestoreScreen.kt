package io.github.derlocke_ng.kiwi.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.FirstRunState
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.NetworkBackup
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.Recovery
import io.github.derlocke_ng.kiwi.core.controllerNameFrom
import io.github.derlocke_ng.kiwi.core.isControllerName

/** What of a refusal belongs to the first page: the code, the file, and what opens it. */
private val OF_THE_BACKUP = setOf("code", "copy", "large", "copy-key-wrong", "passphrase-wrong", "copy-needs-passphrase")
private val OF_ITS_KEY = setOf("copy-key-wrong", "passphrase-wrong", "copy-needs-passphrase")

/** On the first machine's first page: the way to a network that was there before. */
@Composable
internal fun RestoreCard(onRestore: () -> Unit) {
    OutlinedCard(onClick = onRestore, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.restore_title), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.restore_card_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/**
 * A network back from its network backup, on a first machine (kiwi-server's `/api/setup/restore`): the backup and what
 * opens it, then this phone and a new network password. [onOpenPage]: the machine's own page, where Kiwi cannot do it.
 */
@Composable
internal fun RestoreNetwork(
    state: FirstRunState,
    model: String,
    onBackup: (Uri) -> Unit,
    onCode: (code: String, then: () -> Unit) -> Unit,
    onRestore: (code: String, opens: String, password: String, name: String, unsigned: Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenPage: () -> Unit,
    onSetLock: () -> Unit,
    /** For the pictures: the page it opens at. */
    startAt: Int = 0,
) {
    var page by rememberSaveable { mutableStateOf(startAt) }
    // nothing of these is kept in the saved state: they open the machine, the network and its control page
    var code by remember { mutableStateOf("") }
    var opens by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(controllerNameFrom(model)) }
    var asked by remember(state.wrong) { mutableStateOf("unsigned-copy" in state.wrong) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onBackup(uri) }
    val backup = state.backup
    // what was refused is said on the page it belongs to; back after Android ended Kiwi: the first page again
    LaunchedEffect(state.wrong) { if (state.wrong.keys.any { it in OF_THE_BACKUP }) page = 0 }
    LaunchedEffect(Unit) { if (page > startAt && code.isEmpty()) page = 0 }
    KeepOutOfScreenshots()
    BackHandler(enabled = !state.busy) { if (page > 0) page = 0 else onBack() }
    if (asked) {
        AlertDialog(
            onDismissRequest = { asked = false },
            title = { Text(stringResource(R.string.restore_unsigned)) },
            text = { Text(stringResource(R.string.restore_unsigned_what)) },
            confirmButton = { Button(onClick = { asked = false; onRestore(code, opens, password, name, true) }) { Text(stringResource(R.string.restore_unsigned_open)) } },
            dismissButton = { TextButton(onClick = { asked = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Page {
        LinearProgressIndicator(progress = { (page + 1f) / 2 }, modifier = Modifier.fillMaxWidth())
        if (page == 0) {
            Text(stringResource(R.string.restore_title), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.restore_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            CodeField(code, state.wrong["code"], !state.busy) { code = it }
            ChosenBackup(backup, state.wrong["copy"] ?: state.wrong["large"] ?: if (state.unread) stringResource(R.string.restore_unread) else null, !state.busy) { pick.launch(arrayOf("*/*")) }
            BackupKey(opens, backup?.older == true, state.wrong.entries.firstOrNull { it.key in OF_ITS_KEY }?.value, !state.busy) { opens = it }
        } else {
            Text(stringResource(R.string.first_last), style = MaterialTheme.typography.headlineMedium)
            PhoneAndPassword(
                name, state.wrong["controller-name"], { name = it },
                password, state.wrong["password"], { password = it },
                again, { again = it }, !state.busy, R.string.restore_password,
            )
            // what belongs to no field
            state.wrong.filterKeys { it !in OF_THE_BACKUP && it !in setOf("password", "controller-name", "unsigned-copy") }.values.forEach {
                Text(it.ifEmpty { stringResource(R.string.restore_refused) }, color = MaterialTheme.colorScheme.error)
            }
        }
        when (state.problem) {
            Problem.NoScreenLock -> LockFirst(onSetLock)
            // its answer got lost, or an older starter that restores on its page only: that page says how it stands
            Problem.NoAnswer, Problem.OldControlNode -> if (page == 1) {
                Text(stringResource(if (state.problem == Problem.NoAnswer) R.string.restore_not_known else R.string.restore_older), color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = onOpenPage) { Text(stringResource(R.string.restore_open_page)) }
            } else {
                Trouble(state.problem, state.detail)
            }
            else -> Trouble(state.problem, state.detail)
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { if (page > 0) page = 0 else onBack() }, enabled = !state.busy) { Text(stringResource(R.string.back)) }
            if (page == 0) {
                Button(
                    onClick = { onCode(code) { page = 1 } },
                    enabled = !state.busy && code.isNotBlank() && backup != null && if (backup.older) opens.isNotBlank() else Recovery.looksRight(opens),
                ) { Text(stringResource(R.string.next)) }
            } else {
                Button(
                    onClick = { onRestore(code, opens, password, name, false) },
                    enabled = !state.busy && isControllerName(name) && password.trim().length >= Recovery.PASSWORD_LEAST && password == again,
                ) { Text(stringResource(R.string.restore_do)) }
            }
        }
    }
}

/** The network backup's file: its name once chosen, and the way to choose. */
@Composable
private fun ChosenBackup(backup: NetworkBackup?, wrong: String?, enabled: Boolean, onChoose: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.restore_backup), fontWeight = FontWeight.SemiBold)
                Text(
                    wrong ?: backup?.name ?: stringResource(R.string.restore_backup_what),
                    color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = onChoose, enabled = enabled) { Text(stringResource(if (backup == null) R.string.restore_choose else R.string.restore_choose_other)) }
        }
    }
}

/** What opens the backup: the recovery key, or an [older] one's backup passphrase. */
@Composable
private fun BackupKey(opens: String, older: Boolean, wrong: String?, enabled: Boolean, onOpens: (String) -> Unit) {
    if (older) {
        PasswordField(opens, stringResource(R.string.restore_passphrase), enabled, onOpens)
        Text(
            wrong ?: stringResource(R.string.restore_passphrase_what),
            color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        return
    }
    OutlinedTextField(
        value = opens,
        onValueChange = onOpens,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.recovery_key)) },
        supportingText = { Text(wrong ?: stringResource(R.string.recovery_key_starts)) },
        isError = wrong != null || opens.length >= 15 && !Recovery.looksRight(opens),
        enabled = enabled,
        maxLines = 4,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
    )
}
