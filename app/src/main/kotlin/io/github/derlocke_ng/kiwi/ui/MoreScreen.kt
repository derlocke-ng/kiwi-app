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
    onDevices: (() -> Unit)? = null,
    onAccounts: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    onAccess: (() -> Unit)? = null,
    onSources: (() -> Unit)? = null,
    onLinked: (() -> Unit)? = null,
    onDisks: (() -> Unit)? = null,
    onControllers: (() -> Unit)? = null,
    onBackups: (() -> Unit)? = null,
    onRecovery: (() -> Unit)? = null,
    onHelp: (() -> Unit)? = null,
    onCompliance: (() -> Unit)? = null,
    onAbout: () -> Unit = {},
    /** Kiwi's App log: every notice since it was opened. */
    onAppLog: () -> Unit = {},
    /** Kiwi kept out of screenshots, and changing it. */
    moreNotes: Boolean = false,
    onMoreNotes: (Boolean) -> Unit = {},
    noShots: Boolean = false,
    onNoShots: (Boolean) -> Unit = {},
    /** The page's own menu (`/api/areas`) and what each area opens; null: Kiwi's list below. */
    areas: List<Pair<io.github.derlocke_ng.kiwi.core.AreaEntry, () -> Unit>>? = null,
) {
    var newPassword by rememberSaveable { mutableStateOf(false) }
    // a lock may go while another stays
    val spare = state.locks.size > 1
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // which phone it is and of which network stands in the header bar, once
        Column(Modifier.padding(horizontal = 16.dp)) {
            Title(stringResource(R.string.this_phone), state.membership.name + " · " + state.membership.url.removePrefix("https://"))
        }
        // the network's areas are the page's menu (More in the bottom bar, the kiwi at the top left): one menu, not here too
        // this phone's own: what Kiwi Server keeps under its preferences
        ListItem(
            headlineContent = { Text(stringResource(R.string.vpn)) },
            supportingContent = { Text(stringResource(if (!vpn.has) R.string.vpn_none else if (vpn.on) R.string.vpn_on else R.string.vpn_off)) },
            leadingContent = { Icon(AreaIcons["phone"], contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onVpn),
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.people)) },
            supportingContent = { Text(stringResource(R.string.people_what)) },
            leadingContent = { Icon(AreaIcons["grid"], contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onPeople),
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.app_log)) },
            supportingContent = { Text(stringResource(R.string.app_log_what)) },
            leadingContent = { Icon(AreaIcons["pulse"], contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onAppLog),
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
                        OutlinedButton(onClick = { onSetLock(Lock.Password, false, null) }, enabled = !state.busy) {
                            Text(stringResource(R.string.remove))
                        }
                    }
                    OutlinedButton(onClick = { newPassword = true }, enabled = !state.busy) {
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
        ListItem(
            headlineContent = { Text(stringResource(R.string.no_screenshots)) },
            supportingContent = { Text(stringResource(R.string.no_screenshots_what)) },
            trailingContent = { Switch(checked = noShots, onCheckedChange = onNoShots) },
        )
        Trouble(state.problem, null, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        OutlinedButton(onClick = onLock, modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.lock_now))
        }
        AreaGroup(R.string.notifications)
        ListItem(
            headlineContent = { Text(stringResource(R.string.notes_more)) },
            supportingContent = { Text(stringResource(R.string.notes_more_what)) },
            trailingContent = { Switch(checked = moreNotes, onCheckedChange = onMoreNotes) },
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.about)) },
            supportingContent = { Text(stringResource(R.string.version, kiwiVersion())) },
            leadingContent = { Icon(AreaIcons["help"], contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onAbout),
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
                androidx.compose.material3.Button(
                    onClick = { newPassword = false; onSetLock(Lock.Password, true, password) },
                    enabled = password.length >= MIN_PASSWORD && password == again,
                ) {
                    Text(stringResource(R.string.set))
                }
            },
            dismissButton = {
                androidx.compose.material3.OutlinedButton(onClick = { newPassword = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** A group's word, as the sidebar's: Access, Safety, More. */
@Composable
private fun AreaGroup(@androidx.annotation.StringRes title: Int) {
    Text(
        text = stringResource(title),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

/** An area with its line drawing; [outside]: it opens the control page itself (no JSON for it yet). */
@Composable
private fun AreaRow(icon: String, @androidx.annotation.StringRes label: Int, onClick: () -> Unit, outside: Boolean = false) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        leadingContent = { Icon(AreaIcons[icon], contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = {
            Icon(if (outside) AreaIcons["out"] else Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun AreaGroupText(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

/** An area of the control node's menu; its line drawing by name (a plain dot for one Kiwi does not know). */
@Composable
private fun AreaRowText(icon: String, label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(AreaIcons[icon], contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
