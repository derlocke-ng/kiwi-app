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
import io.github.derlocke_ng.kiwi.ui.theme.tone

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
    "ring-on" -> R.string.job_ring_on
    "ring-off" -> R.string.job_ring_off
    "self-unlock-on" -> R.string.job_self_unlock_on
    "self-unlock-off" -> R.string.job_self_unlock_off
    "nbde-tang" -> R.string.job_nbde_tang
    "firmware" -> R.string.job_firmware
    "firmware-now" -> R.string.job_firmware_now
    "mtu" -> R.string.job_mtu
    "move", "move-gone" -> R.string.job_move
    "switch" -> R.string.job_switch
    "rotate" -> R.string.job_rotate
    "rotate-seed" -> R.string.job_rotate_seed
    "rotate-ring" -> R.string.job_rotate_ring
    "rotate-luks" -> R.string.job_rotate_luks
    "rotate-ca" -> R.string.job_rotate_ca
    "rotate-wireguard" -> R.string.job_rotate_wireguard
    "card" -> R.string.job_card
    "build", "desk-build" -> R.string.job_build
    "boot-keys" -> R.string.job_boot_keys
    "admin-login" -> R.string.job_admin_login
    "watch" -> R.string.job_watch
    "rotate-machine-key" -> R.string.job_rotate_machine_key
    "handover" -> R.string.job_handover
    "remove" -> R.string.job_remove
    "remove-erase" -> R.string.job_remove_erase
    "nbde-bind" -> R.string.job_nbde_bind
    "at-boot" -> R.string.job_at_boot
    "unlock-away" -> R.string.job_unlock_away
    "unlock-pause" -> R.string.job_unlock_pause
    "ring-public" -> R.string.job_ring_public
    "ring-private" -> R.string.job_ring_private
    "tell-test" -> R.string.job_tell_test
    "mtu-write" -> R.string.job_mtu_write
    "start-new" -> R.string.job_start_new
    "start-anyway" -> R.string.job_start_anyway
    "backup-to" -> R.string.job_backup_to
    "prune" -> R.string.job_prune
    "self-update" -> R.string.job_self_update
    "peer-remove" -> R.string.job_peer_remove
    "address-allow" -> R.string.job_address_allow
    "boot-key-accept" -> R.string.job_boot_key_accept
    "vps-restart" -> R.string.job_vps_restart
    "vps-revert" -> R.string.job_vps_revert
    "vps-rescue" -> R.string.job_vps_rescue
    "vps-snapshot" -> R.string.job_vps_snapshot
    "doctor" -> R.string.job_doctor
    "adopt", "adopt-debian" -> R.string.job_adopt
    "router" -> R.string.job_router
    "switch-gone" -> R.string.job_switch_gone
    "remove-left" -> R.string.job_remove_left
    "old-data" -> R.string.job_old_data
    "desk-joined" -> R.string.job_desk_joined
    "erase" -> R.string.job_erase
    "export" -> R.string.job_export
    "ai-load" -> R.string.job_ai_load
    else -> null
}

/** The jobs that name no machine but what they are about: a master's WireGuard key, a Tang server. */
private val ABOUT = setOf("rotate-wireguard", "rotate-ring", "ring-on", "ring-off", "ring-public", "ring-private")

@Composable
fun actionText(action: String, hosts: List<String>, module: String? = null): String = actionWords(
    actionLabel(action, module)?.let { stringResource(it) } ?: unknownAction(action),
    // a board's SD card: its image, then the machine whose card reader holds it, as the page says it
    if (action == "card" && hosts.size == 2) hosts.joinToString(" in ")
    else hosts.ifEmpty { listOfNotNull(module?.takeIf { action in ABOUT }) }.joinToString(", "),
)

/** The words, then what they are about; where there is nothing to name, no colon stands at the end. */
internal fun actionWords(words: String, about: String): String = if (about.isEmpty()) words.trimEnd(':') else "$words $about"

/** A job of a newer control node: its name as words ("ring-private" stood there as a title until 1 Jan 2027). */
internal fun unknownAction(action: String): String = action.replace('-', ' ').replaceFirstChar { it.uppercase() }

/** A [Notice] in words: what was saved, or what a job did and how it ended. */
@Composable
internal fun noticeText(n: io.github.derlocke_ng.kiwi.Notice): String = when (n.what) {
    io.github.derlocke_ng.kiwi.Notice.What.Saved -> stringResource(R.string.notice_saved)
    io.github.derlocke_ng.kiwi.Notice.What.SavedApplying -> stringResource(R.string.notice_saved_applying)
    io.github.derlocke_ng.kiwi.Notice.What.Back -> stringResource(R.string.notice_back, n.id)
    io.github.derlocke_ng.kiwi.Notice.What.AllowedOnce -> stringResource(R.string.notice_allowed_once, n.id)
    io.github.derlocke_ng.kiwi.Notice.What.Allowed -> stringResource(R.string.notice_allowed, n.id)
    io.github.derlocke_ng.kiwi.Notice.What.Refused -> stringResource(R.string.notice_refused, n.id)
    io.github.derlocke_ng.kiwi.Notice.What.Done -> stringResource(R.string.notice_done)
    io.github.derlocke_ng.kiwi.Notice.What.Removed -> stringResource(R.string.notice_removed, n.id)
    io.github.derlocke_ng.kiwi.Notice.What.Withdrawn -> stringResource(R.string.notice_withdrawn)
    io.github.derlocke_ng.kiwi.Notice.What.Deleted -> stringResource(R.string.notice_deleted)
    io.github.derlocke_ng.kiwi.Notice.What.Muted -> stringResource(R.string.notice_muted, n.id)
    io.github.derlocke_ng.kiwi.Notice.What.Published -> stringResource(R.string.notice_published)
    io.github.derlocke_ng.kiwi.Notice.What.FullTunnel -> stringResource(R.string.notice_tunnel, n.id, stringResource(R.string.vpn_everything))
    io.github.derlocke_ng.kiwi.Notice.What.SplitTunnel -> stringResource(R.string.notice_tunnel, n.id, stringResource(R.string.vpn_network))
    io.github.derlocke_ng.kiwi.Notice.What.TookOver -> stringResource(R.string.notice_took_over, n.id)
    io.github.derlocke_ng.kiwi.Notice.What.Said -> n.id
    io.github.derlocke_ng.kiwi.Notice.What.JobEnded -> stringResource(
        R.string.notice_job, n.job?.let { actionText(it.action, it.machines, it.module) } ?: n.id, stringResource(jobState(n.state).first),
    )
}

/** How a job is, in words and in a state's color. */
fun jobState(state: String): Pair<Int, State> = when (state) {
    "ok" -> R.string.job_ok to State.Ok
    "failed" -> R.string.job_failed to State.Bad
    "running" -> R.string.job_running to State.Warn
    "waiting" -> R.string.job_waiting to State.Unknown
    // it was cut off by the control node's own restart: how it went is not known
    "restarted" -> R.string.job_restarted to State.Unknown
    "stopped" -> R.string.job_stopped to State.Warn
    "skipped" -> R.string.step_skipped to State.Bad
    "left" -> R.string.step_left to State.Unknown
    else -> R.string.job_waiting to State.Unknown
}

/** A job of the control node and its log, followed while the screen is open. */
@Composable
fun JobScreen(
    followed: Followed?,
    id: String,
    onFollow: (String) -> Unit,
    onLeave: (String) -> Unit,
    onShare: ((String) -> Unit)? = null,
    /** The log as chosen: errors, changes or all; and asking for it. */
    shownLog: Pair<String, io.github.derlocke_ng.kiwi.Shown<String>>? = null,
    onShow: (String) -> Unit = {},
    /** A stopped job again on these machines. */
    onAgain: ((action: String, hosts: List<String>) -> Unit)? = null,
    /** The same by the job itself, where the control node says what Retry runs on (kiwi-server 2.411). */
    onAgainById: ((skip: Boolean) -> Unit)? = null,
    /** Stop it while it runs (kiwi-server 676), asked first. */
    onStop: ((String) -> Unit)? = null,
) {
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
        val (word, okState) = jobState(followed?.state.orEmpty())
        // done, but a master was not told of the machine (kiwi-server 2.444): as the page, a warning with its sentence
        val said = job?.said?.takeIf { followed?.state == "ok" }.orEmpty()
        val state = if (said.isNotEmpty()) State.Warn else okState
        // in the queue: what it waits for, in the control node's words
        val waiting = followed != null && followed.state == "waiting"
        val waits = followed?.waits.orEmpty()
        val how = if (waiting && waits.isNotEmpty()) stringResource(R.string.job_waits, waits) else stringResource(word)
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(state)
            Text(
                text = listOfNotNull(how, job?.person?.takeIf { it.isNotEmpty() }, job?.user?.takeIf { it.isNotEmpty() }, whenOf(id).ifEmpty { id }).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        // a board's SD card written and read back: where the card goes now
        if (followed?.state == "ok" && job?.action == "card" && job.machines.size == 2) {
            Text(stringResource(R.string.job_card_done, job.machines[1], job.machines[0]), Modifier.padding(bottom = 8.dp), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        }
        if (said.isNotEmpty()) Text(said, Modifier.padding(bottom = 8.dp), color = State.Warn.tone().color, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        // failed: why, in the control node's sentence, above the log that ends with it
        val why = job?.error?.takeIf { followed?.state == "failed" && job?.summary?.stopped.isNullOrEmpty() }.orEmpty()
        if (why.isNotEmpty()) Text(why, Modifier.padding(bottom = 8.dp), color = State.Bad.tone().color, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        if (followed != null && !followed.ended) LinearProgressIndicator(Modifier.fillMaxWidth())
        // a job that hangs holds up every other: stopped from here, asked first
        var stopping by remember(id) { mutableStateOf(false) }
        if (onStop != null && followed != null && followed.state in setOf("running", "waiting") && job?.goesOn != true) {
            OutlinedButton(onClick = { stopping = true }, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.job_stop), color = MaterialTheme.colorScheme.error) }
        }
        if (stopping) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { stopping = false },
                title = { Text(stringResource(R.string.job_stop_ask)) },
                text = { Text(stringResource(if (waiting) R.string.job_stop_waiting else R.string.job_stop_what)) },
                confirmButton = { androidx.compose.material3.Button(onClick = { stopping = false; onStop?.invoke(id) }) { Text(stringResource(R.string.job_stop), color = MaterialTheme.colorScheme.error) } },
                dismissButton = { androidx.compose.material3.OutlinedButton(onClick = { stopping = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        if (onShare != null && followed?.ended == true) {
            OutlinedButton(onClick = { onShare(id) }) { Text(stringResource(R.string.share_log)) }
        }
        // the control node restarting (it applied its own machine): a count until it answers again
        val away = followed?.awaySince ?: 0
        if (away > 0 && job?.restartsControl == true) {
            var now by remember { mutableStateOf(android.os.SystemClock.elapsedRealtime()) }
            LaunchedEffect(away) { while (true) { now = android.os.SystemClock.elapsedRealtime(); kotlinx.coroutines.delay(1000) } }
            Text(stringResource(R.string.control_restarting, ((now - away) / 1000).coerceAtLeast(0)), Modifier.padding(vertical = 8.dp), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        } else {
            Trouble(followed?.problem, followed?.detail, Modifier.padding(vertical = 8.dp))
        }
        val summary = job?.summary
        // the control node's own word on Retry: the same job, its app and its snapshot, with its question where it asks one
        val retry = job?.retry
        if (retry != null && followed?.ended == true && onAgainById != null) {
            var asking by remember(id) { mutableStateOf(false) }
            if (asking) ConfirmAction(retry.ask, onYes = { asking = false; onAgainById(false) }, onNo = { asking = false })
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = { if (retry.ask.isNotEmpty()) asking = true else onAgainById(false) }) { Text(stringResource(R.string.job_retry)) }
                val failed = retry.hosts - retry.skip.toSet()
                if (retry.skip.isNotEmpty()) OutlinedButton(onClick = { onAgainById(true) }) { Text(stringResource(R.string.job_skip, failed.joinToString(", "))) }
            }
        }
        // what the job did on each machine, first: its state, its step, a failure in a line
        if (summary != null && summary.steps.isNotEmpty()) {
            if (summary.stopped.isNotEmpty()) Text(summary.stopped, Modifier.padding(vertical = 4.dp), color = State.Bad.tone().color, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            val open = io.github.derlocke_ng.kiwi.core.Jobs.unfinished(job, followed?.state.orEmpty())
            if (onAgain != null && !job.retrySaid && followed?.ended == true && open.isNotEmpty()) {
                val failed = summary.steps.filter { it.state == "failed" }.map { it.name }
                val left = open - failed.toSet()
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Button(onClick = { onAgain(job.action, open) }) { Text(stringResource(R.string.job_retry)) }
                    if (failed.isNotEmpty() && left.isNotEmpty()) OutlinedButton(onClick = { onAgain(job.action, left) }) { Text(stringResource(R.string.job_skip, failed.joinToString(", "))) }
                }
            }
            androidx.compose.material3.Surface(Modifier.fillMaxWidth().padding(vertical = 8.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    summary.steps.forEachIndexed { i, s ->
                        if (i > 0) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        val (word, st) = jobState(s.state)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Dot(st)
                            Column(Modifier.weight(1f)) {
                                Text(s.name, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                val line = s.error.ifEmpty { s.step }
                                if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = if (s.error.isNotEmpty()) State.Bad.tone().color else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            AdwPill(stringResource(word), when (st) { State.Ok -> "ok"; State.Bad -> "bad"; State.Warn -> "warn"; else -> "dim" })
                        }
                    }
                }
            }
        }
        // it has not begun: no log to choose from
        if (waiting && followed?.text.isNullOrEmpty()) return@Column
        // the log behind a choice: only its errors, its changes, or all of it (with a summary: none until asked)
        val shows = listOf("errors" to R.string.log_errors, "changes" to R.string.log_changes, "all" to R.string.log_all)
        var show by remember(id) { mutableStateOf(if (summary == null) "all" else "") }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            shows.forEach { (key, label) ->
                androidx.compose.material3.FilterChip(
                    selected = show == key,
                    onClick = {
                        show = if (show == key) "" else key
                        // a running job's whole log is followed as it grows; the rest is asked as chosen
                        if (show.isNotEmpty() && !(show == "all" && followed?.ended != true)) onShow(show)
                    },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        if (show.isEmpty()) return@Column
        val chosen = shownLog?.takeIf { it.first == show && !(show == "all" && followed?.ended != true) }?.second
        Trouble(chosen?.problem, chosen?.detail, Modifier.padding(vertical = 4.dp))
        Card(Modifier.fillMaxWidth().weight(1f).padding(vertical = 8.dp)) {
            SelectionContainer {
                // a phone's width: every line wraps, small and tight, without a terminal's colours and redraws
                val text = (if (chosen != null) chosen.value else followed?.text)?.ifEmpty { null }
                val shown = androidx.compose.runtime.remember(text) { text?.let(::readableLog) }
                Text(
                    text = shown ?: stringResource(if (chosen?.loading == true) R.string.loading else R.string.job_no_log),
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
        confirmButton = { androidx.compose.material3.Button(onClick = onYes) { Text(stringResource(R.string.yes)) } },
        dismissButton = { androidx.compose.material3.OutlinedButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

/** An action asked for, before it runs: what it does, in a sentence, and Yes. */
@Composable
fun ConfirmAction(@StringRes question: Int, vararg args: Any, onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        text = { Text(stringResource(question, *args)) },
        confirmButton = { androidx.compose.material3.Button(onClick = onYes) { Text(stringResource(R.string.yes)) } },
        dismissButton = { androidx.compose.material3.OutlinedButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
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
