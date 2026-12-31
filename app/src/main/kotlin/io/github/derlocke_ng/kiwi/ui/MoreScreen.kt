package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.vpn.VpnSeen

/** More: who this phone is to the fleet, and how its key is unlocked. */
@Composable
fun MoreScreen(
    state: Session.In,
    can: (Lock) -> Boolean,
    onSetLock: (lock: Lock, on: Boolean, password: String?) -> Unit,
    onLock: () -> Unit,
    onPeople: () -> Unit,
    vpn: VpnSeen = VpnSeen(),
    onVpn: () -> Unit = {},
    onAbout: () -> Unit = {},
    /** Kiwi's App log: every notice since it was opened. */
    onAppLog: () -> Unit = {},
    /** Kiwi kept out of screenshots, and changing it. */
    moreNotes: Boolean = false,
    onMoreNotes: (Boolean) -> Unit = {},
    noShots: Boolean = false,
    onNoShots: (Boolean) -> Unit = {},
    /** Minutes out of sight until Kiwi locks by itself; 0 at once, below: never. */
    autoLock: Int = 5,
    onAutoLock: (Int) -> Unit = {},
    onSetScreenLock: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // which phone it is and of which network stands in the header bar, once
        Column(Modifier.padding(horizontal = 16.dp)) {
            Title(stringResource(R.string.this_phone), state.membership.name + " · " + state.membership.url.removePrefix("https://"))
        }
        // the network's areas are the page's menu (More in the bottom bar, the kiwi at the top left): one menu, not here too
        // this phone's own: what Kiwi Server keeps under its preferences
        ListItem(
            modifier = Modifier.turns(noShots, onChange = onNoShots),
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
        AppLockGroup(state, can, onSetLock, autoLock, onAutoLock, onSetScreenLock, onLock)
        ListItem(
            headlineContent = { Text(stringResource(R.string.no_screenshots)) },
            supportingContent = { Text(stringResource(R.string.no_screenshots_what)) },
            trailingContent = { Switch(checked = noShots, onCheckedChange = null) },
        )
        AreaGroup(R.string.notifications)
        ListItem(
            modifier = Modifier.turns(moreNotes, onChange = onMoreNotes),
            headlineContent = { Text(stringResource(R.string.notes_more)) },
            supportingContent = { Text(stringResource(R.string.notes_more_what)) },
            trailingContent = { Switch(checked = moreNotes, onCheckedChange = null) },
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.about)) },
            supportingContent = { Text(stringResource(R.string.version, kiwiVersion())) },
            leadingContent = { Icon(AreaIcons["help"], contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onAbout),
        )
    }
}

/** A group's word, as the menu's. */
@Composable
private fun AreaGroup(@androidx.annotation.StringRes title: Int) {
    Text(
        text = stringResource(title),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}
