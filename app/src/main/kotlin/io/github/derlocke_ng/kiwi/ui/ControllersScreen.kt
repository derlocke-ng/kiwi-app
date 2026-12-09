package io.github.derlocke_ng.kiwi.ui

import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import io.github.derlocke_ng.kiwi.core.ControllersView
import io.github.derlocke_ng.kiwi.core.InviteOut

/**
 * The computers that manage the network, as the control page's Controllers: each with Lost or
 * stolen… and Remove…, never this phone. Rotate keys is a screen of its own, shown here only while
 * a rotation waits (kiwi-server, 9 Dec 2026: no group for a lost controller).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ControllersScreen(
    view: Shown<ControllersView>,
    removed: String?,
    busy: Boolean,
    onRead: () -> Unit,
    onRemove: (name: String) -> Unit,
    invites: List<InviteOut> = emptyList(),
    onWithdraw: (id: String) -> Unit = {},
    invitesBusy: Boolean = false,
    invitesProblem: Pair<io.github.derlocke_ng.kiwi.core.Problem?, String?> = null to null,
    store: Shown<io.github.derlocke_ng.kiwi.core.StoreKeys> = Shown(),
    onDeleteOldStore: () -> Unit = {},
    onRekey: () -> Unit = {},
    keys: io.github.derlocke_ng.kiwi.KeysShown = io.github.derlocke_ng.kiwi.KeysShown(),
    onPassword: (old: String, new: String, again: String) -> Unit = { _, _, _ -> },
    onCreateCa: () -> Unit = {},
    onSign: (key: String, days: Int) -> Unit = { _, _ -> },
    onRotateKeys: () -> Unit = {},
) {
    var creatingCa by rememberSaveable { mutableStateOf(false) }
    if (creatingCa) ConfirmAction(R.string.sshca_create_ask, onYes = { creatingCa = false; onCreateCa() }, onNo = { creatingCa = false })
    var deletingOld by rememberSaveable { mutableStateOf(false) }
    if (deletingOld) ConfirmAction(R.string.store_delete_old_ask, onYes = { deletingOld = false; onDeleteOldStore() }, onNo = { deletingOld = false })
    val rows = view
    LaunchedEffect(Unit) { onRead() }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    removing?.let { name ->
        ConfirmAction(R.string.controller_remove_ask, name, onYes = { removing = null; onRemove(name) }, onNo = { removing = null })
    }
    PullToRefreshBox(isRefreshing = rows.loading, onRefresh = onRead, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Title(stringResource(R.string.controllers))
                Text(stringResource(R.string.controllers_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Trouble(rows.problem, rows.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            // read for the first time: the big indicator, as F-Droid shows it
            if (rows.loading && rows.value == null) {
                BigLoading(Modifier.height(320.dp))
                return@Column
            }
            removed?.let {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.controller_removed, it), color = MaterialTheme.colorScheme.primary)
                    OutlinedButton(onClick = onRotateKeys) { Text(stringResource(R.string.rotate_keys) + "…") }
                }
            }
            rows.value?.rows?.forEach { c ->
                ListItem(
                    headlineContent = { Text(c.name, fontWeight = FontWeight.SemiBold) },
                    supportingContent = (if (c.me) stringResource(R.string.this_phone) else c.words).takeIf { it.isNotEmpty() }?.let { { Text(it) } },
                    trailingContent = if (c.removable) {
                        {
                            RowMenu(
                                listOf(stringResource(R.string.lost_or_stolen_menu) to onRotateKeys, stringResource(R.string.remove) + "…" to { removing = c.name }),
                                enabled = !busy && !rows.loading,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
            // the controller keys' kind, Rekey to hybrid…, the store from before the rekey: as the page's list
            store.value?.let { keys ->
                ListItem(
                    headlineContent = { Text(stringResource(R.string.store_keys), fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text(stringResource(if (keys.combined) R.string.store_keys_combined else R.string.store_keys_classic)) },
                    trailingContent = if (keys.combined) null else {
                        { OutlinedButton(onClick = onRekey, enabled = !busy) { Text(stringResource(R.string.rekey_open)) } }
                    },
                )
                if (keys.old.isNotEmpty()) {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.store_old), fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text(stringResource(R.string.store_old_what)) },
                        trailingContent = { OutlinedButton(onClick = { deletingOld = true }, enabled = !store.loading) { Text(stringResource(R.string.store_delete_old)) } },
                    )
                }
            }
            Trouble(store.problem, store.detail, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            // the invites that are out: for whom, until when; withdrawn here (never their code)
            if (invites.isNotEmpty()) {
                Heading(R.string.invites_out)
                invites.forEach { i ->
                    ListItem(
                        headlineContent = { Text(i.forWhom.ifEmpty { stringResource(R.string.invite_anyone) }) },
                        supportingContent = {
                            Text(
                                listOfNotNull(
                                    stringResource(if (i.phone) R.string.invite_phone else R.string.invite_computer),
                                    i.by.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.invite_by, it) },
                                    i.expires?.let { stringResource(R.string.invite_until, java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(it * 1000))) },
                                ).joinToString(" · "),
                            )
                        },
                        trailingContent = { OutlinedButton(onClick = { onWithdraw(i.id) }, enabled = !busy && !invitesBusy) { Text(stringResource(R.string.withdraw)) } },
                    )
                }
                Trouble(invitesProblem.first, invitesProblem.second, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            // a rotation under way: the machines still on the old keys, and Continue… to Rotate keys
            rows.value?.rotation?.let { rot ->
                val waits = (rot.pending + rot.seedPending + rot.rings.flatMap { it.pending }).distinct().sorted()
                if (waits.isNotEmpty()) {
                    Heading(R.string.rotate_keys)
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.rotate_keys_under_way), fontWeight = FontWeight.SemiBold) },
                        supportingContent = {
                            Text(
                                stringResource(R.string.rotate_keys_waits, waits.take(4).joinToString(", ")) +
                                    (if (waits.size > 4) " " + stringResource(R.string.rotate_keys_more, waits.size - 4) else ""),
                            )
                        },
                        trailingContent = { OutlinedButton(onClick = onRotateKeys) { Text(stringResource(R.string.rotate_keys_continue)) } },
                    )
                }
            }
            SshCaPart(keys, onCreate = { creatingCa = true }, onSign = onSign)
        }
    }
}

/**
 * Rotate keys, for a controller that was lost or stolen (the page's /controllers/lost): its SSH keys,
 * the service secrets and the Tang keys rotated one after the other, how far each has come with
 * "Skip X", and the control page password.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RotateKeysScreen(
    view: Shown<ControllersView>,
    busy: Boolean,
    onRead: () -> Unit,
    keys: io.github.derlocke_ng.kiwi.KeysShown = io.github.derlocke_ng.kiwi.KeysShown(),
    onPassword: (old: String, new: String, again: String) -> Unit = { _, _, _ -> },
    onRun: (action: String, host: String, ring: String) -> Unit,
) {
    val rows = view
    LaunchedEffect(Unit) { onRead() }
    // "action|machine|ring": what is asked before it runs
    var replacing by rememberSaveable { mutableStateOf<String?>(null) }
    replacing?.let { what ->
        val (action, host, ring) = what.split('|')
        ConfirmAction(
            when {
                action == "rotate-ring" && host.isNotEmpty() -> stringResource(R.string.rotate_ring_leave_ask, host)
                action == "rotate-ring" -> stringResource(R.string.rotate_ring_ask, ring)
                host.isNotEmpty() -> stringResource(if (action == "rotate") R.string.rotate_leave_ask else R.string.rotate_seed_leave_ask, host)
                else -> stringResource(if (action == "rotate") R.string.rotate_ask else R.string.rotate_seed_ask)
            },
            onYes = { replacing = null; onRun(action, host, ring) },
            onNo = { replacing = null },
        )
    }
    PullToRefreshBox(isRefreshing = rows.loading, onRefresh = onRead, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Title(stringResource(R.string.rotate_keys))
            }
            Trouble(rows.problem, rows.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            if (rows.loading && rows.value == null) {
                BigLoading(Modifier.height(320.dp))
                return@Column
            }
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.lost_or_stolen_what))
                    val rot = rows.value?.rotation
                    Text(stringResource(R.string.rotate_title), fontWeight = FontWeight.SemiBold)
                    Small(stringResource(R.string.rotate_what) + " " + since(rot?.pending, rot?.last, R.string.rotate_under_way, rot != null))
                    Button(onClick = { replacing = "rotate||" }, enabled = !busy) { Text(stringResource(R.string.rotate)) }
                    LeaveOut(rot?.pending, busy) { replacing = "rotate|$it|" }
                    Text(stringResource(R.string.rotate_seed_title), fontWeight = FontWeight.SemiBold)
                    Small(stringResource(R.string.rotate_seed_what) + " " + since(rot?.seedPending, rot?.seedLast, R.string.rotate_seed_under_way, rot != null))
                    Button(onClick = { replacing = "rotate-seed||" }, enabled = !busy) { Text(stringResource(R.string.rotate_seed)) }
                    LeaveOut(rot?.seedPending, busy) { replacing = "rotate-seed|$it|" }
                    if (!rot?.rings.isNullOrEmpty()) {
                        Text(stringResource(R.string.rotate_rings_title), fontWeight = FontWeight.SemiBold)
                        Small(stringResource(R.string.rotate_rings_what))
                        rot?.rings?.forEach { r ->
                            Text(r.name, fontWeight = FontWeight.Medium)
                            Small(
                                when {
                                    r.pending.isNotEmpty() -> stringResource(R.string.ring_under_way, r.pending.joinToString(", "))
                                    r.last != null -> stringResource(R.string.last_replaced, r.last!!.take(10))
                                    else -> stringResource(R.string.never_replaced)
                                },
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { replacing = "rotate-ring||${r.name}" }, enabled = !busy) { Text(stringResource(R.string.replace)) }
                                r.pending.forEach { n ->
                                    OutlinedButton(onClick = { replacing = "rotate-ring|$n|${r.name}" }, enabled = !busy) { Text(stringResource(R.string.leave_out, n)) }
                                }
                            }
                        }
                    }
                    // the page's last step: the control page password, changed here
                    Text(stringResource(R.string.password_title, if (rot?.rings.isNullOrEmpty()) 3 else 4), fontWeight = FontWeight.SemiBold)
                    PasswordForm(keys, onPassword)
                }
            }
        }
    }
}

@Composable
private fun Small(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)

/** Under way (who is still on the old ones), last replaced, or never; nothing from an older control node. */
@Composable
private fun since(pending: List<String>?, last: String?, @StringRes underWay: Int, known: Boolean): String = when {
    !known -> ""
    !pending.isNullOrEmpty() -> stringResource(underWay, pending.joinToString(", "))
    last != null -> stringResource(R.string.last_replaced, last.take(10))
    else -> stringResource(R.string.never_replaced)
}

/** "Leave X out" for each machine still on the old ones: gone for good, or about to be installed anew. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeaveOut(pending: List<String>?, busy: Boolean, onLeave: (String) -> Unit) {
    if (pending.isNullOrEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pending.forEach { n -> OutlinedButton(onClick = { onLeave(n) }, enabled = !busy) { Text(stringResource(R.string.leave_out, n)) } }
    }
}

/** The control page password: the current one, the new one twice. Neither is kept. */
@Composable
private fun PasswordForm(keys: io.github.derlocke_ng.kiwi.KeysShown, onPassword: (old: String, new: String, again: String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    if (keys.changed) {
        Text(stringResource(R.string.password_changed), color = MaterialTheme.colorScheme.primary)
        return
    }
    if (!open) {
        OutlinedButton(onClick = { open = true }) { Text(stringResource(R.string.password_change) + "…") }
        return
    }
    @Composable
    fun field(value: String, label: Int, onChange: (String) -> Unit) = OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
    )
    field(old, R.string.password_old) { old = it }
    field(new, R.string.password_new) { new = it }
    field(again, R.string.password_new_again) { again = it }
    keys.passwordSaid?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Button(onClick = { onPassword(old, new, again) }, enabled = !keys.busy && old.isNotEmpty() && new.length >= 12 && again.isNotEmpty()) {
        Text(stringResource(R.string.password_change))
    }
}

/**
 * The network's SSH CA, as the page's: none yet with Create…, else its fingerprint and an SSH key
 * signed for a number of days; the certificate shown once, to copy beside the key.
 */
@Composable
private fun SshCaPart(keys: io.github.derlocke_ng.kiwi.KeysShown, onCreate: () -> Unit, onSign: (key: String, days: Int) -> Unit) {
    val ca = keys.sshCa ?: return
    Heading(R.string.sshca)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Small(stringResource(R.string.sshca_what))
        if (!ca.made) {
            Text(stringResource(R.string.sshca_none))
            OutlinedButton(onClick = onCreate, enabled = !keys.busy) { Text(stringResource(R.string.sshca_create)) }
            keys.caSaid?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            return@Column
        }
        Text(stringResource(R.string.sshca_fingerprint, ca.fingerprint), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
        keys.certificate?.let { cert ->
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            Text(stringResource(R.string.sshca_signed, cert.days), color = MaterialTheme.colorScheme.primary)
            Card(Modifier.fillMaxWidth()) { Text(cert.certificate, Modifier.padding(12.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
            Button(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(cert.certificate)) }) { Text(stringResource(R.string.sshca_copy)) }
        }
        var key by rememberSaveable { mutableStateOf("") }
        var days by rememberSaveable { mutableStateOf("30") }
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.replace("\n", " ") },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.sshca_key)) },
            placeholder = { Text("ssh-ed25519 AAAA… name@computer") },
            minLines = 2,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
        )
        OutlinedTextField(
            value = days,
            onValueChange = { days = it.filter(Char::isDigit).take(3) },
            label = { Text(stringResource(R.string.sshca_days)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        keys.caSaid?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = { onSign(key, days.toInt()) },
            enabled = !keys.busy && Regex("(ssh|ecdsa|sk)-\\S+ .+").matches(key.trim()) && (days.toIntOrNull() ?: 0) in 1..365,
        ) { Text(stringResource(R.string.sshca_sign)) }
    }
}
