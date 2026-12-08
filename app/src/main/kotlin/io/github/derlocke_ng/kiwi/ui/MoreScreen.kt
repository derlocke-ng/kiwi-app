package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.StoreKeys
import io.github.derlocke_ng.kiwi.vpn.VpnSeen
import io.github.derlocke_ng.kiwi.core.MIN_PASSWORD

/** More: who this phone is to the fleet, and how its key is unlocked. */
@Composable
fun MoreScreen(
    state: Session.In,
    can: (Lock) -> Boolean,
    onSetLock: (lock: Lock, on: Boolean, password: String?) -> Unit,
    onLock: () -> Unit,
    onActivity: () -> Unit,
    onPeople: () -> Unit,
    vpn: VpnSeen = VpnSeen(),
    onVpn: () -> Unit = {},
    onUpdateAll: (() -> Unit)? = null,
    starting: Boolean = false,
    onDevices: (() -> Unit)? = null,
    onAccounts: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    onAccess: (() -> Unit)? = null,
    onSources: (() -> Unit)? = null,
    onLinked: (() -> Unit)? = null,
    onComputers: (() -> Unit)? = null,
    onInvite: (() -> Unit)? = null,
    onDisks: (() -> Unit)? = null,
    onControllers: (() -> Unit)? = null,
    store: Shown<StoreKeys> = Shown(),
    onReadStore: () -> Unit = {},
    onDeleteOldStore: () -> Unit = {},
) {
    LaunchedEffect(Unit) { onReadStore() }
    var deletingOld by rememberSaveable { mutableStateOf(false) }
    if (deletingOld) ConfirmAction(R.string.store_delete_old_ask, onYes = { deletingOld = false; onDeleteOldStore() }, onNo = { deletingOld = false })
    var updating by rememberSaveable { mutableStateOf(false) }
    if (updating) ConfirmAction(R.string.confirm_update, onYes = { updating = false; onUpdateAll?.invoke() }, onNo = { updating = false })
    var newPassword by rememberSaveable { mutableStateOf(false) }
    // a lock may go while another stays
    val spare = state.locks.size > 1
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(
            text = stringResource(Destination.More.label),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
            style = MaterialTheme.typography.headlineLarge,
        )
        ListItem(
            headlineContent = { Text(state.membership.name) },
            supportingContent = { Text(state.membership.url.removePrefix("https://")) },
            overlineContent = { Text(stringResource(R.string.this_phone)) },
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.activity)) },
            supportingContent = { Text(stringResource(R.string.activity_what)) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onActivity),
        )
        if (onUpdateAll != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.job_update)) },
                supportingContent = { Text(stringResource(R.string.update_all_what)) },
                modifier = Modifier.clickable(enabled = !starting) { updating = true },
            )
        }
        if (onSettings != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_every)) },
                supportingContent = { Text(stringResource(R.string.settings_every_short)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onSettings),
            )
        }
        if (onAccess != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.access)) },
                supportingContent = { Text(stringResource(R.string.access_short)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onAccess),
            )
        }
        if (onDisks != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.unlock_picture)) },
                supportingContent = { Text(stringResource(R.string.unlock_picture_short)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onDisks),
            )
        }
        if (onComputers != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.computers)) },
                supportingContent = { Text(stringResource(R.string.computers_short)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onComputers),
            )
        }
        if (onInvite != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.invite_controller)) },
                supportingContent = { Text(stringResource(R.string.invite_controller_short)) },
                modifier = Modifier.clickable(onClick = onInvite),
            )
        }
        if (onLinked != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.linked)) },
                supportingContent = { Text(stringResource(R.string.linked_short)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onLinked),
            )
        }
        if (onSources != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.sources)) },
                supportingContent = { Text(stringResource(R.string.sources_short)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onSources),
            )
        }
        if (onAccounts != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.accounts)) },
                supportingContent = { Text(stringResource(R.string.accounts_what)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onAccounts),
            )
        }
        if (onControllers != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.controllers)) },
                supportingContent = { Text(stringResource(R.string.controllers_short)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onControllers),
            )
        }
        if (onDevices != null) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.devices)) },
                supportingContent = { Text(stringResource(R.string.devices_what)) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                modifier = Modifier.clickable(onClick = onDevices),
            )
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.vpn)) },
            supportingContent = { Text(stringResource(if (!vpn.has) R.string.vpn_none else if (vpn.on) R.string.vpn_on else R.string.vpn_off)) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onVpn),
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.people)) },
            supportingContent = { Text(stringResource(R.string.people_what)) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onPeople),
        )

        Text(
            text = stringResource(R.string.app_lock),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
        )
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val hasPassword = Lock.Password in state.locks
        ListItem(
            headlineContent = { Text(stringResource(R.string.lock_password)) },
            supportingContent = { Text(stringResource(R.string.lock_password_what)) },
            trailingContent = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (hasPassword && spare) {
                        TextButton(onClick = { onSetLock(Lock.Password, false, null) }, enabled = !state.busy) {
                            Text(stringResource(R.string.remove))
                        }
                    }
                    TextButton(onClick = { newPassword = true }, enabled = !state.busy) {
                        Text(stringResource(if (hasPassword) R.string.change else R.string.set))
                    }
                }
            },
        )
        for ((lock, what, missing) in listOf(
            Triple(Lock.Biometric, R.string.lock_biometric_what, R.string.problem_no_biometric),
            Triple(Lock.ScreenLock, R.string.lock_screen_lock_what, R.string.problem_no_screen_lock),
        )) {
            val on = lock in state.locks
            val possible = can(lock)
            ListItem(
                headlineContent = { Text(stringResource(lock.label())) },
                supportingContent = { Text(stringResource(if (on || possible) what else missing)) },
                trailingContent = {
                    Switch(
                        checked = on,
                        onCheckedChange = { onSetLock(lock, it, null) },
                        enabled = !state.busy && if (on) spare else possible,
                    )
                },
            )
        }
        store.value?.let { keys ->
            ListItem(
                headlineContent = { Text(stringResource(R.string.store_keys)) },
                supportingContent = { Text(stringResource(if (keys.combined) R.string.store_keys_combined else R.string.store_keys_classic)) },
            )
            if (keys.old.isNotEmpty()) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.store_old)) },
                    trailingContent = {
                        TextButton(onClick = { deletingOld = true }, enabled = !store.loading) { Text(stringResource(R.string.store_delete_old)) }
                    },
                )
            }
        }
        Trouble(store.problem, store.detail, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Trouble(state.problem, null, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        OutlinedButton(onClick = onLock, modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.lock_now))
        }
        val context = LocalContext.current
        val version = remember {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
        }
        Text(
            text = stringResource(R.string.version, version),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }

    if (newPassword) {
        var password by remember { mutableStateOf("") }
        var again by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newPassword = false },
            title = { Text(stringResource(R.string.lock_password)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PasswordFields(password, { password = it }, again, { again = it }, R.string.new_password, true)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { newPassword = false; onSetLock(Lock.Password, true, password) },
                    enabled = password.length >= MIN_PASSWORD && password == again,
                ) {
                    Text(stringResource(R.string.set))
                }
            },
            dismissButton = {
                TextButton(onClick = { newPassword = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
