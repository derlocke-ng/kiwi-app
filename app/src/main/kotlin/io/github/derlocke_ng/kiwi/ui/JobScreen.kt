package io.github.derlocke_ng.kiwi.ui

import androidx.annotation.StringRes
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.derlocke_ng.kiwi.Followed
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.State

/** What a job does, in the page's words: a verb for each action, and a plain name for what it is not known for. */
@StringRes
fun actionLabel(action: String, module: String? = null): Int? = when (action) {
    // the same action makes a reinstall or cancels it: told apart by its module, where the control node says it
    "netboot" -> when (module) {
        null -> R.string.job_netboot_any
        "cancel" -> R.string.job_netboot_cancel
        else -> R.string.job_netboot
    }
    "apply" -> R.string.job_apply
    "plan" -> R.string.job_plan
    "update" -> R.string.job_update
    "reboot" -> R.string.job_reboot
    "poweroff" -> R.string.job_poweroff
    "status" -> R.string.job_status
    "check" -> R.string.job_check
    "backup" -> R.string.job_backup
    "save" -> R.string.job_save
    "setup" -> R.string.job_setup
    "restore" -> R.string.job_restore
    "unlock" -> R.string.job_unlock
    "wake" -> R.string.job_wake
    "service" -> R.string.job_service
    "window", "ring-window" -> R.string.job_window
    "ring-on" -> R.string.ring_on
    "ring-off" -> R.string.ring_off
    "firmware" -> R.string.job_firmware
    "firmware-now" -> R.string.job_firmware_now
    "mtu" -> R.string.job_mtu
    "move", "move-gone" -> R.string.job_move
    "switch" -> R.string.job_switch
    "rotate" -> R.string.job_rotate
    "rotate-seed" -> R.string.job_rotate_seed
    "rotate-ring" -> R.string.job_rotate_ring
    "rotate-ca" -> R.string.job_rotate_ca
    "rotate-wireguard" -> R.string.job_rotate_wireguard
    else -> null
}

@Composable
fun actionText(action: String, hosts: List<String>, module: String? = null): String =
    // a master's WireGuard key is named by its module (the job names no machine)
    listOf(actionLabel(action, module)?.let { stringResource(it) } ?: action, hosts.ifEmpty { listOfNotNull(module?.takeIf { action == "rotate-wireguard" && it.isNotEmpty() }) }.joinToString(", "))
        .filter { it.isNotEmpty() }.joinToString(" ")

/** How a job is, in words and in a state's color. */
fun jobState(state: String): Pair<Int, State> = when (state) {
    "ok" -> R.string.job_ok to State.Ok
    "failed" -> R.string.job_failed to State.Bad
    "running" -> R.string.job_running to State.Warn
    "waiting" -> R.string.job_waiting to State.Unknown
    else -> R.string.job_waiting to State.Unknown
}

/** A job of the control node and its log, followed while the screen is open. */
@Composable
fun JobScreen(followed: Followed?, id: String, onFollow: (String) -> Unit, onLeave: (String) -> Unit, onShare: ((String) -> Unit)? = null) {
    LaunchedEffect(id) { onFollow(id) }
    DisposableEffect(id) { onDispose { onLeave(id) } }
    val log = rememberScrollState()
    // with the log as it grows: to its end, unless the owner scrolled up to read
    var following by remember { mutableStateOf(true) }
    // the owner's own scrolling says whether to follow: at the end it does, above it does not
    LaunchedEffect(log) {
        snapshotFlow { log.isScrollInProgress to log.value }.collect { (moving, at) -> if (moving) following = at >= log.maxValue - 24 }
    }
    // a new piece of the log: to its end, while following
    LaunchedEffect(log) {
        snapshotFlow { log.maxValue }.collect { end -> if (following && !log.isScrollInProgress) runCatching { log.scrollTo(end) } }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val job = followed?.takeIf { it.id == id }?.job
        Title(job?.let { actionText(it.action, it.machines, it.module) } ?: id)
        val (word, state) = jobState(followed?.state.orEmpty())
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(state)
            Text(
                text = listOfNotNull(stringResource(word), job?.user?.takeIf { it.isNotEmpty() }, id).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (followed != null && !followed.ended) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (onShare != null && followed?.ended == true) {
            OutlinedButton(onClick = { onShare(id) }) { Text(stringResource(R.string.share_log)) }
        }
        Trouble(followed?.problem, followed?.detail, Modifier.padding(vertical = 8.dp))
        Card(Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp)) {
            SelectionContainer {
                // a phone's width: every line wraps, small and tight, without a terminal's colours and redraws
                val text = followed?.text?.ifEmpty { null }
                val shown = androidx.compose.runtime.remember(text) { text?.let(::readableLog) }
                Text(
                    text = shown ?: stringResource(R.string.job_no_log),
                    modifier = Modifier.fillMaxSize().verticalScroll(log).padding(horizontal = 10.dp, vertical = 8.dp),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    softWrap = true,
                )
            }
        }
    }
}

/** The same in the control node's own words (a question it made, such as the firmware updates'). */
@Composable
fun ConfirmAction(question: String, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        text = { Text(question) },
        confirmButton = { TextButton(onClick = onYes) { Text(stringResource(R.string.yes)) } },
        dismissButton = { TextButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

/** An action asked for, before it runs: what it does, in a sentence, and Yes. */
@Composable
fun ConfirmAction(@StringRes question: Int, vararg args: Any, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        text = { Text(stringResource(question, *args)) },
        confirmButton = { TextButton(onClick = onYes) { Text(stringResource(R.string.yes)) } },
        dismissButton = { TextButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * A job's log as a phone can read it: a terminal's colour codes left out, and of a line redrawn in
 * place (a progress bar's \r) only what it says last.
 */
internal fun readableLog(text: String): String =
    text.replace(Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]"), "")
        // (only \n ends a line: a lone \r redraws it, which Kotlin's lines() would split)
        .split('\n')
        .joinToString("\n") { line -> line.split('\r').lastOrNull { it.isNotBlank() } ?: "" }
