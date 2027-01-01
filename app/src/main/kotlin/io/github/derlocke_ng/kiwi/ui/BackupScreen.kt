package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.BackupLook
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Act
import io.github.derlocke_ng.kiwi.core.BackupAsk
import io.github.derlocke_ng.kiwi.core.OpenBackup
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** What the screen of a backup does: opens a folder, ticks, takes files out. */
internal class BackupWays(
    val open: (ask: BackupAsk, deeper: Boolean) -> Unit = { _, _ -> },
    val cancel: () -> Unit = {},
    val tick: (at: String, ticked: Map<String, Long?>) -> Unit = { _, _ -> },
    /** The files of a question, and the name they have until the control node says it; `sized`: how much it is stood there as they were ticked. */
    val download: (path: String, q: String, label: String, sized: Boolean) -> Unit = { _, _, _, _ -> },
)

/**
 * Looking into a backup (kiwi-server's Open a backup): the page's own place, with its folder drawn by Kiwi and the bar of what
 * is ticked at the foot. Everything shown is in the view model's memory only.
 */
@Composable
internal fun BackupScreen(look: BackupLook, ways: BackupWays, place: PlaceWays, fetching: Boolean) {
    val folder = look.folders.lastOrNull()
    Column(Modifier.fillMaxSize()) {
        // (why a folder did not open stands over the one that is still there)
        if (look.problem != null) BackupTrouble(look)
        if (folder == null) {
            ScreenBar(stringResource(R.string.backups), "") {}
            if (look.asking) Opening(ways.cancel, Modifier.weight(1f))
            return@Column
        }
        if (look.asking) OpeningLine(ways.cancel)
        val acts = folder.answer.acts.orEmpty()
        val part = folder.answer.place?.objs("parts")?.firstOrNull { it.s("kind") == "files" }
        val scrolled = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        Box(Modifier.weight(1f)) {
            // each folder with its own scroll: back, it stands where it was left
            scrolled.SaveableStateProvider(folder.id) {
                PlaceScreen(
                    "backup:${folder.id}", Shown(value = folder.answer), onRead = {},
                    ways = PlaceWays(
                        act = { _, doing, then -> if (acts.containsKey(doing)) then(acts[doing]) else place.act("/backups", doing, then) },
                        send = { _, act, typed, then -> OpenBackup.askOf(act)?.let { ways.open(it, true) } ?: place.send("/backups", act, typed, then) },
                        open = place.open, replace = place.open, openUri = place.openUri, job = place.job, busy = place.busy,
                    ),
                    files = { p ->
                        PlaceFiles(p, look, busy = look.asking, onTicks = ways.tick) { q, deeper -> (acts[p.s("do")] as? Act.Send)?.let { OpenBackup.askOf(it, q) }?.let { ways.open(it, deeper) } }
                    },
                    check = false,
                )
            }
        }
        val get = part?.let { acts[it.s("get")] as? Act.Send }?.takeIf { OpenBackup.getsFiles(it) }
        val here = part?.o("here")
        val ticked = look.ticked.takeIf { here != null && look.at == here.toString() }.orEmpty()
        if (get != null && here != null && ticked.isNotEmpty()) {
            val single = ticked.size == 1 && ticked.values.first() != null
            val name = if (single) nameOf(ticked.keys.first(), part) else part.objs("crumbs").lastOrNull()?.s("label").orEmpty().ifEmpty { folder.answer.place?.s("title").orEmpty() } + ".zip"
            TickedBar(ticked, single, enabled = !fetching, onClear = { ways.tick(here.toString(), emptyMap()) }) {
                ways.download(get.path, OpenBackup.download(here, ticked.keys), OpenBackup.fileName(name), ticked.values.none { it == null })
            }
        }
    }
}

/** A folder's size is known only once the control node has looked through it: said before gigabytes come. */
@Composable
internal fun MuchDialog(much: io.github.derlocke_ng.kiwi.MuchOfBackup, onSaid: (Boolean) -> Unit) = androidx.compose.material3.AlertDialog(
    onDismissRequest = { onSaid(false) },
    title = { Text(stringResource(R.string.backup_much, fileSize(much.length))) },
    text = { Text(much.name) },
    confirmButton = { Button(onClick = { onSaid(true) }) { Text(stringResource(R.string.backup_download)) } },
    dismissButton = { OutlinedButton(onClick = { onSaid(false) }) { Text(stringResource(R.string.cancel)) } },
)

/** What a tick is called: its row's name (a shared folder's tick is its number); the tick itself where its row is on another page. */
private fun nameOf(pick: String, part: JsonObject): String =
    part.objs("rows").firstOrNull { it["pick"]?.toString() == pick }?.s("name") ?: runCatching { kotlinx.serialization.json.Json.parseToJsonElement(pick).jsonPrimitive.content }.getOrDefault("")

@Composable
private fun BackupTrouble(look: BackupLook) {
    val side = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    // the control node's own sentence, as it is
    if (look.problem == io.github.derlocke_ng.kiwi.core.Problem.Refused && !look.detail.isNullOrEmpty()) {
        Text(look.detail, side, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
    } else {
        Trouble(look.problem, look.detail, side)
    }
}

/** The seconds something is waited for: after the first few it is good to see that it goes on. */
@Composable
private fun seconds(): Int {
    var n by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); n++ } }
    return n
}

@Composable
private fun Opening(onCancel: () -> Unit, modifier: Modifier) {
    val n = seconds()
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)) {
        CircularProgressIndicator(Modifier.size(64.dp), strokeWidth = 6.dp)
        Text(stringResource(R.string.backup_opening), style = MaterialTheme.typography.titleMedium)
        if (n >= 3) Text(stringResource(R.string.wait_seconds, n), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
    }
}

/** The next folder is on its way: the one before stays, with this line over it. */
@Composable
private fun OpeningLine(onCancel: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    // most come at once: no line that only flashes up
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(400); shown = true }
    if (!shown) return
    val n = seconds()
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.backup_opening) + if (n >= 3) " " + stringResource(R.string.wait_seconds, n) else "", Modifier.weight(1f))
            OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
    }
}

/** A folder of a backup: which backup, where in it, its years and order, then what lies in it. A folder opens, a file is ticked. */
@Composable
internal fun PlaceFiles(p: JsonObject, look: BackupLook, busy: Boolean, onTicks: (at: String, ticked: Map<String, Long?>) -> Unit = { _, _ -> }, open: (q: JsonObject, deeper: Boolean) -> Unit) {
    val at = p.o("here")?.toString().orEmpty()
    val ticked = look.ticked.takeIf { look.at == at }.orEmpty()
    val rows = p.objs("rows")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // which backup: its time, and every other one of this folder
        Box(Modifier.padding(horizontal = 16.dp)) {
            Choice(p.s("day"), p.objs("days").map { Way(it.s("label"), it.s("sub"), it.b("on"), it.o("q")) }, busy) { open(it, false) }
        }
        Crumbs(p.objs("crumbs"), busy) { open(it, false) }
        val jumps = p.objs("jump")
        if (jumps.size > 1) Chips(jumps.map { Triple(it.s("label"), it.b("on"), it.o("q")) }, busy) { open(it, false) }
        if (rows.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(AreaIcons["folder"], contentDescription = null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.backup_empty), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.backup_empty_line), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }
        val tickable = rows.filter { it.picks() }.associate { it["pick"].toString() to it.bytes() }
        val on = tickable.keys.count { it in ticked }
        val sorts = p.o("sorts")
        if (tickable.isNotEmpty() || sorts != null) {
            val all = stringResource(R.string.backup_all)
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (tickable.isNotEmpty()) TriStateCheckbox(
                    when (on) { 0 -> ToggleableState.Off; tickable.size -> ToggleableState.On; else -> ToggleableState.Indeterminate },
                    onClick = { onTicks(at, if (on == tickable.size) ticked - tickable.keys else ticked + tickable) },
                    Modifier.semantics { contentDescription = all },
                )
                Text(p.s("count").ifEmpty { if (tickable.isEmpty()) "" else all }, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                // (the order matters where there is something to put in order)
                if (sorts != null && rows.size > 1) Choice(
                    stringResource(if (p.s("sort") == "name") R.string.backup_by_name else R.string.backup_by_changed),
                    listOf("changed" to R.string.backup_by_changed, "name" to R.string.backup_by_name).map { (key, label) -> Way(stringResource(label), "", p.s("sort") == key, sorts.o(key)) },
                    busy,
                ) { open(it, false) }
            }
        }
        // one boxed list for each month, its heading over it
        var month = ""
        val lists = mutableListOf<Pair<String, MutableList<JsonObject>>>()
        rows.forEach { r ->
            if (r.s("month").isNotEmpty()) month = r.s("month") else {
                if (lists.lastOrNull()?.first != month) lists += month to mutableListOf()
                lists.last().second += r
            }
        }
        lists.forEach { (heading, of) ->
            if (heading.isNotEmpty()) Text(heading, Modifier.padding(start = 20.dp, end = 16.dp, top = 12.dp), style = MaterialTheme.typography.titleSmall)
            BoxedList {
                of.forEachIndexed { i, r ->
                    if (i > 0) RowLine()
                    val pick = r["pick"]?.toString().orEmpty()
                    FileRow(r, pick in ticked, busy, onOpen = { r.o("q")?.let { open(it, true) } }) { yes ->
                        onTicks(at, if (yes) ticked + (pick to r.bytes()) else ticked - pick)
                    }
                }
            }
        }
        val before = p.o("before")
        val next = p.o("next")
        if (before != null || next != null) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(onClick = { before?.let { open(it, false) } }, Modifier.weight(1f), enabled = before != null && !busy) { Text(stringResource(R.string.backup_previous)) }
            FilledTonalButton(onClick = { next?.let { open(it, false) } }, Modifier.weight(1f), enabled = next != null && !busy) { Text(stringResource(R.string.backup_next)) }
        }
    }
}

/** A row's tick; a name that cannot be asked for has none. */
private fun JsonObject.picks(): Boolean = (this["pick"] as? JsonPrimitive)?.let { it !is kotlinx.serialization.json.JsonNull } == true

private fun JsonObject.bytes(): Long? = (this["bytes"] as? JsonPrimitive)?.longOrNull

/** One of a few ways to see a folder: its question, and whether it is the one shown. */
private class Way(val label: String, val sub: String, val on: Boolean, val q: JsonObject?)

/** A button that says what is shown and opens the others: which backup, which order. */
@Composable
private fun Choice(label: String, ways: List<Way>, busy: Boolean, open: (JsonObject) -> Unit) {
    var shown by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { shown = true }, enabled = ways.size > 1 && !busy) {
            Text(label)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, Modifier.padding(start = 8.dp).size(20.dp))
        }
        DropdownMenu(expanded = shown, onDismissRequest = { shown = false }, Modifier.heightIn(max = 420.dp)) {
            ways.forEach { w ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(w.label, fontWeight = if (w.on) FontWeight.Bold else null)
                            if (w.sub.isNotEmpty()) Text(w.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = { shown = false; if (!w.on) w.q?.let(open) },
                )
            }
        }
    }
}

/** Where in the backup: each folder above leads back to it. The deepest one is always in sight. */
@Composable
private fun Crumbs(crumbs: List<JsonObject>, busy: Boolean, open: (JsonObject) -> Unit) {
    if (crumbs.size < 2) return
    val scroll = rememberScrollState()
    LaunchedEffect(crumbs, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        crumbs.forEachIndexed { i, c ->
            if (i > 0) Icon(AreaIcons["go"], contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            val q = c.o("q")
            Text(
                c.s("label"),
                Modifier.then(if (q != null) Modifier.clickable(enabled = !busy, role = Role.Button) { open(q) } else Modifier).padding(horizontal = 8.dp, vertical = 12.dp),
                color = if (q != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (q == null) FontWeight.SemiBold else null, maxLines = 1,
            )
        }
    }
}

@Composable
private fun Chips(chips: List<Triple<String, Boolean, JsonObject?>>, busy: Boolean, open: (JsonObject) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { (label, on, q) -> FilterChip(selected = on, onClick = { if (!on) q?.let(open) }, label = { Text(label) }, enabled = !busy) }
    }
}

/** A tap opens a folder and ticks a file; a folder is ticked by its box. */
@Composable
private fun FileRow(r: JsonObject, on: Boolean, busy: Boolean, onOpen: () -> Unit, onTick: (Boolean) -> Unit) {
    val opens = r.o("q") != null
    val picks = r.picks()
    val name = r.s("name")
    val tap = when {
        opens -> Modifier.clickable(enabled = !busy, onClick = onOpen)
        picks -> Modifier.toggleable(on, role = Role.Checkbox, onValueChange = onTick)
        else -> Modifier
    }
    Row(Modifier.fillMaxWidth().then(tap).heightIn(min = 56.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        val label = stringResource(R.string.backup_select, name)
        if (picks) Checkbox(on, onCheckedChange = if (opens) onTick else null, Modifier.size(48.dp).semantics { if (opens) contentDescription = label })
        else Box(Modifier.size(48.dp))
        Icon(AreaIcons[r.s("icon")], contentDescription = null, Modifier.size(24.dp), tint = if (opens) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp)) {
            Text(name, maxLines = 2, overflow = TextOverflow.MiddleEllipsis)
            val line = listOf(r.s("changed"), r.s("size")).filter { it.isNotEmpty() }.joinToString(" · ")
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (opens) Icon(AreaIcons["go"], contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What is ticked, how much it is, and the one button it is for. */
@Composable
private fun TickedBar(ticked: Map<String, Long?>, single: Boolean, enabled: Boolean, onClear: () -> Unit, onDownload: () -> Unit) {
    val folders = ticked.values.count { it == null }
    val bytes = ticked.values.filterNotNull()
    val much = listOfNotNull(
        fileSize(bytes.sum()).takeIf { bytes.isNotEmpty() },
        pluralStringResource(R.plurals.backup_folders, folders, folders).takeIf { folders > 0 },
    ).joinToString(" · ")
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.backup_selected, ticked.size), fontWeight = FontWeight.SemiBold)
                Text(much, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = onClear) { Text(stringResource(R.string.clear)) }
            Button(onClick = onDownload, enabled = enabled) { Text(stringResource(if (single) R.string.backup_download else R.string.backup_download_zip)) }
        }
    }
}
