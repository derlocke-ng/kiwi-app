package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.DownService
import io.github.derlocke_ng.kiwi.core.PageBanner
import io.github.derlocke_ng.kiwi.core.PageFact
import io.github.derlocke_ng.kiwi.core.PageWaiting
import io.github.derlocke_ng.kiwi.core.PageProblem
import io.github.derlocke_ng.kiwi.core.PageService
import io.github.derlocke_ng.kiwi.core.PageShortcut
import io.github.derlocke_ng.kiwi.core.PageTile
import io.github.derlocke_ng.kiwi.core.PageButton
import io.github.derlocke_ng.kiwi.core.NetworkMap
import io.github.derlocke_ng.kiwi.core.ServiceGroup
import io.github.derlocke_ng.kiwi.core.ServicesPage
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone

/*
 * Home, Machines and Services drawn as the control page draws them on a phone: its header bar,
 * its tiles, its cards of rows, its words. What they show comes from kiwi-server as it is.
 */

private val Side = 16.dp

/** A level of the page (ok, warn, bad; plain, dim and anything else: no colour) as a state's colours. */
internal fun levelState(level: String): State = when (level) {
    "ok" -> State.Ok
    "warn" -> State.Warn
    "bad" -> State.Bad
    else -> State.Unknown
}

/** The colour of a value in a level; plain text where the page gives none. */
@Composable
private fun levelColor(level: String): Color = if (level in setOf("ok", "warn", "bad")) levelState(level).tone().color else MaterialTheme.colorScheme.onSurface

/** The page's header bar on a phone: Check now on the left, the title and when the machines were checked in the middle, then [actions]. */
@Composable
internal fun PageBar(title: String, checked: Long?, onRefresh: () -> Unit, sub: String = "", actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onRefresh) { Icon(AreaIcons["refresh"], contentDescription = stringResource(R.string.check_now)) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (sub.isNotEmpty()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else if (checked != null) {
                runCatching { java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss").format(java.time.Instant.ofEpochSecond(checked).atZone(java.time.ZoneId.systemDefault())) }.getOrNull()?.let { clock ->
                    Text(stringResource(R.string.checked_at, clock), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        // at least as wide as Check now, so the title stays in the middle
        Row(Modifier.widthIn(min = 48.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

/** A part of the page under its title. */
@Composable
internal fun PageSection(title: String, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = Side, end = 4.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        trailing()
    }
}

/** A card of rows with lines between them, as the page's lists. */
@Composable
internal fun PageCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier.fillMaxWidth().padding(horizontal = Side),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) { Column { content() } }
}

@Composable
private fun Rows(count: Int, row: @Composable (Int) -> Unit) {
    PageCard {
        for (i in 0 until count) {
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            row(i)
        }
    }
}

/** Home's first sentence, in its level; where it counts machines with problems, a tap shows them in the table. */
@Composable
internal fun BannerCard(banner: PageBanner, onTo: (String) -> Unit = {}) {
    PageCard(Modifier.padding(top = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().let { if (banner.to.isNotEmpty()) it.clickable { onTo(banner.to) } else it }.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (banner.level) {
                "warn", "bad" -> Icon(Icons.Filled.Warning, contentDescription = null, tint = State.Warn.tone().color)
                "ok" -> Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = State.Ok.tone().color)
                else -> Unit
            }
            Text(
                banner.text,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = if (banner.level == "dim") MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (banner.to.isNotEmpty()) Icon(AreaIcons["go"], contentDescription = null)
        }
    }
}

/** The page's tiles, two in a row: a number in its level and its words. */
@Composable
internal fun TileGrid(tiles: List<PageTile>, onTo: (String) -> Unit) {
    Column(Modifier.padding(horizontal = Side, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { t ->
                    Card(
                        Modifier.weight(1f).let { if (t.to.isNotEmpty()) it.clip(RoundedCornerShape(16.dp)).clickable { onTo(t.to) } else it },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(t.value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = levelColor(t.level), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.words, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/** Overview's counts as chips under the problems (kiwi-server 1248: the tiles were big on a phone): its number in its level, then its words. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TileChips(tiles: List<PageTile>, onTo: (String) -> Unit) {
    if (tiles.isEmpty()) return
    FlowRow(Modifier.padding(horizontal = Side, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { t ->
            Card(
                Modifier.let { if (t.to.isNotEmpty()) it.clip(RoundedCornerShape(50)).clickable { onTo(t.to) } else it },
                shape = RoundedCornerShape(50),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = levelColor(t.level), maxLines = 1)
                    Text(t.words, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Home's "Services down": each with its machine's button. */
@Composable
internal fun DownServices(down: List<DownService>, onMachine: (String) -> Unit) {
    if (down.isEmpty()) return
    PageSection(stringResource(R.string.services_down))
    Rows(down.size) { i ->
        val d = down[i]
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Dot(State.Bad)
            Column(Modifier.weight(1f)) {
                Text(d.title, style = MaterialTheme.typography.bodyLarge)
                if (d.text.isNotEmpty()) Text(d.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (d.machine.isNotEmpty()) FilledTonalButton(onClick = { onMachine(d.machine) }) { Text(stringResource(R.string.open_machine, d.machine)) }
        }
    }
}

/** Home's "Problems": a machine, what it is, the page's hint, the button that helps, and the way to the machine. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PageProblems(problems: List<PageProblem>, onMachine: (String) -> Unit, onButton: (machine: String, PageButton) -> (() -> Unit)?) {
    if (problems.isEmpty()) return
    PageSection(stringResource(R.string.problems))
    Rows(problems.size) { i ->
        val p = problems[i]
        Row(
            Modifier.fillMaxWidth().let { if (p.machine.isNotEmpty()) it.clickable { onMachine(p.machine) } else it }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Dot(levelState(p.level))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (p.machine.isNotEmpty()) Text(p.machine, style = MaterialTheme.typography.bodyLarge)
                Text(p.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (p.hint.isNotEmpty()) Text("→ " + p.hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // the page's buttons that Kiwi has a way for; the others are left out, as the page's rule says
                val buttons = p.buttons.mapNotNull { b -> onButton(p.machine, b)?.let { b.label to it } }
                if (buttons.isNotEmpty()) {
                    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        buttons.forEach { (label, go) -> FilledTonalButton(onClick = go) { Text(label) } }
                    }
                }
            }
            if (p.machine.isNotEmpty()) Icon(AreaIcons["go"], contentDescription = null)
        }
    }
}

/** A card of facts: a label on the left, its value on the right. */
@Composable
internal fun Facts(title: String, facts: List<PageFact>, onTo: (String) -> Unit = {}) {
    if (facts.isEmpty()) return
    PageSection(title)
    Rows(facts.size) { i ->
        val f = facts[i]
        // a fact leads to where it is set (kiwi-server 1248)
        Row(
            Modifier.fillMaxWidth().let { if (f.to.isNotEmpty()) it.clickable { onTo(f.to) } else it }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(f.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(f.value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
            if (f.to.isNotEmpty()) Icon(AreaIcons["go"], contentDescription = null)
        }
    }
}

/** Overview's "Waiting for unlock", first after its first line: each machine with Unlock disk, and Unlock all for several. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WaitingForUnlock(waiting: List<PageWaiting>, all: PageButton?, onMachine: (String) -> Unit, onButton: (machine: String, PageButton) -> (() -> Unit)?) {
    if (waiting.isEmpty()) return
    val everyOne = all?.let { onButton("", it) }
    PageSection(stringResource(R.string.waiting_for_unlock)) {
        if (all != null && everyOne != null) OutlinedButton(onClick = everyOne) { Text(all.label) }
    }
    Rows(waiting.size) { i ->
        val w = waiting[i]
        Row(
            Modifier.fillMaxWidth().clickable { onMachine(w.machine) }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Dot(State.Warn)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(w.machine, style = MaterialTheme.typography.bodyLarge)
                if (w.text.isNotEmpty()) Text(w.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            w.buttons.mapNotNull { b -> onButton(w.machine, b)?.let { b.label to it } }.forEach { (label, go) ->
                androidx.compose.material3.Button(onClick = go) { Text(label) }
            }
        }
    }
}

/** Rows that lead on: a title, its line, the chevron (or the arrow out, for the page itself). */
@Composable
internal fun Shortcuts(title: String, shortcuts: List<PageShortcut>, onTo: (String) -> Unit, outside: (String) -> Boolean = { false }) {
    if (shortcuts.isEmpty()) return
    PageSection(title)
    Rows(shortcuts.size) { i ->
        val s = shortcuts[i]
        Row(
            Modifier.fillMaxWidth().clickable(enabled = s.to.isNotEmpty()) { onTo(s.to) }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.bodyLarge)
                if (s.text.isNotEmpty()) Text(s.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (s.to.isNotEmpty()) Icon(AreaIcons[if (outside(s.to)) "out" else "go"], contentDescription = null)
        }
    }
}

/** A word in a level, as the page's state pills. */
@Composable
internal fun LevelPill(text: String, level: String) {
    val state = levelState(level)
    val tone = state.tone()
    Text(
        text,
        Modifier.clip(RoundedCornerShape(50)).background(if (state == State.Unknown) MaterialTheme.colorScheme.surfaceContainerHighest else tone.container).padding(horizontal = 8.dp, vertical = 2.dp),
        color = if (state == State.Unknown) MaterialTheme.colorScheme.onSurfaceVariant else tone.onContainer,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
    )
}

/**
 * The Services page as the control page shows it on a phone: its tiles, then each machine with
 * its services (Up, Down or Pending, Tor, how often it answered, its ⋮ and the way to open it).
 */
@Composable
internal fun PageServices(
    page: ServicesPage,
    onTo: (String) -> Unit,
    onOpen: (url: String) -> Unit,
    onLogins: (machine: String) -> Unit,
    onCopy: (String) -> Unit,
) {
    TileGrid(page.tiles, onTo)
    page.empty?.let { (title, text) ->
        Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
    page.groups.forEach { g -> ServiceMachine(g, onTo, onOpen, onLogins, onCopy) }
    if (page.foot.isNotEmpty() || page.footLinks.isNotEmpty()) {
        Column(Modifier.padding(horizontal = Side, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (page.foot.isNotEmpty()) Text(page.foot, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            page.footLinks.forEach { l -> OutlinedButton(onClick = { onTo(l.to) }) { Text(l.label) } }
        }
    }
}

@Composable
private fun ServiceMachine(g: ServiceGroup, onTo: (String) -> Unit, onOpen: (String) -> Unit, onLogins: (String) -> Unit, onCopy: (String) -> Unit) {
    Column(Modifier.padding(start = Side, end = Side, top = 20.dp, bottom = 8.dp)) {
        Text(g.machine, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        val what = listOf(g.kind, g.hostname).filter { it.isNotEmpty() }.joinToString(" · ")
        if (what.isNotEmpty()) Text(what, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val rows = g.services.flatMap { s -> listOfNotNull<@Composable () -> Unit>({ ServiceRow(s, onTo, onOpen) }, s.onion?.let { { OnionRow(s, onCopy) } }) } +
        listOfNotNull<@Composable () -> Unit>(if (g.logins) ({ LoginsRow { onLogins(g.machine) } }) else null)
    Rows(rows.size) { i -> rows[i]() }
}

@Composable
private fun ServiceRow(s: PageService, onTo: (String) -> Unit, onOpen: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(s.title, style = MaterialTheme.typography.bodyLarge)
            val line = listOf(s.address, s.since).filter { it.isNotEmpty() }.joinToString(" · ")
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                when (s.up) {
                    true -> LevelPill(stringResource(R.string.service_up), "ok")
                    false -> LevelPill(stringResource(R.string.service_down), "bad")
                    null -> LevelPill(stringResource(R.string.service_pending), "plain")
                }
                if (s.public) LevelPill(stringResource(R.string.service_internet), "plain")
                if (s.tor) LevelPill(stringResource(R.string.service_tor), "plain")
                if (s.uptime.isNotEmpty()) Text(s.uptime, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (s.menu.isNotEmpty()) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(AreaIcons["dots"], contentDescription = stringResource(R.string.more_actions)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    s.menu.forEach { m ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(m.label)
                                    if (m.line.isNotEmpty()) Text(m.line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            onClick = { menu = false; onTo(m.to) },
                        )
                    }
                }
            }
        }
        if (s.url.startsWith("https://")) {
            IconButton(onClick = { onOpen(s.url) }) { Icon(AreaIcons["out"], contentDescription = stringResource(R.string.open_service, s.title)) }
        } else {
            Box(Modifier.size(12.dp))
        }
    }
}

/** A service's onion address: who reaches it, the address to copy (it opens only in Tor Browser). */
@Composable
private fun OnionRow(s: PageService, onCopy: (String) -> Unit) {
    val onion = s.onion ?: return
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(onion.text.ifEmpty { s.title }, style = MaterialTheme.typography.bodyMedium)
            SelectionContainer {
                Text(onion.address, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        androidx.compose.material3.OutlinedButton(onClick = { onCopy(onion.address) }) { Text(stringResource(R.string.copy)) }
    }
}

@Composable
private fun LoginsRow(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.logins), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(AreaIcons["go"], contentDescription = null)
    }
}

/** The header row of a table on the page (MACHINE, STATE, BACKUP), small and in capitals. */
@Composable
internal fun TableHead(vararg columns: Pair<String, Float>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        columns.forEach { (name, weight) ->
            Text(name.uppercase(), Modifier.weight(weight), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The page's areas that Kiwi has screens for, by their address (kiwi-server's areas.NAV), and what + adds. */
private val PAGE_ROUTES = mapOf(
    "/" to "home", "/machines" to "machines", "/services" to "services",
    "/devices" to "more/devices", "/accounts" to "more/accounts", "/access" to "more/access", "/federation" to "more/linked",
    "/backups" to "more/backups", "/unlock" to "more/disks", "/controllers" to "more/controllers",
    "/activity" to "more/activity", "/settings" to "more/settings", "/modules" to "more/sources", "/help" to "more/help",
    "add:device" to "add", "add:desktop" to "add", "add:controller" to "add/controller", "add:machine" to "add/machine",
    "add:app" to "add/app", "add:link" to "add/linked", "add:linked" to "add/linked", "add:account" to "more/accounts",
)

/**
 * Where in Kiwi a page path or an action of the page leads (`/machines`, `/hosts/papaya`,
 * `add:device`, `logins:papaya`), or null where only the control page has it: that one opens
 * inside Kiwi. A place on a page (`/#map`) is the page's; a query is left out.
 */
internal fun kiwiRoute(to: String): String? {
    if ('#' in to) return null
    val path = to.substringBefore('?').trimEnd('/').ifEmpty { if (to.startsWith("/")) "/" else "" }
    PAGE_ROUTES[path]?.let { return if (it.endsWith("settings")) it + sectionOf(to) else it }
    // a machine's settings by their own address (a setup step, Disk unlock's Allowed networks)
    Regex("^/hosts/([a-z0-9][a-z0-9-]{0,62})/settings$").find(path)?.let { return "machines/${it.groupValues[1]}/settings" + sectionOf(to) }
    // Restore… at a machine: the page's is HTML only, Kiwi has the screen itself
    Regex("^/backups/([a-z0-9][a-z0-9-]{0,62})$").find(path)?.let { return "machines/${it.groupValues[1]}/snapshots" }
    val name = Regex("^/(?:hosts|machines)/([A-Za-z0-9._-]{1,64})$").find(path)?.groupValues?.get(1)
        ?: Regex("^logins:([A-Za-z0-9._-]{1,64})$").find(path)?.groupValues?.get(1)
        ?: return null
    // its Settings tab is a page of its own in Kiwi
    return if (Regex("[?&]tab=settings(&|$)").containsMatchIn(to)) "machines/$name/settings" + sectionOf(to) else "machines/$name"
}

/**
 * A spot on a page that is a settings section in Kiwi (Compliance's `/settings#documents`): the section's address; any
 * other path as it is.
 */
internal fun settingsSpot(to: String): String {
    val spot = to.substringAfter('#', "")
    val path = to.substringBefore('#')
    val section = SETTINGS_SPOTS[spot] ?: return to
    if (path.substringBefore('?') != "/settings" || "section=" in path) return to
    return path + (if ('?' in path) "&" else "?") + "section=" + java.net.URLEncoder.encode(section, "UTF-8")
}

/** The page's `<section id>` in Network settings, by the section's key. */
private val SETTINGS_SPOTS = mapOf("documents" to "base:Documents")

/** The settings section a link of the page names (`?section=base:Machine`), for Kiwi's route: "" where it names none. */
internal fun sectionOf(to: String): String {
    val raw = Regex("[?&]section=([^&#]*)").find(to)?.groupValues?.get(1) ?: return ""
    val name = runCatching { java.net.URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrDefault("")
    if (name.isEmpty() || name.length > 80 || name.any { it.isISOControl() }) return ""
    return "?section=" + java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")
}

/** What a machine's page leads to and Kiwi has itself: folds of the page (`/hosts/NAME#rebuild`), which are no place, and the Move page, HTML only. */
internal sealed interface MachineOwn {
    val name: String

    data class Rebuild(override val name: String) : MachineOwn
    data class Remove(override val name: String) : MachineOwn

    /** [part] and [to] chosen already: what the move would do is shown at once. [gone]: the machine is dead, its last backup is used. */
    data class Move(override val name: String, val part: String = "", val to: String = "", val gone: Boolean = false) : MachineOwn {
        val route: String get() = "machines/$name/move?part=${enc(part)}&to=${enc(to)}&gone=${if (gone) "1" else ""}"
        private fun enc(text: String) = java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    }
}

internal fun machineOwn(to: String): MachineOwn? {
    Regex("^/hosts/([a-z0-9][a-z0-9-]{0,62})(?:\\?[^#]*)?#(rebuild|remove|move)$").find(to)?.destructured?.let { (name, what) ->
        return when (what) {
            "rebuild" -> MachineOwn.Rebuild(name)
            "remove" -> MachineOwn.Remove(name)
            else -> MachineOwn.Move(name)
        }
    }
    val (name, query) = Regex("^/hosts/([a-z0-9][a-z0-9-]{0,62})/move(?:\\?([^#]*))?$").find(to)?.destructured ?: return null
    val said = query.split('&').filter { '=' in it }.associate { it.substringBefore('=') to runCatching { java.net.URLDecoder.decode(it.substringAfter('='), "UTF-8") }.getOrDefault("") }
    return MachineOwn.Move(name, said["part"].orEmpty(), said["to"].orEmpty(), !said["gone"].isNullOrEmpty())
}

/** A machine's install media as the page links them (`/hosts/NAME/media`, a file of a GB): their place, where Kiwi fetches them. */
internal fun installMediaPlace(to: String): String =
    Regex("^/hosts/([a-z0-9][a-z0-9-]{0,62})/media$").find(to)?.let { "/hosts/${it.groupValues[1]}/install-media" } ?: to

/** The machine whose settings a setup step links (`/hosts/NAME/settings`), or null: Kiwi has that screen itself. */
internal fun stepSettings(to: String): String? = Regex("^/hosts/([a-z0-9][a-z0-9-]{0,62})/settings$").find(to)?.groupValues?.get(1)

/**
 * A machine's settings saved from its own page (Take SITE, kiwi-server 881: the settings form posted with one field),
 * whose answer leads to its settings (`/hosts/NAME/settings?saved=1`, or with a sentence, [said]): Kiwi stays on [here]
 * and reads it again.
 */
internal fun savedFrom(to: String, here: String, said: String = ""): Boolean {
    val name = Regex("^/hosts/([a-z0-9][a-z0-9-]{0,62})$").find(here.substringBefore('?').substringBefore('#'))?.groupValues?.get(1) ?: return false
    return to.substringBefore('#').substringBefore('?') == "/hosts/$name/settings" && (said.isNotEmpty() || Regex("[?&]saved=").containsMatchIn(to))
}

/** Whether Kiwi has its own screen for it (a chevron), or it is the page's (an arrow out). */
internal fun pageInKiwi(to: String): Boolean = kiwiRoute(to) != null

/** The filter a link to the Machines table carries (`/machines?q=state:bad+state:warn`), as the page's filter text; null without one. */
internal fun machinesFilter(to: String): String? {
    if (!to.startsWith("/machines?")) return null
    val q = to.substringAfter('?').split('&').firstOrNull { it.startsWith("q=") }?.removePrefix("q=") ?: return null
    return runCatching { java.net.URLDecoder.decode(q, "UTF-8") }.getOrNull()?.trim()
}

/**
 * The network map as the page draws it at a phone's width: the frames of the sites and of what a
 * linked network opens, the lines (green where the machine answers, grey and broken where it does
 * not, dashed over the Internet, violet to a linked network) and the boxes, each leading on.
 */
@Composable
internal fun MapView(map: NetworkMap, onTo: (String) -> Unit) {
    val ok = State.Ok.tone().color
    val off = MaterialTheme.colorScheme.outline
    val linked = MaterialTheme.colorScheme.tertiary
    val frame = MaterialTheme.colorScheme.outlineVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    PageCard {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(8.dp)) {
            val scale = maxWidth / map.w
            Box(Modifier.fillMaxWidth().height(scale * map.h)) {
                androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    val k = size.width / map.w
                    map.zones.forEach { z ->
                        drawRoundRect(
                            color = if (z.partner.isNotEmpty()) linked.copy(alpha = 0.6f) else frame,
                            topLeft = androidx.compose.ui.geometry.Offset(z.x * k, z.y * k),
                            size = androidx.compose.ui.geometry.Size(z.w * k, z.h * k),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f * k),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f * k, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f * k, 4f * k))),
                        )
                    }
                    map.lines.forEach { l ->
                        val path = androidx.compose.ui.graphics.Path()
                        l.d.forEach { (letter, n) ->
                            when (letter) {
                                'M' -> path.moveTo(n[0] * k, n[1] * k)
                                'L' -> path.lineTo(n[0] * k, n[1] * k)
                                'C' -> path.cubicTo(n[0] * k, n[1] * k, n[2] * k, n[3] * k, n[4] * k, n[5] * k)
                            }
                        }
                        val color = when {
                            l.kind in setOf("fed", "link") -> linked
                            l.up == false -> off
                            l.up == true -> ok
                            else -> off
                        }
                        val dashed = l.kind == "away" || l.up == false || l.kind == "standby"
                        drawPath(
                            path, color,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                2f * k,
                                pathEffect = if (dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5f * k, 4f * k)) else null,
                            ),
                        )
                    }
                }
                map.zones.forEach { z ->
                    Text(
                        z.label,
                        Modifier.offset(scale * (z.x + 10f), scale * z.y - 8.dp).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (z.partner.isNotEmpty()) linked else label,
                        maxLines = 1,
                    )
                }
                // ten machines of a site stand above the box that was tapped, out of sight: to the site's head, and back to its box as it closes
                val open = map.boxes.firstOrNull { io.github.derlocke_ng.kiwi.core.Pages.siteIn(it.to) == "" }?.title
                var before by remember { mutableStateOf(open) }
                val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                val head = open?.let { o -> (map.zones.firstOrNull { it.label.startsWith(o) } ?: map.zones.firstOrNull { it.partner.isEmpty() && it.label != "Sites" })?.let { Triple(it.x, it.y - 10f, 60f) } }
                val last = before?.let { o -> map.boxes.firstOrNull { it.title == o }?.let { Triple(it.x, it.y, it.h) } }
                (head ?: last)?.let { (x, y, h) ->
                    Spacer(Modifier.offset(scale * x, scale * y).size(scale * 60f, scale * h).bringIntoViewRequester(bring))
                }
                androidx.compose.runtime.LaunchedEffect(open) {
                    if (open != before) {
                        // (the map's new height counts from the next frame on)
                        androidx.compose.runtime.withFrameNanos { }
                        bring.bringIntoView()
                        before = open
                    }
                }
                val (opened, opens, closes) = listOf(R.string.map_site_opened, R.string.map_site_open, R.string.close).map { stringResource(it) }
                map.boxes.forEach { b ->
                    val site = io.github.derlocke_ng.kiwi.core.Pages.siteIn(b.to)
                    val state = levelState(when (b.state) { "ok" -> "ok"; "warn", "unlock" -> "warn"; "bad", "down" -> "bad"; else -> "plain" })
                    val border = if (b.kind in setOf("linked", "partner")) linked else MaterialTheme.colorScheme.outlineVariant
                    Row(
                        Modifier
                            .offset(scale * b.x, scale * b.y)
                            .size(scale * b.w, scale * b.h)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, border, RoundedCornerShape(10.dp))
                            // a site opens in the map itself, and the opened one closes by its box: said to who does not see it
                            .then(if (site == "") Modifier.semantics { stateDescription = opened } else Modifier)
                            .clickable(enabled = b.to.isNotEmpty(), onClickLabel = when (site) { null -> null; "" -> closes; else -> opens }) { onTo(b.to) }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (b.state.isNotEmpty()) Dot(state)
                        Column(Modifier.weight(1f)) {
                            Text(b.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (b.cap.isNotEmpty()) Text(b.cap, style = MaterialTheme.typography.labelSmall, color = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

