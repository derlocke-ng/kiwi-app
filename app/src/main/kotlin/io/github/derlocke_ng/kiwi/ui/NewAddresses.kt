package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.SessionViewModel
import io.github.derlocke_ng.kiwi.core.Dials
import io.github.derlocke_ng.kiwi.core.NewAddress
import io.github.derlocke_ng.kiwi.core.State
import java.text.DateFormat
import java.util.Date

/**
 * The machines that wait at boot behind an address no master knows, as the master says them while the control node is
 * silent: each with its address, the master's words, and Allow once where it may be (kiwi-server's docs/design/unlock-kit.md).
 */
@Composable
internal fun NewAddresses(dials: Dials, onAllow: (NewAddress) -> Unit) {
    if (dials.addresses.isEmpty()) return
    Text(stringResource(R.string.dials_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
    dials.addresses.forEach { one ->
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Dot(if (one.until != null) State.Ok else State.Warn)
                    Column(Modifier.weight(1f)) {
                        Text(one.machine, fontWeight = FontWeight.SemiBold)
                        Text(one.address, fontFamily = FontFamily.Monospace)
                    }
                }
                val until = one.until
                if (until != null) {
                    Text(stringResource(R.string.dials_allowed, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(until * 1000))), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Words(one)
                }
                if (one.may) Button(onClick = { onAllow(one) }) { Text(stringResource(R.string.dials_allow)) }
            }
        }
    }
    Silent(dials)
}

@Composable
private fun Words(one: NewAddress) = one.words.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }

/** The masters whose state is not in the answer. */
@Composable
private fun Silent(dials: Dials) {
    if (dials.silent.isNotEmpty()) {
        Text(stringResource(R.string.dials_silent, dials.silent.joinToString(", ")), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

/** The question before an address is allowed: the address to compare, what speaks for and against it, and what a yes does. */
@Composable
internal fun AllowDialog(ask: SessionViewModel.Allowing, dials: Dials?, onAllow: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(stringResource(R.string.dials_ask, ask.one.machine)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(ask.one.address, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleLarge)
                Words(ask.one)
                dials?.let { Silent(it) }
                Text(stringResource(R.string.dials_ask_what))
                if (ask.running) LinearProgressIndicator(Modifier.fillMaxWidth())
                ask.problem?.let { (p, detail) -> CompositionLocalProvider(LocalSilent provides false) { Trouble(p, detail) } }
            }
        },
        confirmButton = { Button(onClick = onAllow, enabled = !ask.running) { Text(stringResource(R.string.dials_allow)) } },
        dismissButton = { TextButton(onClick = onLater, enabled = !ask.running) { Text(stringResource(R.string.not_now)) } },
    )
}
