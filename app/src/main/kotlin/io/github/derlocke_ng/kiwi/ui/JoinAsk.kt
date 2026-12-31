package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.JoinWait
import io.github.derlocke_ng.kiwi.core.Problem
import kotlinx.coroutines.delay

/** A key's fingerprint, large enough to compare at arm's length between two screens. */
@Composable
fun KeyPrint(fingerprint: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.medium) {
        Text(
            fingerprint,
            Modifier.padding(vertical = 14.dp, horizontal = 12.dp),
            style = MaterialTheme.typography.headlineSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * A new controller asks to join (kiwi-server 953): over every screen, the QR code that brought it included. Allow is
 * one tap, as the owner wanted joining short; the fingerprint is what makes it safe, so it stands in the middle.
 */
@Composable
fun JoinAskDialog(
    ask: JoinWait,
    busy: Boolean,
    problem: Pair<Problem, String?>?,
    onAllow: () -> Unit,
    onRefuse: () -> Unit,
    onLater: () -> Unit,
) {
    // a moment before the buttons answer: a second tap on the one before, or one meant for the screen below, is no yes
    var ready by remember(ask.key) { mutableStateOf(false) }
    LaunchedEffect(ask.key) {
        delay(700)
        ready = true
    }
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(stringResource(R.string.join_asks, ask.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.join_asks_text))
                KeyPrint(ask.fingerprint)
                if (ask.from.isNotEmpty()) Text(stringResource(R.string.join_from, ask.from), color = MaterialTheme.colorScheme.onSurfaceVariant)
                // the one clear sign that somebody else has the code
                if (ask.again) Text(stringResource(R.string.join_tried_again), color = MaterialTheme.colorScheme.error)
                problem?.let { (p, detail) -> Trouble(p, detail) }
            }
        },
        confirmButton = { Button(onClick = onAllow, enabled = ready && !busy) { Text(stringResource(R.string.join_allow)) } },
        dismissButton = {
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = onLater, enabled = !busy) { Text(stringResource(R.string.join_later)) }
                OutlinedButton(onClick = onRefuse, enabled = ready && !busy) { Text(stringResource(R.string.join_refuse)) }
            }
        },
    )
}

/**
 * Joined and allowed, and no admin has said yet whose phone this is: nothing else to see until then. [onOpenStore]: the
 * secret store is closed, so the control node cannot know whose it is; the network password opens it. [person]: somebody said whose
 * it is, and the control node knows no role of theirs (yet): after a restore it asks the accounts first. [byAccount]: no network password there.
 */
@Composable
fun NoPersonScreen(name: String, onOpenStore: (() -> Unit)? = null, onSetIt: () -> Unit = {}, person: String = "", byAccount: Boolean = false, onLock: () -> Unit) {
    if (onOpenStore != null) {
        return Page {
            Text(stringResource(R.string.store_closed_title), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.store_closed_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onOpenStore, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.store_closed_open)) }
            OutlinedButton(onClick = onLock, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.lock_now)) }
        }
    }
    Page {
        Text(stringResource(R.string.person_wait), style = MaterialTheme.typography.headlineLarge)
        Text(
            if (person.isEmpty()) stringResource(R.string.person_wait_what) else stringResource(R.string.person_wait_role, person),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.this_phone_is, name))
        androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
        // a network just restored has no other admin at hand: its network password is one, or the recovery key
        Text(stringResource(if (person.isNotEmpty()) R.string.person_wait_none else if (byAccount) R.string.person_wait_account else R.string.person_wait_self), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onSetIt, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.person_wait_page)) }
        OutlinedButton(onClick = onLock, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.lock_now)) }
    }
}
