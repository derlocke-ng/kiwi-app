package io.github.derlocke_ng.kiwi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.FirstRunState
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.BackupAt
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.Recovery
import io.github.derlocke_ng.kiwi.core.controllerNameFrom
import io.github.derlocke_ng.kiwi.core.isControllerName

/** What of a refusal belongs to the second page, this phone's; everything else to the first. */
private val OF_THE_PHONE = setOf("controller-name", "controller-key", "controller-refused", "setup-busy", "")
private val OF_THE_KEY = setOf("not-a-recovery-key", "copy-key-wrong", "copy-needs-passphrase")
private val OF_THE_MACHINE = setOf("copy-address", "copy-unreachable", "copy-none")
private val OF_THE_URL = setOf("offsite-address", "offsite-unreachable", "offsite-none", "offsite-answer", "offsite-host-key")

/** What an offsite address looks like, by where the storage is. */
private val OFFSITE_KINDS = listOf(
    R.string.offsite_hetzner to "sftp://u12345.your-storagebox.de:23/kiwi",
    R.string.offsite_nextcloud to "https://HOST/remote.php/dav/files/USER/kiwi",
    R.string.offsite_webdav to "https://HOST/PATH",
    R.string.offsite_sftp to "sftp://HOST:PORT/FOLDER",
)

/**
 * A network back from a backup the first machine fetches itself (kiwi-server's `/api/setup/fetch` and `offsite`): from
 * another machine of the network, whose password stays, or ([offsite]) from its offsite storage, with a new one.
 * An SFTP server is compared by a person before its password is sent. [onFile]: the way with a file, where a backup
 * without a signature can still be opened.
 */
@Composable
internal fun RestoreFetched(
    state: FirstRunState,
    model: String,
    offsite: Boolean,
    onCode: (code: String, then: () -> Unit) -> Unit,
    onFrom: (code: String, from: BackupAt, opens: String, name: String) -> Unit,
    onBack: () -> Unit,
    onFile: () -> Unit,
    onOpenPage: () -> Unit,
    onSetLock: () -> Unit,
    onStopAsking: () -> Unit,
    startAt: Int,
) {
    var page by rememberSaveable { mutableStateOf(startAt) }
    var where by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(controllerNameFrom(model)) }
    // nothing of these is kept in the saved state: they open the machine, the network and its storage
    var code by remember { mutableStateOf("") }
    var opens by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    // the host key a person compared, for the address typed now
    var hostKey by remember(where) { mutableStateOf("") }
    var notIt by remember(state.hostKeys) { mutableStateOf(false) }
    val from = if (offsite) BackupAt.Offsite(where, user, password, newPassword, hostKey) else BackupAt.Machine(where, password)

    LaunchedEffect(state.wrong) {
        if ("offsite-host-key" in state.wrong) hostKey = ""
        if (state.wrong.keys.any { it !in OF_THE_PHONE && !(offsite && it == "password") }) page = 0
    }
    LaunchedEffect(Unit) { if (page > startAt && code.isEmpty()) page = 0 }
    KeepOutOfScreenshots()
    val comparing = state.hostKeys.isNotEmpty() && hostKey.isEmpty() && !notIt && !state.busy
    BackHandler(enabled = !state.busy) { if (comparing) notIt = true else if (page > 0) page = 0 else onBack() }
    if (comparing) {
        SameServer(where, state.hostKeys, onNo = { notIt = true }) { hostKey = it; page = 1 }
        return
    }
    if (state.asking) {
        Asking(onStopAsking)
        return
    }
    Page {
        LinearProgressIndicator(progress = { (page + 1f) / 2 }, modifier = Modifier.fillMaxWidth())
        fun wrong(of: Set<String>) = state.wrong.entries.firstOrNull { it.key in of }?.value
        if (page == 0) {
            Text(stringResource(if (offsite) R.string.restore_offsite else R.string.restore_machine), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(if (offsite) R.string.restore_offsite_needs else R.string.restore_machine_needs), color = MaterialTheme.colorScheme.onSurfaceVariant)
            CodeField(code, state.wrong["code"], !state.busy, R.string.restore_code_what) { code = it }
            if (offsite) {
                OffsiteAddress(where, wrong(OF_THE_URL), !state.busy) { where = it }
                Plain(user, R.string.restore_user, wrong(setOf("offsite-user")), !state.busy) { user = it }
                PasswordField(password, stringResource(R.string.restore_offsite_password), !state.busy) { password = it }
            } else {
                Plain(where, R.string.restore_address, wrong(OF_THE_MACHINE), !state.busy, R.string.restore_address_what, KeyboardType.Uri) { where = it }
                PasswordField(password, stringResource(R.string.restore_network_password), !state.busy, stringResource(R.string.restore_network_password_what)) { password = it }
            }
            val said = wrong(setOf("offsite-login", "copy-login-refused")) ?: if (offsite) null else state.wrong["password"]
            if (said != null) Text(said, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            RecoveryKeyField(opens, wrong(OF_THE_KEY), !state.busy) { opens = it }
        } else {
            Text(stringResource(if (offsite) R.string.first_last else R.string.restore_phone), style = MaterialTheme.typography.headlineMedium)
            if (offsite) {
                PhoneAndPassword(
                    name, state.wrong["controller-name"], { name = it },
                    newPassword, state.wrong["password"], { newPassword = it },
                    again, { again = it }, !state.busy, R.string.restore_password,
                )
            } else {
                PhoneName(name, state.wrong["controller-name"], !state.busy) { name = it }
                if (password.isNotEmpty()) Text(stringResource(R.string.restore_password_stays), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if ("unsigned-copy" in state.wrong) {
            Text(stringResource(R.string.restore_fetched_unsigned), color = MaterialTheme.colorScheme.error)
            if (offsite) Text(stringResource(R.string.restore_fetched_unsigned_where), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onFile) { Text(stringResource(R.string.restore_from_file)) }
        }
        // what belongs to no field
        val atFields = OF_THE_KEY + OF_THE_MACHINE + OF_THE_URL + setOf("code", "password", "offsite-user", "offsite-login", "copy-login-refused", "controller-name", "unsigned-copy")
        state.wrong.filterKeys { it !in atFields }.values.forEach {
            Text(it.ifEmpty { stringResource(R.string.restore_refused) }, color = MaterialTheme.colorScheme.error)
        }
        when (state.problem) {
            Problem.NoScreenLock -> LockFirst(onSetLock)
            Problem.NoAnswer, Problem.OldControlNode -> if (page == 1 || state.problem == Problem.OldControlNode) {
                Text(stringResource(if (state.problem == Problem.NoAnswer) R.string.restore_not_known else R.string.restore_older), color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = onOpenPage) { Text(stringResource(R.string.restore_open_page)) }
            } else {
                Trouble(state.problem, state.detail)
            }
            else -> Trouble(state.problem, state.detail)
        }
        if (state.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            if (page == 1) Text(stringResource(if (offsite) R.string.restore_takes_offsite else R.string.restore_takes), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { if (page > 0) page = 0 else onBack() }, enabled = !state.busy) { Text(stringResource(R.string.back)) }
            if (page == 0) {
                Button(
                    onClick = {
                        onCode(code) {
                            // an SFTP server shows its host key first: nothing secret goes there before a person compared it
                            if (from is BackupAt.Offsite && from.unconfirmed) onFrom(code, from, opens, name) else page = 1
                        }
                    },
                    enabled = !state.busy && code.isNotBlank() && where.isNotBlank() && (!offsite || user.isNotBlank() && password.isNotEmpty()) && Recovery.looksRight(opens),
                ) { Text(stringResource(R.string.next)) }
            } else {
                Button(
                    onClick = { onFrom(code, from, opens, name) },
                    enabled = !state.busy && isControllerName(name) && (!offsite || newPassword.trim().length >= Recovery.PASSWORD_LEAST && newPassword == again),
                ) { Text(stringResource(R.string.restore_do)) }
            }
        }
    }
}

@Composable
private fun Plain(value: String, label: Int, wrong: String?, enabled: Boolean, what: Int? = null, keyboard: KeyboardType = KeyboardType.Ascii, onValue: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = { onValue(it.trim()) },
    modifier = Modifier.fillMaxWidth(),
    label = { Text(stringResource(label)) },
    supportingText = (wrong ?: what?.let { stringResource(it) })?.let { { Text(it) } },
    isError = wrong != null,
    enabled = enabled,
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false),
)

/** The offsite address, with what one looks like at the usual places. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OffsiteAddress(url: String, wrong: String?, enabled: Boolean, onUrl: (String) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(0) }
    Column {
        Plain(url, R.string.restore_offsite_url, wrong, enabled, keyboard = KeyboardType.Uri, onValue = onUrl)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OFFSITE_KINDS.forEachIndexed { i, (label, _) -> FilterChip(selected = i == kind, onClick = { kind = i }, label = { Text(stringResource(label)) }) }
        }
        Text(OFFSITE_KINDS[kind].second, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
    }
}

/** An SFTP server's host keys as it shows them now: which one its provider names, a person says. */
@Composable
private fun SameServer(url: String, keys: List<String>, onNo: () -> Unit, onYes: (String) -> Unit) {
    var one by remember(keys) { mutableStateOf(keys.first()) }
    Page {
        Text(stringResource(R.string.restore_same_server), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.restore_same_server_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(url.substringAfter("://").substringBefore('/').substringAfterLast('@'), fontWeight = FontWeight.SemiBold)
        Card(Modifier.fillMaxWidth()) {
            keys.forEachIndexed { i, key ->
                if (i > 0) HorizontalDivider()
                Row(Modifier.fillMaxWidth().clickable { one = key }.padding(end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = key == one, onClick = { one = key })
                    Column(Modifier.weight(1f)) {
                        // "SHA256:… (ED25519)": the kind above, the sum below it as the provider's page writes it
                        Text(key.substringAfterLast('(', "").removeSuffix(")"), fontWeight = FontWeight.SemiBold)
                        Text(key.substringBeforeLast(" ("), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onNo) { Text(stringResource(R.string.first_not_same)) }
            Button(onClick = { onYes(one) }) { Text(stringResource(R.string.first_same)) }
        }
    }
}

/** The connection broke while the machine restored: it goes on, and Kiwi asks it. */
@Composable
private fun Asking(onStop: () -> Unit) = Page {
    Text(stringResource(R.string.restore_asking), style = MaterialTheme.typography.headlineMedium)
    Text(stringResource(R.string.restore_asking_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
    LinearProgressIndicator(Modifier.fillMaxWidth())
    OutlinedButton(onClick = onStop) { Text(stringResource(R.string.restore_asking_stop)) }
}
