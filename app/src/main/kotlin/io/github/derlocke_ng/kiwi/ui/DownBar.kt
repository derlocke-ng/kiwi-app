package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.ApplyingBar
import io.github.derlocke_ng.kiwi.core.Down
import io.github.derlocke_ng.kiwi.core.Job
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone

/** Whether the line under the header bar says already that the control node is silent: no screen says it again. */
internal val LocalSilent = compositionLocalOf { false }

/**
 * What goes on right now, under the header bar of every screen: a machine that waits for a person, the control node
 * silent though nobody planned it (both in the colour that asks for a look); a planned restart and a job still running
 * (neutral: nothing to do). Only here, for who has Kiwi open: a planned restart is no notification (the owner, 19 Dec
 * 2026). [seenAt]: while the control node is silent, when what the screens show was read.
 */
@Composable
internal fun NowBar(
    down: List<Down> = emptyList(),
    waits: List<String> = emptyList(),
    /** PCs and laptops that wait, at home or away from it: the control node opens them, so none of them while it is silent. */
    pcs: List<io.github.derlocke_ng.kiwi.core.Wait> = emptyList(),
    onPc: (String) -> Unit = {},
    silent: Boolean = false,
    seenAt: String = "",
    running: List<Job> = emptyList(),
    /** Opened from this phone and booting on. */
    opened: List<String> = emptyList(),
    /** The machine the phone sends its password to now, and how the last one ended. */
    opening: String? = null,
    ended: Pair<String, io.github.derlocke_ng.kiwi.core.Unlocked>? = null,
    onUnlock: (String) -> Unit = {},
    onMachine: (String) -> Unit = {},
    onJob: (String) -> Unit = {},
    /** New controllers that wait for a yes: each a line, its Look opens the question again. */
    joining: List<String> = emptyList(),
    onJoining: (String) -> Unit = {},
    /** The spare control node that could go on in place of the silent one. */
    spare: io.github.derlocke_ng.kiwi.core.SpareSeen? = null,
    onSpare: () -> Unit = {},
    /** Machines that wait behind an address no master knows, and may be allowed once: each a line, its Look asks. */
    dialing: List<io.github.derlocke_ng.kiwi.core.NewAddress> = emptyList(),
    onDialing: (io.github.derlocke_ng.kiwi.core.NewAddress) -> Unit = {},
    /** A big file coming into Downloads (the download act), and how it ended. */
    fetch: io.github.derlocke_ng.kiwi.MediaFetch? = null,
    onFetchStop: () -> Unit = {},
    onFetchAgain: (io.github.derlocke_ng.kiwi.core.Act.Fetch) -> Unit = {},
    onFetchSeen: () -> Unit = {},
    /** The page's own bar of a running job (kiwi-server 1248), and where its button leads. */
    applying: ApplyingBar? = null,
    onApplying: (ApplyingBar) -> Unit = {},
) {
    Column {
        applying?.let { b -> ApplyingRow(b) { onApplying(b) } }
        fetch?.let { FetchRow(it, onFetchStop, onFetchAgain, onFetchSeen) }
        joining.forEach { name ->
            NowRow(stringResource(R.string.join_asks, name), "", warn = true, busy = false, button = stringResource(R.string.join_look) to { onJoining(name) }) { onJoining(name) }
        }
        waits.forEach { name ->
            // Unlock disk right here: whoever reads a log or fills in a form stays where they are (the owner, 20 Dec 2026)
            val under = opening == name || running.any { it.action == "unlock" && name in it.machines }
            val failed = ended?.takeIf { it.first == name }?.second
            NowRow(
                stringResource(R.string.watch_title, name),
                if (failed == null || under) "" else {
                    // (why a master keeps it back is what helps; a boot system's own words are in the list)
                    stringResource(endedOf(failed)) + (failed as? io.github.derlocke_ng.kiwi.core.Unlocked.NotSafe)?.said?.takeIf { it.isNotEmpty() }?.let { "\n" + it }.orEmpty()
                },
                warn = true, busy = under,
                button = if (under) null else stringResource(R.string.unlock_it) to { onUnlock(name) },
            ) { onMachine(name) }
        }
        pcs.forEach { pc ->
            val under = running.any { it.action == "unlock" && pc.name in it.machines }
            NowRow(
                stringResource(R.string.watch_title, pc.name), if (pc.away) stringResource(R.string.watch_away) else "", warn = true, busy = under,
                button = if (under) null else stringResource(R.string.unlock_it) to { onUnlock(pc.name) },
            ) { onPc(pc.name) }
        }
        dialing.filter { it.machine !in waits }.forEach { one ->
            NowRow(stringResource(R.string.dials_asks, one.machine), one.address, warn = true, busy = false, button = stringResource(R.string.join_look) to { onDialing(one) }) { onDialing(one) }
        }
        opened.filter { it !in waits }.forEach { NowRow(stringResource(R.string.down_starting, it), stringResource(R.string.away_opened)) }
        // planned: the restart's own line says it
        if (silent && down.none { it.control } && waits.isEmpty() && opened.isEmpty()) {
            NowRow(stringResource(R.string.away_title), if (seenAt.isEmpty()) "" else stringResource(R.string.down_seen_at, seenAt), warn = true,
                button = spare?.let { stringResource(R.string.spare_use, it.name) to onSpare })
        }
        down.filter { it.name !in waits && it.name !in opened }.forEach { d ->
            var more by rememberSaveable(d.name) { mutableStateOf(false) }
            val has = d.unlock || silent && d.control && seenAt.isNotEmpty()
            NowRow(
                stringResource(
                    when (d.why) {
                        "poweroff" -> R.string.down_off
                        "update" -> R.string.down_updating
                        else -> R.string.down_restarting
                    },
                    d.name,
                ),
                if (d.by.isEmpty()) stringResource(R.string.down_planned_at, d.time) else stringResource(R.string.down_planned, d.by, d.time),
                icon = if (!has) null else if (more) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                more = if (!more) emptyList() else listOfNotNull(
                    stringResource(R.string.down_will_wait).takeIf { d.unlock },
                    stringResource(R.string.down_seen_at, seenAt).takeIf { silent && d.control && seenAt.isNotEmpty() },
                ),
                onClick = if (has) ({ more = !more }) else null,
            )
        }
        running.filter { it.id != applying?.job }.forEach { j ->
            NowRow(actionText(j.action, j.machines, j.module), if (j.waits.isEmpty()) stringResource(jobState(j.state).first) else stringResource(R.string.job_waits, j.waits), icon = Icons.AutoMirrored.Filled.KeyboardArrowRight) { onJob(j.id) }
        }
    }
}

/**
 * The page's bar of a running job: what runs, how far, what failed, Open job; blue while it runs, red once it failed
 * (the owner, 26 Dec 2026: "I like the applying bar ... that it gets blue").
 */
@Composable
internal fun ApplyingRow(b: ApplyingBar, onGo: () -> Unit) {
    val bad = b.level == "bad"
    val back = if (bad) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val ink = if (bad) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
    Surface(color = back, contentColor = ink) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onGo)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (bad) Icon(Icons.Filled.Warning, contentDescription = null) else CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = ink)
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold)) { append(b.title) }
                        if (b.count.isNotEmpty()) append(" · " + b.count)
                        if (b.failed.isNotEmpty()) {
                            append(" · ")
                            // (on the red bar its own ink: the error colour would not stand out there)
                            withStyle(androidx.compose.ui.text.SpanStyle(color = if (bad) ink else MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)) { append(b.failed) }
                        }
                    },
                    Modifier.weight(1f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                if (b.button.isNotEmpty()) androidx.compose.material3.FilledTonalButton(onClick = onGo) { Text(b.button) }
            }
            b.fraction?.let { androidx.compose.material3.LinearProgressIndicator(progress = { it }, Modifier.fillMaxWidth(), color = ink, trackColor = ink.copy(alpha = 0.2f), drawStopIndicator = {}) }
        }
    }
}

@Composable
private fun NowRow(
    title: String,
    line: String,
    warn: Boolean = false,
    busy: Boolean = true,
    icon: ImageVector? = null,
    more: List<String> = emptyList(),
    button: Pair<String, () -> Unit>? = null,
    onClick: (() -> Unit)? = null,
) {
    val tone = State.Warn.tone().takeIf { warn }
    val ink = tone?.onContainer ?: MaterialTheme.colorScheme.onSurface
    Surface(color = tone?.container ?: MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = ink) {
        Column(
            Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = ink)
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.SemiBold)
                    if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall)
                }
                button?.let { (label, go) -> androidx.compose.material3.Button(onClick = go) { Text(label) } }
                icon?.let { Icon(it, contentDescription = null) }
            }
            more.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/**
 * A big file coming into the phone's Downloads (a board's image): how far, with Stop; then where it is, with Open with… and
 * Share… for an image writer; or what went wrong, with Again (it goes on where it stopped). ✕ puts the line away.
 */
@Composable
internal fun FetchRow(f: io.github.derlocke_ng.kiwi.MediaFetch, onStop: () -> Unit, onAgain: (io.github.derlocke_ng.kiwi.core.Act.Fetch) -> Unit, onSeen: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val bad = f.state == "failed"
    val tone = State.Bad.tone().takeIf { bad }
    val ink = tone?.onContainer ?: MaterialTheme.colorScheme.onSurface
    Surface(color = tone?.container ?: MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = ink) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                when (f.state) {
                    "running" -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = ink)
                    "failed" -> Icon(Icons.Filled.Warning, contentDescription = null, Modifier.size(20.dp))
                    else -> {}
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(
                            when (f.state) {
                                "running" -> R.string.fetch_running
                                "done", "done-own" -> if (f.ofBackup && android.os.Build.VERSION.SDK_INT < 29) R.string.fetch_saved else R.string.fetch_done
                                "stopped" -> R.string.fetch_stopped
                                else -> R.string.fetch_failed
                            },
                            f.file,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                    )
                    val line = when (f.state) {
                        "running" -> if (f.total > 0) stringResource(R.string.fetch_how_far, sizeWords(f.done), sizeWords(f.total)) else sizeWords(f.done)
                        "done" -> if (f.ofBackup) fileSize(f.total) else stringResource(if (isImage(f.file)) R.string.fetch_done_line else R.string.fetch_done_file)
                        "done-own" -> stringResource(R.string.media_fetched_own, f.file)
                        "stopped" -> stringResource(if (f.ofBackup) R.string.fetch_nothing_kept else R.string.fetch_stopped_line)
                        else -> f.said ?: if (f.problem == io.github.derlocke_ng.kiwi.core.Problem.WrongSum) stringResource(R.string.fetch_wrong_sum) else f.problem?.let { stringResource(it.text()) }.orEmpty()
                    }
                    if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall)
                }
                if (f.state != "running") {
                    androidx.compose.material3.IconButton(onClick = onSeen) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close)) }
                }
            }
            if (f.state == "running" && f.total > 0) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { (f.done.toFloat() / f.total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
                    color = ink,
                    trackColor = ink.copy(alpha = 0.2f),
                    drawStopIndicator = {},
                )
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    f.state == "running" -> androidx.compose.material3.OutlinedButton(onClick = onStop) { Text(stringResource(R.string.media_stop)) }
                    f.state == "done" && f.uri.isNotEmpty() -> {
                        androidx.compose.material3.Button(onClick = { openWith(context, f) }) { Text(stringResource(R.string.fetch_open)) }
                        androidx.compose.material3.FilledTonalButton(onClick = { shareFile(context, f) }) { Text(stringResource(R.string.fetch_share)) }
                    }
                    f.again != null -> androidx.compose.material3.FilledTonalButton(onClick = { onAgain(f.again) }) { Text(stringResource(R.string.fetch_again)) }
                }
            }
        }
    }
}

/** What the file is, by its ending, for the app that takes it: an image writer reads any of these. */
internal fun mimeOf(file: String): String = when (file.substringAfterLast('.', "").lowercase()) {
    "xz" -> "application/x-xz"
    "gz" -> "application/gzip"
    "zip" -> "application/zip"
    "zst" -> "application/zstd"
    "iso" -> "application/x-iso9660-image"
    "tar" -> "application/x-tar"
    "pdf" -> "application/pdf"
    else -> android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
}

/** Open with…: the phone's own chooser, the file lent for reading only. */
private fun openWith(context: android.content.Context, f: io.github.derlocke_ng.kiwi.MediaFetch) {
    val uri = android.net.Uri.parse(f.uri)
    val view = android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(f.file)).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(android.content.Intent.createChooser(view, f.file).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Share…: to an image writer, a file manager, another phone. */
private fun shareFile(context: android.content.Context, f: io.github.derlocke_ng.kiwi.MediaFetch) {
    val uri = android.net.Uri.parse(f.uri)
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType(mimeOf(f.file)).putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(android.content.Intent.createChooser(send, f.file).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** A disk image is written to a stick with an image writer; any other file (a CA certificate) is only kept. */
internal fun isImage(file: String): Boolean =
    file.lowercase().removeSuffix(".xz").removeSuffix(".zst").removeSuffix(".gz").substringAfterLast('.', "") in setOf("iso", "img", "raw")
