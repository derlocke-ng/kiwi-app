package io.github.derlocke_ng.kiwi.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.RekeyShown
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Recovery
import io.github.derlocke_ng.kiwi.core.Rekey
import io.github.derlocke_ng.kiwi.core.ResetSeen

/** What the screen of a lost password and recovery key does. */
internal class BothLostWays(
    val ask: () -> Unit = {},
    val confirm: () -> Unit = {},
    val stop: () -> Unit = {},
    val openStore: () -> Unit = {},
    val showKey: () -> Unit = {},
    val finish: (typed: String, password: String) -> Unit = { _, _ -> },
    val done: () -> Unit = {},
)

/** The network password and the recovery key are both lost: asked for, waited for, then both set anew on the phone that asked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BothLostScreen(reset: Shown<ResetSeen>, made: RekeyShown, ways: BothLostWays) {
    val secret = made.recovery
    if (secret != null) KeepOutOfScreenshots()
    var asking by remember { mutableStateOf<Pair<Int, () -> Unit>?>(null) }
    asking?.let { (what, then) -> ConfirmAction(what, onYes = { asking = null; then() }, onNo = { asking = null }) }
    val busy = reset.loading || made.busy
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Title(stringResource(R.string.both_lost))
        if (made.step == "done" || made.step == "both") {
            Head(if (made.step == "done") R.string.both_lost_done else R.string.both_lost_perhaps)
            made.said?.takeIf { it.isNotEmpty() }?.let { Soft(it) }
            Soft(stringResource(R.string.recovery_new_old))
            OutlinedButton(onClick = ways.done) { Text(stringResource(R.string.close)) }
            return@Column
        }
        Trouble(reset.problem, reset.detail)
        if (reset.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        val seen = reset.value ?: return@Column
        when {
            // the phone that asked sets both, once nobody has to be waited for any more
            "finish" in seen.can && !seen.closed && secret != null -> SetBoth(secret, made, ways.finish)
            "finish" in seen.can && !seen.closed -> {
                Head(if (seen.begun) R.string.both_lost_perhaps else R.string.both_lost_ready)
                Soft(stringResource(R.string.both_lost_ready_what))
                Button(onClick = ways.showKey, enabled = !busy) { Text(stringResource(R.string.rekey_show_key)) }
            }
            // its admins log in with accounts
            seen.state == "none" && "ask" !in seen.can && seen.why == "no-password" -> Soft(stringResource(R.string.both_lost_none))
            seen.state == "none" && "ask" !in seen.can -> Soft(stringResource(R.string.both_lost_admins))
            seen.closed && ("finish" in seen.can || "ask" in seen.can) -> {
                Soft(stringResource(R.string.both_lost_closed))
                Button(onClick = ways.openStore, enabled = !busy) { Text(stringResource(R.string.store_closed_open)) }
            }
            seen.state == "none" -> {
                Text(stringResource(R.string.both_lost_what))
                Soft(stringResource(R.string.both_lost_waits))
                Button(onClick = { asking = R.string.both_lost_ask_sure to ways.ask }, enabled = !busy) { Text(stringResource(R.string.both_lost_ask)) }
            }
            else -> {
                if (seen.mine) Head(R.string.both_lost_mine) else {
                    Text(stringResource(R.string.both_lost_theirs, seen.person.ifEmpty { seen.by }, seen.by), fontWeight = FontWeight.SemiBold)
                    Soft(stringResource(R.string.both_lost_not_you))
                }
                Soft(if (seen.left > 0) stringResource(R.string.both_lost_left, hours(seen.left)) else stringResource(R.string.both_lost_by_them, seen.by))
                if (seen.mine && seen.left > 0) {
                    Soft(stringResource(R.string.both_lost_second))
                    Soft(stringResource(R.string.both_lost_second_then))
                }
            }
        }
        if (seen.state != "none" && secret == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // (no louder than Stop: whoever did not expect this is not led to say yes)
                if ("confirm" in seen.can) OutlinedButton(onClick = { asking = R.string.both_lost_confirm_sure to ways.confirm }, enabled = !busy) { Text(stringResource(R.string.both_lost_confirm)) }
                // nothing is asked before Stop: whoever did not ask for it ends it at once, as on the page
                if ("stop" in seen.can) OutlinedButton(onClick = ways.stop, enabled = !busy) { Text(stringResource(R.string.both_lost_stop), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun SetBoth(secret: String, made: RekeyShown, onFinish: (typed: String, password: String) -> Unit) {
    var typed by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    KeyWrittenDown(secret, stringResource(R.string.both_lost_nothing_yet), typed) { typed = it }
    PasswordField(new, stringResource(R.string.forgot_new), !made.busy, stringResource(R.string.forgot_new_least)) { new = it }
    PasswordField(again, stringResource(R.string.forgot_again), !made.busy) { again = it }
    if (again.isNotEmpty() && !new.startsWith(again)) Text(stringResource(R.string.forgot_differ), color = MaterialTheme.colorScheme.error)
    if (made.problem != null) Trouble(made.problem, made.said) else made.said?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (made.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    Button(
        onClick = { onFinish(typed, new) },
        enabled = !made.busy && Rekey.typedRight(secret, typed) && new.trim().length >= Recovery.PASSWORD_LEAST && new == again,
    ) { Text(stringResource(R.string.both_lost_set)) }
}

@Composable
private fun Head(@StringRes text: Int) = Text(stringResource(text), fontWeight = FontWeight.SemiBold)

@Composable
private fun Soft(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun hours(seconds: Long): String =
    if (seconds < 3600) stringResource(R.string.wait_minutes, (seconds + 59) / 60) else stringResource(R.string.both_lost_hours, (seconds + 3599) / 3600)
