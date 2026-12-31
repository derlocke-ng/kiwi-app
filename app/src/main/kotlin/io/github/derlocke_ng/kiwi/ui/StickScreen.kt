package io.github.derlocke_ng.kiwi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.Stick

/**
 * The starter stick, asked from its screen's QR code. [code]: kept in memory only. [seen]: what it asks. [started]: the owner said
 * yes here, so what comes after silence is the installed system. [answered]: why the last yes did nothing.
 */
data class StickState(
    val code: String,
    val seen: Stick.Seen? = null,
    val busy: Boolean = false,
    val started: Boolean = false,
    val ready: Boolean = false,
    val answered: Stick.Answered? = null,
    val problem: Problem? = null,
    val detail: String? = null,
)

/**
 * What the starter stick asks, on the phone: which disk is erased, by its name, and nothing before the button is pressed. Then
 * it installs, starts the computer again, and its screen shows another code ([onScan]).
 */
@Composable
fun StickScreen(state: StickState, onYes: (Stick.Disk?) -> Unit, onAgain: () -> Unit, onScan: () -> Unit, onClose: () -> Unit) {
    BackHandler(enabled = !state.busy) { onClose() }
    val seen = state.seen
    Page {
        when {
            state.ready -> {
                Title(R.string.stick_ready)
                Text(stringResource(R.string.stick_ready_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onScan) { Text(stringResource(R.string.stick_ready_scan)) }
            }
            seen?.locked == true || state.answered == Stick.Answered.Locked -> {
                Title(R.string.stick_locked)
                // (nothing here helps before the computer started again)
                Text(stringResource(R.string.stick_locked_what))
                Button(onClick = onClose) { Text(stringResource(R.string.close)) }
            }
            state.answered == Stick.Answered.WrongCode -> {
                Title(R.string.stick_wrong_code)
                Text(stringResource(R.string.stick_wrong_code_what))
                Two({ Button(onClick = onScan) { Text(stringResource(R.string.stick_scan_again)) } }, true, onClose)
            }
            seen == null -> {
                Title(R.string.stick_title)
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Trouble(state.problem, state.detail)
                if (!state.busy) Two({ Button(onClick = onAgain) { Text(stringResource(R.string.try_again)) } }, true, onClose)
            }
            seen.asks == Stick.Asks.Works || state.started && seen.asks != Stick.Asks.Plain && seen.asks != Stick.Asks.Stopped -> {
                Title(if (seen.installs || state.started) R.string.stick_installs else R.string.stick_looks)
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if (seen.installs || state.started) Text(stringResource(R.string.stick_installs_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            seen.asks == Stick.Asks.Stopped -> {
                Title(R.string.stick_stopped)
                seen.message.forEach { Text(it.replaceFirstChar(Char::uppercase)) }
                if (seen.details.isNotEmpty()) StickSaid(seen.details)
                OutlinedButton(onClick = onAgain, enabled = !state.busy) { Text(stringResource(R.string.try_again)) }
            }
            else -> Question(state, seen, onYes, onClose)
        }
    }
}

@Composable
private fun Title(id: Int) = Text(stringResource(id), style = MaterialTheme.typography.headlineLarge)

@Composable
private fun Question(state: StickState, seen: Stick.Seen, onYes: (Stick.Disk?) -> Unit, onClose: () -> Unit) {
    // another question, another choice: nothing chosen for the one before counts for it
    var chosen by remember(seen.n) { mutableStateOf<Stick.Disk?>(null) }
    val plain = seen.asks == Stick.Asks.Plain
    Title(if (plain) R.string.stick_plain else R.string.stick_title)
    when (seen.asks) {
        Stick.Asks.Erase -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { DiskWords(seen.disks.first(), seen) } }
        Stick.Asks.Choose -> Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 8.dp).selectableGroup()) {
                for (disk in seen.disks) {
                    Row(
                        Modifier.fillMaxWidth().selectable(chosen == disk, enabled = !state.busy, role = Role.RadioButton) { chosen = disk }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = chosen == disk, onClick = null, enabled = !state.busy)
                        Column { DiskWords(disk, null) }
                    }
                }
            }
        }
        // why it cannot encrypt, in the stick's own words
        else -> seen.message.take(1).forEach { Text(it.replaceFirstChar(Char::uppercase)) }
    }
    Text(
        stringResource(if (plain) R.string.stick_plain_what else if (seen.asks == Stick.Asks.Choose) R.string.stick_erases_one else R.string.stick_erases),
        color = MaterialTheme.colorScheme.error,
    )
    if (state.answered == Stick.Answered.AnotherQuestion) Text(stringResource(R.string.stick_other_question))
    Trouble(state.problem, state.detail)
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    Two({
        Button(
            onClick = { onYes(chosen) },
            enabled = !state.busy && (seen.asks != Stick.Asks.Choose || chosen != null),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
        ) { Text(stringResource(if (plain) R.string.stick_plain_do else R.string.stick_do)) }
    }, !state.busy, onClose)
}

/** What to do, and Cancel beside it; under it where the letters are big. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Two(first: @Composable () -> Unit, enabled: Boolean, onClose: () -> Unit) =
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        first()
        OutlinedButton(onClick = onClose, enabled = enabled) { Text(stringResource(R.string.cancel)) }
    }

/** "sda  500 GB  Samsung SSD 870": its size and make first, as somebody knows it; the name Linux gives it, small. And what is on it. */
@Composable
private fun DiskWords(disk: Stick.Disk, seen: Stick.Seen?) {
    val parts = disk.label.trim().split(Regex(" {2,}"), 2)
    Text(parts.last().replace(Regex(" {2,}"), " · "), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    val holds = disk.holds.ifEmpty { seen?.message?.firstOrNull { it.startsWith(disk.label.trim()) }?.removePrefix(disk.label.trim())?.trimStart(':', ' ').orEmpty() }
    if (holds.isNotEmpty()) Text(holds.replaceFirstChar { it.uppercase() })
    if (parts.size > 1) Text(parts.first(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

/** What the installer said, word for word: folded, for whoever is asked for help. */
@Composable
private fun StickSaid(text: String) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = !open }) { Text(stringResource(if (open) R.string.hide else R.string.stick_said)) }
    if (open) androidx.compose.foundation.text.selection.SelectionContainer {
        Text(text, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
    }
}
