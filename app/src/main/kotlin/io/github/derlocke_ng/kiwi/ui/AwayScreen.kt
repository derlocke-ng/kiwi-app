package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.SessionViewModel.AwayMachine
import io.github.derlocke_ng.kiwi.unlock.Shows
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.core.Unlocked

/**
 * Kiwi unlocked while the control node does not answer: the unlock kit's machines, each opened from the phone
 * over the Wi-Fi, or over the VPN through a master, when its boot system waits (kiwi-server's docs/design/unlock-kit.md).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AwayScreen(
    state: Session.Away,
    machines: List<AwayMachine>,
    opening: String?,
    ended: Pair<String, Unlocked>?,
    onUnlock: (name: String) -> Unit,
    onLock: () -> Unit,
    onVpn: () -> Unit = {},
    vpnOn: Boolean = false,
    /** On, and no master answers through it. */
    vpnSilent: Boolean = false,
    /** The control node's machine where it restarts as planned; null: it just does not answer. */
    restarting: String? = null,
    /** The spare control node that could go on in its place. */
    spare: io.github.derlocke_ng.kiwi.core.SpareSeen? = null,
    onSpare: () -> Unit = {},
    /** Machines that wait behind an address no master knows, as the master says; null: nothing asked or said. */
    dials: io.github.derlocke_ng.kiwi.core.Dials? = null,
    dialsProblem: io.github.derlocke_ng.kiwi.core.Problem? = null,
    onAllow: (io.github.derlocke_ng.kiwi.core.NewAddress) -> Unit = {},
) {
    Page {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // which one waits is what the owner came for
                val waits = machines.firstOrNull { it.shows == Shows.Waits }?.name
                val opened = machines.firstOrNull { it.shows == Shows.Opened }?.name
                Text(
                    when {
                        waits != null -> stringResource(R.string.watch_title, waits)
                        opened != null -> stringResource(R.string.down_starting, opened)
                        restarting != null -> stringResource(R.string.down_restarting, restarting)
                        else -> stringResource(if (state.busy) R.string.away_asking else R.string.away_title)
                    },
                    fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.away_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
                // "does not answer" is the title already; "Is the VPN on?" was the wrong hint when it waited at boot
                if (state.problem != io.github.derlocke_ng.kiwi.core.Problem.NoAnswer) Trouble(state.problem, state.detail)
                if (state.busy || machines.any { it.shows == Shows.Opened }) LinearProgressIndicator(Modifier.fillMaxWidth())
                // no button to look: it looks by itself
                Text(stringResource(R.string.away_by_itself), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        // none that waits for its password: that one is opened first, and the control node may be it
        if (spare != null && restarting == null && machines.none { it.shows == Shows.Waits || it.shows == Shows.Opened }) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.spare_there, spare.name), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.spare_copy, copyTime(spare)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onSpare) { Text(stringResource(R.string.spare_use, spare.name)) }
                }
            }
        }
        dials?.let { NewAddresses(it, onAllow) }
        dialsProblem?.let { Trouble(it, null) }
        Text(stringResource(R.string.away_machines), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        if (machines.isEmpty()) Text(stringResource(R.string.away_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
        machines.forEach { m ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Dot(
                            when (m.shows) {
                                Shows.Waits -> State.Warn
                                Shows.Opened -> State.Ok
                                Shows.OtherKey, Shows.OldKex -> State.Bad
                                else -> State.Unknown
                            },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(m.name, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(lineOf(m)), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (m.shows == Shows.Looking || opening == m.name) CircularProgressIndicator(Modifier.padding(4.dp), strokeWidth = 2.dp)
                    }
                    // opened: its own line above says so already
                    ended?.takeIf { it.first == m.name && it.second != Unlocked.Opened }?.second?.let { e ->
                        val said = saidOf(e)
                        Text(
                            stringResource(endedOf(e)) + if (said.isNotEmpty()) "\n" + said else "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (m.shows == Shows.Waits) {
                        Button(onClick = { onUnlock(m.name) }, enabled = opening == null) { Text(stringResource(R.string.unlock_it)) }
                    }
                }
            }
        }
        VpnCard(onVpn, vpnOn, vpnSilent)
        OutlinedButton(onClick = onLock) { Text(stringResource(R.string.away_lock)) }
    }
}

private fun lineOf(m: AwayMachine): Int = when (m.shows) {
    Shows.Looking -> R.string.away_looking
    Shows.Waits -> if (m.ready) R.string.away_waits else R.string.away_waits_no_key
    Shows.Silent -> R.string.away_silent
    Shows.SilentFar -> R.string.away_silent_far
    Shows.OtherKey -> R.string.away_other_key
    Shows.OldKex -> R.string.away_old_kex
    Shows.Elsewhere -> R.string.away_elsewhere
    Shows.NeedsVpn -> R.string.away_needs_vpn
    Shows.NoKey -> R.string.away_no_key
    Shows.Opened -> R.string.away_opened
}

/** What the boot system or the master said about it; "" where there is no more. */
internal fun saidOf(e: Unlocked): String = (e as? Unlocked.Refused)?.said ?: (e as? Unlocked.NotSafe)?.said.orEmpty()

internal fun endedOf(e: Unlocked): Int = when (e) {
    Unlocked.Opened -> R.string.away_opened
    Unlocked.OtherKey -> R.string.away_other_key
    Unlocked.OldKex -> R.string.away_old_kex
    Unlocked.Silent -> R.string.away_silent
    Unlocked.NotLetIn -> R.string.away_not_let_in
    Unlocked.KeyUnread -> R.string.problem_kept_unread
    Unlocked.NoKeyOnRecord -> R.string.away_no_key
    is Unlocked.Refused -> R.string.away_refused
    is Unlocked.NotSafe -> R.string.away_not_safe
}
