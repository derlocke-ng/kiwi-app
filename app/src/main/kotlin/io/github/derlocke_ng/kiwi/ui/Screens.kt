package io.github.derlocke_ng.kiwi.ui

import io.github.derlocke_ng.kiwi.MediaFetch
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import io.github.derlocke_ng.kiwi.core.MediaInfo
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import io.github.derlocke_ng.kiwi.core.StepAction
import io.github.derlocke_ng.kiwi.core.SetupCard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import io.github.derlocke_ng.kiwi.core.LinkedNetwork
import androidx.compose.material3.IconButton
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedContent
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Seen
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Container
import io.github.derlocke_ng.kiwi.core.Emergency
import io.github.derlocke_ng.kiwi.core.KiwiUnit
import io.github.derlocke_ng.kiwi.core.FirmwareOffer
import io.github.derlocke_ng.kiwi.core.Netboot
import io.github.derlocke_ng.kiwi.core.NetbootState
import io.github.derlocke_ng.kiwi.core.MoveChoice
import io.github.derlocke_ng.kiwi.core.ProblemAction
import io.github.derlocke_ng.kiwi.core.HomePage
import io.github.derlocke_ng.kiwi.core.PageButton
import io.github.derlocke_ng.kiwi.core.ServicesPage
import io.github.derlocke_ng.kiwi.core.Trouble
import io.github.derlocke_ng.kiwi.core.Login
import io.github.derlocke_ng.kiwi.core.Machine
import io.github.derlocke_ng.kiwi.core.MachineTable
import io.github.derlocke_ng.kiwi.core.Service
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.Tone
import io.github.derlocke_ng.kiwi.ui.theme.tone
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.withLink
import java.text.DateFormat
import java.util.Date

@StringRes
fun State.label(): Int = when (this) {
    State.Ok -> R.string.state_ok
    State.Warn -> R.string.state_warn
    State.Bad -> R.string.state_bad
    State.Down -> R.string.state_down
    State.Unknown -> R.string.state_unknown
}

private fun Seen.stateOf(machine: Machine): State = look?.stateOf(machine.name) ?: State.Unknown

/** What is wrong with a machine, in the control node's words: the fleet file's errors, then the last look's. */
private fun Seen.troubleOf(machine: Machine): List<String> =
    machine.errors + look?.health?.get(machine.name)?.problems.orEmpty() + machine.warnings

private fun Seen.needsALook(machine: Machine): Boolean =
    stateOf(machine).let { it == State.Warn || it == State.Bad || it == State.Down } || machine.errors.isNotEmpty()

private fun Machine.what(): String =
    listOf(if (standbyOf.isNotEmpty()) "standby master of $standbyOf" else role, target).filter { it.isNotEmpty() }.joinToString(" · ")

/** The first part of a service's address: what it is called. */
private fun Service.name(): String = address.substringBefore('.')

private val Gutter = 16.dp

/** A state key of the control page's table as a state of the app: its color. */
private fun stOf(st: String): State = when (st) {
    "bad" -> State.Bad
    "down" -> State.Down
    "unlock", "warn" -> State.Warn
    "ok" -> State.Ok
    else -> State.Unknown
}

/** The page's words for a machine's state. */
@StringRes
private fun stWords(st: String): Int = when (st) {
    "bad" -> R.string.st_bad
    "down" -> R.string.st_down
    "unlock" -> R.string.st_unlock
    "warn" -> R.string.st_warn
    "installing" -> R.string.st_installing
    "new" -> R.string.st_new
    "asleep" -> R.string.st_asleep
    "restarting" -> R.string.st_restarting
    "starting" -> R.string.st_starting
    "off" -> R.string.st_off
    "ok" -> R.string.st_ok
    else -> R.string.st_unknown
}

/** A state key of the table as the page's level: its pill's colour. */
private fun stLevel(st: String): String = when (st) {
    "ok" -> "ok"
    "warn", "unlock" -> "warn"
    "bad", "down" -> "bad"
    else -> "plain"
}

/**
 * The Machines tab from the control page's own table (`/api/machine-table`), as the page shows it
 * on a phone: the counts that filter with a tap, the filter text (`state:down site:office
 * part:cloud role:node`, a part of a name) beside Add machine and its ⋮, then the masters and each
 * site, folded with a tap, each a table of its machines (state, last backup) and the desktops that
 * report from there.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TableScreen(
    table: Shown<MachineTable>,
    query: String,
    checked: Long?,
    onRefresh: () -> Unit,
    onMachine: (String) -> Unit,
    onQuery: (String) -> Unit,
    onDesktop: () -> Unit,
    onAddMachine: (() -> Unit)?,
    onUpdate: (() -> Unit)?,
    onVpn: (() -> Unit)? = null,
    starting: Boolean = false,
    onCheckNow: (() -> Unit)? = null,
    onOpenStore: (() -> Unit)? = null,
) {
    val mastersLabel = stringResource(R.string.masters)
    val elsewhere = stringResource(R.string.elsewhere)
    var folded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    PullRefresh(loading = table.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { PageBar(stringResource(Destination.Machines.label), checked, onCheckNow ?: onRefresh) }
            onOpenStore?.let { item { StoreClosedCard(it) } }
            val t = table.value
            // the counts: all of them, then each state; a tap filters by it, again takes it out
            if (t != null && (t.all > 0 || t.counts.isNotEmpty())) {
                item {
                    FlowRow(Modifier.padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val words = query.lowercase().split(' ')
                        FilterChip(
                            selected = words.none { it.startsWith("state:") },
                            onClick = { onQuery(query.split(Regex("\\s+")).filterNot { it.lowercase().startsWith("state:") }.joinToString(" ")) },
                            label = { Text(stringResource(R.string.machines_all, t.all)) },
                        )
                        t.counts.forEach { c ->
                            FilterChip(
                                selected = "state:${c.key}" in words,
                                onClick = { onQuery(MachineTable.toggled(query, "state", c.key)) },
                                label = { Text("${c.n} ${c.words}", color = if (c.level in setOf("ok", "warn", "bad")) levelState(c.level).tone().color else Color.Unspecified) },
                            )
                        }
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = Gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(
                        value = query,
                        onValueChange = onQuery,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.table_filter), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    )
                }
            }
            // what one comes here for, in sight: never only behind a ⋮ (the owner, 12 Dec 2026)
            if (onAddMachine != null || onUpdate != null) {
                item {
                    Row(Modifier.padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        onAddMachine?.let { Button(onClick = it) { Text(stringResource(R.string.add_machine_page)) } }
                        onUpdate?.let { FilledTonalButton(onClick = it, enabled = !starting) { Text(stringResource(R.string.update_network)) } }
                    }
                }
            }
            // nothing read: said in the middle, with Try again; else a line above what was read
            val problem = table.problem
            if (t == null && problem != null) {
                item { CannotReach(problem, table.detail, onRefresh, onVpn) }
                return@LazyColumn
            }
            item { Trouble(table.problem, table.detail, Modifier.padding(horizontal = Gutter)) }
            if (t == null) return@LazyColumn
            if (t.filtered) item { Text(stringResource(R.string.table_shown, t.shown, t.all), Modifier.padding(horizontal = Gutter), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            if (t.groups.isEmpty()) item { NothingYet() }
            val backups = t.groups.any { g -> g.machines.any { it.backup.isNotEmpty() } }
            // keys by place in the list: a name may come twice (a site written in two ways, a machine moved), and a key twice crashes the list
            t.groups.forEachIndexed { gi, g ->
                val key = if (g.masters) "\u0000masters" else g.site
                val open = key !in folded
                item(key = "group $gi") {
                    Row(
                        Modifier.fillMaxWidth().clickable { folded = if (open) folded + key else folded - key }.padding(horizontal = Gutter, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(if (open) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        Text(if (g.masters) mastersLabel else if (g.site == "elsewhere") elsewhere else g.site, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                        Text("(${g.machines.size + g.desktops.size})", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        if (g.fine) {
                            Text(stringResource(R.string.all_ok), color = State.Ok.tone().color, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text(
                                androidx.compose.ui.text.buildAnnotatedString {
                                    g.counts.forEachIndexed { i, c ->
                                        if (i > 0) append(" · ")
                                        withStyle(androidx.compose.ui.text.SpanStyle(color = if (c.level in setOf("ok", "warn", "bad")) levelState(c.level).tone().color else Color.Unspecified)) { append("${c.n} ${c.words}") }
                                    }
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                            )
                        }
                    }
                }
                if (!open || (g.machines.isEmpty() && g.desktops.isEmpty())) return@forEachIndexed
                item(key = "table $gi") {
                    PageCard {
                        TableHead(stringResource(R.string.col_machine) to 1f, stringResource(R.string.col_state) to 0.55f, *(if (backups) arrayOf(stringResource(R.string.col_backup) to 0.45f) else emptyArray()))
                        g.machines.forEach { m ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            val what = m.tags.ifEmpty { listOfNotNull(stringResource(R.string.moved_here).takeIf { m.moved }) }.joinToString(" · ")
                            TableRow(m.name, listOf(what, m.kind.ifEmpty { m.role }).filter { it.isNotEmpty() }, stringResource(stWords(m.st)), stLevel(m.st), if (backups) m.backup.ifEmpty { "–" } else null, m.backupLevel) { onMachine(m.name) }
                        }
                        g.desktops.forEach { d ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            // the page's words where it gives them: on, away, not joined, or – where nothing is known
                            val words = d.words.ifEmpty {
                                when (d.state) { "on" -> stringResource(R.string.computer_on); "away" -> stringResource(R.string.desktop_away); "not joined" -> stringResource(R.string.computer_never); else -> d.state }
                            }
                            TableRow(d.name, listOf(d.kind).filter { it.isNotEmpty() }, words, d.level.ifEmpty { if (d.state == "on") "ok" else "plain" }, if (backups) "" else null, "", onDesktop)
                        }
                    }
                }
            }
        }
    }
}

/** One row of a Machines table: its name and lines, its state pill, its last backup (null: no such column). */
@Composable
private fun TableRow(name: String, lines: List<String>, state: String, level: String, backup: String?, backupLevel: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        Box(Modifier.weight(0.55f)) { LevelPill(state, level) }
        if (backup != null) {
            Text(
                backup,
                Modifier.weight(0.45f),
                style = MaterialTheme.typography.bodyMedium,
                color = if (backupLevel in setOf("ok", "warn", "bad")) levelState(backupLevel).tone().color else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The jobs a problem's button starts at once from Home, as the page does (asked first where it asks); the rest open the machine's page. */
private val DIRECT_JOBS = setOf("apply", "status", "wake", "plan")

/** The states, the worst first, as the control page orders a site's machines. */
private val WORST = listOf(State.Bad, State.Down, State.Warn, State.Unknown, State.Ok)

/** A machine's phases before it is set up: those are the control page's to lead through. */
internal val FRESH = setOf("enroll", "build", "install", "invalid", "bare")

/**
 * Home: how the network is, in one card; what needs a look; then the machines and the services,
 * with a search field over all of it.
 */
@Composable
fun HomeScreen(
    seen: Seen,
    title: String,
    onRefresh: () -> Unit,
    onMachine: (String) -> Unit,
    onAll: (Destination) -> Unit,
    onHaveIt: (key: String) -> Unit = {},
    onApplyAll: ((List<String>) -> Unit)? = null,
    table: MachineTable? = null,
    onSite: (site: String) -> Unit = {},
    onSearch: () -> Unit = {},
    onUpdateAll: (() -> Unit)? = null,
    onAdd: ((what: String) -> Unit)? = null,
    steps: List<SetupCard> = emptyList(),
    onStep: (action: StepAction, at: String) -> Unit = { _, _ -> },
    onPage: (path: String) -> Unit = {},
    onVpn: (() -> Unit)? = null,
    onPublishRestored: ((without: List<String>) -> Unit)? = null,
    /** This phone among the controllers. */
    me: String = "",
    publishing: Boolean = false,
    page: HomePage? = null,
    onTo: (String) -> Unit = {},
    onRun: ((action: String, machine: String) -> Unit)? = null,
    onMute: ((machine: String, key: String) -> Unit)? = null,
    onCheckNow: (() -> Unit)? = null,
    onOpenStore: (() -> Unit)? = null,
    onUnlock: ((machine: String) -> Unit)? = null,
) {
    val mastersLabel = stringResource(R.string.masters)
    val elsewhere = stringResource(R.string.elsewhere)
    var applying by rememberSaveable { mutableStateOf(false) }
    // a problem's button that asks first: (its question, the job, the machine)
    var asking by rememberSaveable { mutableStateOf<List<String>?>(null) }
    asking?.let { (question, action, machine) ->
        ConfirmAction(question, onYes = { asking = null; onRun?.invoke(action, machine) }, onNo = { asking = null })
    }
    val uris = LocalUriHandler.current
    // a problem's button: the page's own way where Kiwi has it, else left out
    val problemButton: (String, PageButton) -> (() -> Unit)? = { _, b ->
        val (verb, what, host) = (b.act.split(':') + listOf("", "")).take(3)
        when {
            b.act.startsWith("/") -> ({ onTo(b.act) })
            // Unlock disk, and Unlock all: as Kiwi's line under the header bar sends it (through the control node, or itself while it is silent)
            verb == "run" && what == "unlock" && host.isNotEmpty() && onUnlock != null -> ({ onUnlock(host) })
            verb == "unlock-all" && onUnlock != null -> ({ what.split(',').filter { it.isNotEmpty() }.forEach(onUnlock) })
            // the jobs the page starts from a problem, asked where the page asks; the others on the machine's page
            verb == "run" && what in DIRECT_JOBS && host.isNotEmpty() && onRun != null ->
                if (b.ask.isNotEmpty()) ({ asking = listOf(listOf(b.ask, b.askDetail).filter { it.isNotEmpty() }.joinToString("\n\n"), what, host) }) else ({ onRun(what, host) })
            verb == "run" && host.isNotEmpty() -> ({ onMachine(host) })
            // mute:MACHINE:KEY, as the page: at once, the warning then stays a note
            verb == "mute" && what.isNotEmpty() && host.isNotEmpty() && onMute != null -> ({ onMute(what, host) })
            else -> null
        }
    }
    Refreshing(seen, onRefresh, skeletons = true) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            // the control page's header bar: Check now, the title and when the machines were checked; then search and the +
            PageBar(stringResource(Destination.Home.label), seen.look?.at, onCheckNow ?: onRefresh, page?.sub.orEmpty()) {
                IconButton(onClick = onSearch) { Icon(painterResource(R.drawable.ic_search), contentDescription = stringResource(R.string.search_hint)) }
                if (onAdd != null) AddMenu(onAdd)
            }
            // the secret store closed: the control node knows nothing of the network until it is opened
            onOpenStore?.let { StoreClosedCard(it) }
            val network = seen.network
            // with something shown, a problem is a line above it; with nothing, the page says it in the middle
            if (network != null) Trouble(seen.problem, seen.detail, Modifier.padding(horizontal = Gutter, vertical = 8.dp))
            AnimatedContent(
                targetState = network == null,
                transitionSpec = { fadeIn(tween(500, easing = FastOutSlowInEasing)) togetherWith fadeOut(tween(500, easing = FastOutSlowInEasing)) using SizeTransform() },
                label = "home",
            ) { nothingYet ->
                if (nothingYet || network == null) {
                    // read for the first time: rows that shimmer, as F-Droid's; nothing to read: said
                    val problem = seen.problem
                    if (problem == null) {
                        Column(Modifier.padding(top = 8.dp)) {
                            CarouselSkeleton(stringResource(R.string.sites))
                            CarouselSkeleton(stringResource(Destination.Services.label))
                        }
                    } else {
                        CannotReach(problem, seen.detail, onRefresh, onVpn)
                    }
                    return@AnimatedContent
                }
                Column {
                    // said first, as the page's banner: nothing reaches the machines until it is published
                    network.restored?.let { RestoredCard(it.controllers - me, onPublishRestored, publishing) }
                    seen.look?.emergencies.orEmpty().forEach { EmergencyCard(it, onHaveIt) }
                    if (page != null) {
                        page.banner?.let { BannerCard(it, onTo) }
                        // what went wrong at the last look, as Kiwi's own Home says it
                        seen.look?.error?.let { Text(it, Modifier.padding(horizontal = Gutter, vertical = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        // what waits for a person first, then the counts (kiwi-server 1248)
                        WaitingForUnlock(page.waiting, page.waitingAll, onMachine, problemButton)
                        PageProblems(page.problems, onMachine, problemButton)
                        TileChips(page.tiles, onTo)
                    } else {
                        Summary(seen, title)
                    }
                    val changed = network.changed
                    if (changed.isNotEmpty() && onApplyAll != null) {
                        if (applying) {
                            ConfirmAction(R.string.confirm_apply_all, changed.joinToString(", "), onYes = { applying = false; onApplyAll(changed) }, onNo = { applying = false })
                        }
                        Box(Modifier.padding(horizontal = Gutter, vertical = 8.dp)) {
                            WideCard(
                                state = State.Warn,
                                letter = changed.size.toString(),
                                title = stringResource(R.string.not_applied),
                                text = stringResource(R.string.not_applied_what, changed.joinToString(", ")),
                                trailing = null,
                            ) { applying = true }
                        }
                    }
                    // a newer kiwi-server for some machines: Update everything brings it; never an Apply
                    if (network.newerRelease.isNotEmpty() && onUpdateAll != null) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                pluralStringResource(R.plurals.newer_release, network.newerRelease.size, network.newerRelease.size),
                                Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            OutlinedButton(onClick = onUpdateAll) { Text(stringResource(R.string.update_all)) }
                        }
                    }
                    // the machines still to set up, the master first: the control page's own cards and buttons
                    if (steps.isNotEmpty()) SetupSteps(steps, onStep, onPage)
                    if (page != null) {
                        // the rest as the page has it on a phone: what does not answer, the network, the shortcuts
                        DownServices(page.down, onMachine)
                        page.map?.let { map ->
                            PageSection(stringResource(R.string.network_map))
                            MapView(map, onTo)
                        }
                        Facts(stringResource(R.string.home_network), page.facts, onTo)
                        Shortcuts(stringResource(R.string.shortcuts), page.shortcuts, onTo) { !pageInKiwi(it) }
                        Spacer(Modifier.height(16.dp))
                        return@Column
                    }
                    val wanting = network.machines.filter(seen::needsALook)
                    if (wanting.isNotEmpty()) {
                        Heading(R.string.needs_a_look)
                        Column(Modifier.padding(horizontal = Gutter).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            wanting.forEach { m ->
                                WideCard(
                                    state = seen.stateOf(m),
                                    letter = m.name,
                                    title = m.name,
                                    text = seen.troubleOf(m).firstOrNull() ?: stringResource(seen.stateOf(m).label()),
                                ) { onMachine(m.name) }
                            }
                        }
                    }
                    // many machines at several sites: a card per site (the page's table), else a tile per machine
                    val groups = table?.groups.orEmpty().filter { it.machines.isNotEmpty() || it.desktops.isNotEmpty() }
                    if (groups.size > 1) {
                        Carousel(stringResource(R.string.sites), { onAll(Destination.Machines) }) {
                            itemsIndexed(groups, key = { i, g -> "site $i ${g.site}" }) { _, g ->
                                val name = if (g.masters) mastersLabel else if (g.site == "elsewhere") elsewhere else g.site
                                SiteCard(name, g, onClick = { onSite(if (g.masters) "role:master" else "site:" + slugOf(g.site)) })
                            }
                        }
                    } else if (network.machines.isNotEmpty()) {
                        Carousel(stringResource(Destination.Machines.label), { onAll(Destination.Machines) }) {
                            itemsIndexed(network.machines, key = { i, m -> "m $i ${m.name}" }) { _, m -> Tile(m.name, seen.stateOf(m), { onMachine(m.name) }) }
                        }
                    }
                    val services = network.services.distinctBy { it.address }
                    if (services.isNotEmpty()) {
                        Carousel(stringResource(Destination.Services.label), { onAll(Destination.Services) }) {
                            itemsIndexed(services, key = { i, sv -> "s $i ${sv.address}" }) { _, sv ->
                                val owner = network.machines.firstOrNull { it.name == sv.machine }
                                Tile(sv.name(), owner?.let { seen.stateOf(it) } ?: State.Unknown, { uris.openUri("https://" + sv.address) })
                            }
                        }
                    }
                    if (network.machines.isEmpty() && services.isEmpty()) NothingYet()
                }
            }
        }
    }
}

/** The question before a machine is reinstalled over the network, as the page asks it: its switch says whether it restarts at once. */
@Composable
internal fun NetbootAsk(name: String, netboot: NetbootState, onYes: (restart: Boolean) -> Unit, onNo: () -> Unit) {
    var restart by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(stringResource(R.string.netboot_ask, name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.netboot_ask_body, netboot.node.ifEmpty { stringResource(R.string.netboot_its_node) }))
                Row(
                    Modifier.fillMaxWidth().toggleable(value = restart, role = Role.Switch, onValueChange = { restart = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.netboot_restart), Modifier.weight(1f))
                    Switch(checked = restart, onCheckedChange = null)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onYes(restart) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text(stringResource(R.string.netboot_reinstall)) }
        },
        dismissButton = { androidx.compose.material3.OutlinedButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * A machine's reinstall over the network in one card, as the page's line: it waits on its netboot
 * node (Cancel), it installs itself, or it did not happen (why; Reinstall… where it can).
 */
@Composable
internal fun NetbootCard(netboot: NetbootState, enabled: Boolean, onCancel: () -> Unit, onAgain: (() -> Unit)?, now: Long = System.currentTimeMillis() / 1000) {
    val node = netboot.node.ifEmpty { stringResource(R.string.netboot_its_node) }
    val until = netboot.until
    val (state, title) = when {
        netboot.waits && until != null -> {
            val (clock, otherDay) = Netboot.clockAt(until, now, java.time.ZoneId.systemDefault())
            State.Warn to stringResource(if (otherDay) R.string.netboot_waits_tomorrow else R.string.netboot_waits, node, clock)
        }
        netboot.waits -> State.Warn to stringResource(R.string.netboot_prepared, node)
        netboot.state == "fetched" -> State.Ok to stringResource(R.string.netboot_fetched, node)
        netboot.state == "failed" -> State.Bad to stringResource(R.string.netboot_failed, netboot.why.ifEmpty { stringResource(R.string.netboot_failed_why) })
        else -> return
    }
    val tone = state.tone()
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.onContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title)
            when {
                netboot.waits -> OutlinedButton(onClick = onCancel, enabled = enabled) { Text(stringResource(R.string.cancel)) }
                netboot.state == "failed" && onAgain != null -> FilledTonalButton(onClick = onAgain, enabled = enabled) { Text(stringResource(R.string.netboot_again)) }
            }
        }
    }
}

/**
 * A network restored from a network backup that waits: the machines keep what they run until
 * it is published, which is asked first (the page's banner and confirm). [others]: the controllers the backup brings back.
 */
@Composable
private fun RestoredCard(others: List<String>, onPublish: ((without: List<String>) -> Unit)?, publishing: Boolean) {
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking && onPublish != null) PublishDialog(others, onYes = { asking = false; onPublish(it) }, onNo = { asking = false })
    val tone = State.Warn.tone()
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.onContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.restored_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.restored_text), style = MaterialTheme.typography.bodyMedium)
            if (onPublish != null) Button(onClick = { asking = true }, enabled = !publishing) { Text(stringResource(R.string.restored_publish)) }
        }
    }
}

/** Publish the restored network: one tap, and who of the controllers it brings back was removed since. */
@Composable
internal fun PublishDialog(others: List<String>, onYes: (without: List<String>) -> Unit, onNo: () -> Unit) {
    var without by rememberSaveable { mutableStateOf(emptyList<String>()) }
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(stringResource(R.string.restored_ask)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.restored_confirm))
                if (others.isNotEmpty()) {
                    Text(stringResource(R.string.restored_controllers), Modifier.padding(top = 16.dp, bottom = 4.dp), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.restored_untick))
                    others.forEach { n ->
                        val stays = n !in without
                        Row(
                            Modifier.fillMaxWidth().toggleable(stays, role = Role.Checkbox) { without = if (stays) without + n else without - n },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = stays, onCheckedChange = null, modifier = Modifier.padding(vertical = 12.dp).padding(end = 12.dp))
                            Text(n)
                        }
                    }
                }
            }
        },
        // (one that somebody else removed meanwhile is not sent)
        confirmButton = { Button(onClick = { onYes(without.filter { it in others }) }) { Text(stringResource(R.string.restored_do)) } },
        dismissButton = { androidx.compose.material3.OutlinedButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * Kiwi's own above the page's Home: the secret store closed, a network restored from a network
 * backup, the incidents nobody has yet, the machines still to set up.
 */
@Composable
internal fun KiwiOwnTop(
    seen: Seen,
    onOpenStore: (() -> Unit)?,
    onPublishRestored: ((without: List<String>) -> Unit)?,
    publishing: Boolean,
    onHaveIt: (String) -> Unit,
    steps: List<SetupCard>,
    onStep: (action: StepAction, at: String) -> Unit,
    onPage: (String) -> Unit,
    /** This phone's own VPN before the control page moves onto it ([phoneVpnBefore]); null: nothing to do. */
    phoneVpn: PhoneVpn? = null,
    onVpn: () -> Unit = {},
    /** This phone among the controllers. */
    me: String = "",
    /** The recovery key of a network made here was never written down: the way to a new one; null: nothing to do. */
    onRecovery: (() -> Unit)? = null,
) {
    onOpenStore?.let { StoreClosedCard(it) }
    seen.network?.restored?.let { RestoredCard(it.controllers - me, onPublishRestored, publishing) }
    seen.look?.emergencies.orEmpty().forEach { EmergencyCard(it, onHaveIt) }
    onRecovery?.let { WarnCard(R.string.recovery_open, R.string.recovery_open_what, R.string.recovery_open_new, it) }
    phoneVpn?.let { PhoneVpnCard(it, onVpn) }
    if (steps.isNotEmpty()) SetupSteps(asksFirst(steps, phoneVpn, stringResource(R.string.phone_vpn_anyway)), onStep, onPage)
}

/** What this phone's VPN lacks before the control page moves onto the VPN. */
enum class PhoneVpn { None, Off }

/**
 * The machine the control page runs on is the next to be set up, and then the page answers on the VPN only: whether
 * this phone must go onto it first. Not before the master runs (it makes the phone's config), nor in a network
 * without one.
 */
internal fun phoneVpnBefore(steps: List<SetupCard>, hasMaster: Boolean, has: Boolean, on: Boolean, auto: Boolean): PhoneVpn? = when {
    !hasMaster || steps.none { it.here && it.movesTo != null && it.actions.isNotEmpty() } -> null
    !has -> PhoneVpn.None
    !on && !auto -> PhoneVpn.Off
    else -> null
}

/**
 * Set it up asks with [anyway] while this phone lacks the VPN: after it, nothing may open the control page. A control
 * node from 2.366 on asks so itself ([SetupCard.reached]).
 */
internal fun asksFirst(steps: List<SetupCard>, phoneVpn: PhoneVpn?, anyway: String): List<SetupCard> = if (phoneVpn == null) steps else steps.map { c ->
    if (!c.here || c.movesTo == null || c.reached != null) c else c.copy(actions = c.actions.map { if (it.action.isEmpty()) it else it.copy(confirm = anyway) })
}

@Composable
private fun PhoneVpnCard(phone: PhoneVpn, onVpn: () -> Unit) = WarnCard(
    if (phone == PhoneVpn.None) R.string.phone_vpn_none else R.string.phone_vpn_off, R.string.phone_vpn_what,
    if (phone == PhoneVpn.None) R.string.vpn_add else R.string.phone_vpn_open, onVpn,
)

/** One thing left to do before all is well, in the colour that asks for a look. */
@Composable
internal fun WarnCard(title: Int, what: Int, button: Int, onGo: () -> Unit) {
    val tone = State.Warn.tone()
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.onContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(what))
            Button(onClick = onGo) { Text(stringResource(button)) }
        }
    }
}

/**
 * The control node's secret store is closed (after a reboot or an update): it knows nothing of the
 * network until the network password opens it, so everything here is empty. The page's
 * words, and its login opened inside Kiwi.
 */
@Composable
private fun StoreClosedCard(onOpen: () -> Unit, modifier: Modifier = Modifier.padding(horizontal = Gutter)) {
    val tone = State.Warn.tone()
    Card(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.onContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.store_closed_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val way = LocalStoreWay.current
            Text(
                stringResource(
                    when (way) {
                        io.github.derlocke_ng.kiwi.core.StoreTap.Way.Key -> R.string.store_closed_key
                        io.github.derlocke_ng.kiwi.core.StoreTap.Way.Password -> R.string.store_closed_text
                        io.github.derlocke_ng.kiwi.core.StoreTap.Way.Others -> R.string.store_closed_others
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (way != io.github.derlocke_ng.kiwi.core.StoreTap.Way.Others) Button(onClick = onOpen) { Text(stringResource(R.string.store_closed_open)) }
        }
    }
}

/** What opens the closed store from this phone, for every screen that says that it is closed. */
internal val LocalStoreWay = androidx.compose.runtime.compositionLocalOf { io.github.derlocke_ng.kiwi.core.StoreTap.Way.Password }

/**
 * The network password, to open the closed secret store. Typed only, never kept, and the
 * screen kept out of screenshots while it is asked.
 */
@Composable
fun StorePasswordDialog(opening: Boolean, problem: Pair<io.github.derlocke_ng.kiwi.core.Problem, String?>?, onOpen: (String) -> Unit, onDismiss: () -> Unit, onForgot: (() -> Unit)? = null) {
    KeepOutOfScreenshots()
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!opening) onDismiss() },
        title = { Text(stringResource(R.string.store_closed_open)) },
        text = { StorePasswordForm(password, { password = it }, opening, problem, onForgot) { if (password.isNotEmpty() && !opening) onOpen(password) } },
        confirmButton = { Button(onClick = { onOpen(password) }, enabled = password.isNotEmpty() && !opening) { Text(stringResource(R.string.store_open)) } },
        dismissButton = { OutlinedButton(onClick = onDismiss, enabled = !opening) { Text(stringResource(R.string.cancel)) } },
    )
}

/** After an emergency login that names nobody: whose it was, as the control page asks it. */
@Composable
fun WhoAreYouDialog(ask: io.github.derlocke_ng.kiwi.SessionViewModel.EmergencyAsk, onName: (String) -> Unit, onLater: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.who_are_you)) },
        text = { WhoAreYouForm(name, { name = it }, ask) },
        confirmButton = { Button(onClick = { onName(name) }, enabled = name.isNotBlank() && !ask.busy) { Text(stringResource(R.string.next)) } },
        dismissButton = { OutlinedButton(onClick = onLater, enabled = !ask.busy) { Text(stringResource(R.string.later)) } },
    )
}

@Composable
internal fun WhoAreYouForm(name: String, onChange: (String) -> Unit, ask: io.github.derlocke_ng.kiwi.SessionViewModel.EmergencyAsk) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.who_are_you_what))
        OutlinedTextField(
            value = name,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.who_are_you_name)) },
            singleLine = true,
            enabled = !ask.busy,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        ask.problem?.let { Trouble(it, ask.detail) }
    }
}

/** What the store's password dialog asks: the password, and what went wrong with the last one. */
@Composable
internal fun StorePasswordForm(password: String, onChange: (String) -> Unit, opening: Boolean, problem: Pair<io.github.derlocke_ng.kiwi.core.Problem, String?>?, onForgot: (() -> Unit)? = null, onDone: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = password,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.store_password)) },
            singleLine = true,
            enabled = !opening,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
        )
        problem?.let { (p, detail) -> Trouble(p, detail) }
        if (onForgot != null) OutlinedButton(onClick = onForgot, enabled = !opening) { Text(stringResource(R.string.forgot_password)) }
    }
}

/** An emergency the control node told: until someone says "I have it", every 15 minutes again. */
@Composable
private fun EmergencyCard(emergency: Emergency, onHaveIt: (String) -> Unit) {
    val tone = State.Bad.tone()
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.onContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.emergency), style = MaterialTheme.typography.labelLarge)
            Text(emergency.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (emergency.by.isEmpty()) {
                Text(stringResource(R.string.emergency_told), style = MaterialTheme.typography.bodySmall)
                Button(onClick = { onHaveIt(emergency.key) }) { Text(stringResource(R.string.have_it)) }
            } else {
                Text(stringResource(R.string.emergency_has_it, emergency.by), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** How the network is, in one card in the color of its worst machine. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Summary(seen: Seen, title: String) {
    val machines = seen.network?.machines.orEmpty()
    val states = machines.map { seen.stateOf(it) }
    val wanting = machines.count(seen::needsALook)
    val worst = when {
        states.any { it == State.Bad || it == State.Down } -> State.Bad
        wanting > 0 -> State.Warn
        seen.look == null || states.any { it == State.Unknown } -> State.Unknown
        else -> State.Ok
    }
    val tone = worst.tone()
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = tone.container, contentColor = tone.onContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = when {
                    machines.isEmpty() -> stringResource(R.string.home_no_machines)
                    wanting > 0 -> pluralStringResource(R.plurals.home_some_need, machines.size, wanting, machines.size)
                    seen.look == null -> stringResource(R.string.not_looked_yet)
                    else -> pluralStringResource(R.plurals.home_all_fine, machines.size, machines.size)
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (machines.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (state in listOf(State.Ok, State.Warn, State.Bad, State.Down, State.Unknown)) {
                        val n = states.count { it == state }
                        if (n > 0) Count(n, state)
                    }
                }
            }
            LookLine(seen)
        }
    }
}

@Composable
private fun Count(n: Int, state: State) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), contentColor = MaterialTheme.colorScheme.onSurface) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Dot(state)
            Text("$n", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
            Text(stringResource(state.label()), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun LookLine(seen: Seen) {
    val look = seen.look ?: return
    val at = look.at
    val error = look.error
    val text = when {
        error != null -> error
        at != null -> stringResource(
            R.string.looked_at,
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(at * 1000)),
        )
        else -> return
    }
    Text(text, style = MaterialTheme.typography.bodySmall)
}

/** Machines: every machine of the fleet, with how it was at the last look. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MachinesScreen(
    seen: Seen,
    onRefresh: () -> Unit,
    onMachine: (String) -> Unit,
    table: Shown<MachineTable>? = null,
    tableQuery: String = "",
    onQuery: (String) -> Unit = {},
    onDesktop: () -> Unit = {},
    onUpdate: (() -> Unit)? = null,
    onAddMachine: (() -> Unit)? = null,
    starting: Boolean = false,
    onVpn: (() -> Unit)? = null,
    onCheckNow: (() -> Unit)? = null,
    onOpenStore: (() -> Unit)? = null,
) {
    var updating by rememberSaveable { mutableStateOf(false) }
    if (updating) ConfirmAction(R.string.confirm_update, onYes = { updating = false; onUpdate?.invoke() }, onNo = { updating = false })
    val actions: @Composable () -> Unit = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            onAddMachine?.let { Button(onClick = it) { Text(stringResource(R.string.add_machine)) } }
            onUpdate?.let { OutlinedButton(onClick = { updating = true }, enabled = !starting) { Text(stringResource(R.string.update_network)) } }
        }
    }
    // the control page's own table, where the control node gives it: grouped, sorted and filtered there
    val pageTable = table?.value
    if (table != null && (pageTable != null || table.loading || table.problem != null)) {
        TableScreen(table.takeIf { it.problem != null } ?: table.copy(problem = seen.problem, detail = seen.detail), tableQuery, seen.look?.at, onRefresh, onMachine, onQuery, onDesktop, onAddMachine, onUpdate?.let { { updating = true } }, onVpn, starting, onCheckNow, onOpenStore)
        return
    }
    var query by rememberSaveable { mutableStateOf("") }
    val mastersLabel = stringResource(R.string.masters)
    Refreshing(seen, onRefresh) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Title(stringResource(Destination.Machines.label)) }
            onOpenStore?.let { item { StoreClosedCard(it, Modifier) } }
            item { actions() }
            val problem = seen.problem
            if (seen.network == null && problem != null) {
                item { CannotReach(problem, seen.detail, onRefresh, onVpn) }
                return@LazyColumn
            }
            item { Trouble(seen.problem, seen.detail) }
            val all = seen.network?.machines.orEmpty()
            if (all.size > 6) {
                item {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.search)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                        singleLine = true,
                        shape = CircleShape,
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    )
                }
            }
            val q = query.trim()
            val machines = all.filter { m ->
                q.isEmpty() || m.name.contains(q, true) || m.role.contains(q, true) || m.site.contains(q, true) || m.modules.any { it.contains(q, true) }
            }
            if (machines.isEmpty() && seen.problem == null && !seen.loading) item { NothingYet() }
            // as the control page: the masters first, the network's middle; then each site; in each
            // the worst first, a standby after its master
            val groups = machines.groupBy { if (it.isMaster) "" else it.site.ifEmpty { "home" } }
                .toSortedMap(compareBy<String> { it.isNotEmpty() }.thenBy { it != "home" }.thenBy { it.lowercase() }.thenBy { it })
            groups.forEach { (site, group) ->
                val here = group.sortedWith(compareBy<Machine>({ WORST.indexOf(seen.stateOf(it)) }, { it.standbyOf.isNotEmpty() }, { it.name }))
                if (groups.size > 1) {
                    item(key = "site $site") {
                        val worst = here.minOf { WORST.indexOf(seen.stateOf(it)) }.let { WORST[it] }
                        val fine = here.count { seen.stateOf(it) == State.Ok }
                        androidx.compose.foundation.layout.Row(
                            Modifier.padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Dot(worst)
                            Text(
                                stringResource(R.string.site_of, site.ifEmpty { mastersLabel }, here.size),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (fine < here.size) {
                                Text(stringResource(R.string.site_fine, fine), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                items(here, key = { it.name }) { m ->
                    val state = seen.stateOf(m)
                    WideCard(state, m.name, m.name, m.what(), trailing = stringResource(state.label())) { onMachine(m.name) }
                }
            }
        }
    }
}

/** Services: the web addresses the machines serve. A tap opens one. */
@Composable
fun ServicesScreen(
    seen: Seen,
    onRefresh: () -> Unit,
    table: MachineTable? = null,
    linked: List<LinkedNetwork> = emptyList(),
    onVpn: (() -> Unit)? = null,
    page: ServicesPage? = null,
    onTo: (String) -> Unit = {},
    onLogins: (machine: String) -> Unit = {},
    onCheckNow: (() -> Unit)? = null,
    onOpenStore: (() -> Unit)? = null,
) {
    val uris = LocalUriHandler.current
    var query by rememberSaveable { mutableStateOf("") }
    val mastersLabel = stringResource(R.string.masters)
    if (page != null) {
        // the control page's Services as it shows them on a phone; what linked networks share after
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        Refreshing(seen, onRefresh) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                PageBar(stringResource(Destination.Services.label), seen.look?.at, onCheckNow ?: onRefresh)
                onOpenStore?.let { StoreClosedCard(it) }
                Trouble(seen.problem, seen.detail, Modifier.padding(horizontal = Gutter, vertical = 8.dp))
                PageServices(page, onTo, { uris.openUri(it) }, onLogins) { clipboard.setText(androidx.compose.ui.text.AnnotatedString(it)) }
                linked.filter { it.services.isNotEmpty() }.forEach { l ->
                    PageSection(stringResource(R.string.shared_by, l.network))
                    Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        l.services.forEach { o -> WideCard(State.Unknown, o.label, o.label, o.host + " · " + stringResource(R.string.not_checked_here)) { uris.openUri(o.url) } }
                    }
                }
            }
        }
        return
    }
    Refreshing(seen, onRefresh) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Title(stringResource(Destination.Services.label)) }
            onOpenStore?.let { item { StoreClosedCard(it, Modifier) } }
            val problem = seen.problem
            if (seen.network == null && problem != null) {
                item { CannotReach(problem, seen.detail, onRefresh, onVpn) }
                return@LazyColumn
            }
            item { Trouble(seen.problem, seen.detail) }
            val all = seen.network?.services.orEmpty()
            if (all.size > 8) {
                item {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.search)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                        singleLine = true,
                        shape = CircleShape,
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    )
                }
            }
            val q = query.trim()
            val services = all.filter { q.isEmpty() || it.address.contains(q, true) || it.machine.contains(q, true) }
            if (services.isEmpty() && seen.problem == null && !seen.loading) item { NothingYet() }
            // by where each one's machine stands: the page's table where there is one, else the written site
            val machines = seen.network?.machines.orEmpty().associateBy { it.name }
            val placed = table?.groups.orEmpty().flatMap { g -> g.machines.map { it.name to if (g.masters) "" else g.site } }.toMap()
            val siteOf = { s: Service -> placed[s.machine] ?: machines[s.machine]?.let { if (it.isMaster) "" else it.site.ifEmpty { "home" } } ?: "home" }
            val groups = services.groupBy(siteOf).toSortedMap(compareBy<String> { it.isNotEmpty() }.thenBy { it.lowercase() }.thenBy { it })
            groups.forEach { (site, here) ->
                if (groups.size > 1) {
                    item(key = "site $site") {
                        Text(
                            stringResource(R.string.site_of, site.ifEmpty { mastersLabel }, here.size),
                            Modifier.padding(top = 12.dp),
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                // an address may be served by two machines (two masters, a part kept ready): each once, keyed by both
                itemsIndexed(here.distinctBy { it.machine to it.address }.sortedBy { it.address }, key = { i, s -> "s $site $i ${s.machine} ${s.address}" }) { _, s ->
                    ServiceTile(s, Modifier.fillMaxWidth(), address = true) { uris.openUri("https://" + s.address) }
                }
            }
            // what linked networks share with this one: through its VPN, under each one's name
            linked.forEachIndexed { li, l ->
                val shared = l.services.filter { q.isEmpty() || it.url.contains(q, true) || it.label.contains(q, true) }
                if (shared.isEmpty()) return@forEachIndexed
                item(key = "linked $li") {
                    Text(
                        stringResource(R.string.shared_by, l.network),
                        Modifier.padding(top = 12.dp),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                itemsIndexed(shared, key = { i, o -> "linked $li $i ${o.url}" }) { _, o ->
                    WideCard(State.Unknown, o.label, o.label, o.host + " · " + stringResource(R.string.not_checked_here)) { uris.openUri(o.url) }
                }
            }
        }
    }
}

/** One machine: a big header in the color of its state, then what the fleet file and the last look say about it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MachineScreen(
    seen: Seen,
    name: String,
    logins: Shown<List<Login>>?,
    onRefresh: () -> Unit,
    onLogins: (show: Boolean) -> Unit,
    onRun: ((action: String) -> Unit)? = null,
    starting: Boolean = false,
    onSettings: (() -> Unit)? = null,
    onService: ((name: String, op: String) -> Unit)? = null,
    onSnapshots: (() -> Unit)? = null,
    firmware: FirmwareOffer? = null,
    onReadFirmware: () -> Unit = {},
    onFirmware: ((now: Boolean, only: String) -> Unit)? = null,
    onRunPart: ((action: String, part: String) -> Unit)? = null,
    onDisks: (() -> Unit)? = null,
    moves: MoveChoice? = null,
    onReadMoves: () -> Unit = {},
    onMove: (() -> Unit)? = null,
    media: MediaInfo? = null,
    fetch: MediaFetch? = null,
    onReadMedia: () -> Unit = {},
    onMedia: ((make: Boolean) -> Unit)? = null,
    onFetch: (() -> Unit)? = null,
    onStopFetch: () -> Unit = {},
    onRebuild: (() -> Unit)? = null,
    seenHere: Boolean = false,
    onHistory: (() -> Unit)? = null,
    firstTab: Int = 0,
    netboot: NetbootState? = null,
    onReadNetboot: () -> Unit = {},
    onNetboot: ((cancel: Boolean, restart: Boolean) -> Unit)? = null,
) {
    LaunchedEffect(name) { onReadMedia() }
    LaunchedEffect(name) { onReadNetboot() }
    // a reinstall over the network: asked first, in the page's words, with "Restart it now"
    var askingNetboot by rememberSaveable { mutableStateOf(false) }
    if (askingNetboot && netboot != null && onNetboot != null) {
        NetbootAsk(name, netboot, onYes = { restart -> askingNetboot = false; onNetboot(false, restart) }, onNo = { askingNetboot = false })
    }
    LaunchedEffect(name) { onReadMoves() }
    // a part given to the machine that keeps it ready, from its row: asked as the page asks
    var givingTo by rememberSaveable { mutableStateOf<String?>(null) }
    givingTo?.let { what ->
        val (part, on) = what.split('|', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        ConfirmAction(
            stringResource(R.string.confirm_give, part, on, name),
            onYes = { givingTo = null; onRunPart?.invoke("switch", part) },
            onNo = { givingTo = null },
        )
    }
    // a part given to the machine that keeps it ready, from a problem's button: asked first, as the page does
    var askingSwitch by rememberSaveable { mutableStateOf<String?>(null) }
    askingSwitch?.let { what ->
        val (label, part) = what.split('|', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        ConfirmAction(
            stringResource(R.string.confirm_switch, label, name),
            onYes = { askingSwitch = null; onRunPart?.invoke("switch", part) },
            onNo = { askingSwitch = null },
        )
    }
    LaunchedEffect(name) { onReadFirmware() }
    // the firmware updates: asked first, in the page's own words, with the updates as shown
    var askingFirmware by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val f = firmware
    val firmwareNow = askingFirmware
    if (firmwareNow != null && f != null) {
        ConfirmAction(
            if (firmwareNow) f.askNow else f.ask,
            onYes = { askingFirmware = null; onFirmware?.invoke(firmwareNow, f.only) },
            onNo = { askingFirmware = null },
        )
    }
    // a container stopped, or everything brought back: asked first
    var askingService by rememberSaveable { mutableStateOf<String?>(null) }
    askingService?.let { what ->
        val (op, container) = what.split(' ', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        ConfirmAction(
            when (op) {
                "restore" -> R.string.confirm_restore
                "prune" -> R.string.confirm_prune
                else -> R.string.confirm_stop
            },
            *(if (op == "stop") arrayOf<Any>(container, name) else arrayOf<Any>(name)),
            onYes = { askingService = null; if (op == "stop") onService?.invoke(container, "stop") else onRun?.invoke(op) },
            onNo = { askingService = null },
        )
    }
    val machine = seen.network?.machines?.firstOrNull { it.name == name }
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    asking?.let { action ->
        // as the page asks: what else stops while it is away
        val big = listOfNotNull(
            stringResource(R.string.big_master).takeIf { machine?.isMaster == true },
            stringResource(R.string.big_control).takeIf { machine?.modules?.contains("control") == true },
        ).joinToString("") { " $it" }
        ConfirmAction(
            when (action) {
                "reboot" -> stringResource(R.string.confirm_reboot, name) + big
                "poweroff" -> stringResource(R.string.confirm_poweroff, name) + big
                "remove" -> stringResource(R.string.confirm_remove_machine, name)
                else -> stringResource(R.string.confirm_apply, name)
            },
            onYes = { asking = null; onRun?.invoke(action) },
            onNo = { asking = null },
        )
    }
    val uris = LocalUriHandler.current
    // the logins go when the page does
    DisposableEffect(name) { onDispose { onLogins(false) } }
    Refreshing(seen, onRefresh) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            val state = machine?.let { seen.stateOf(it) } ?: State.Unknown
            val tone = state.tone()
            Column(
                Modifier.fillMaxWidth().background(tone.container).padding(horizontal = Gutter, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // on the header's own color the circle is the pills' color, or it would not show
                Letter(name, Tone(tone.color, MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), MaterialTheme.colorScheme.onSurface), 56.dp)
                Text(name, color = tone.onContainer, style = MaterialTheme.typography.displaySmall)
                if (machine != null) {
                    Text(machine.hostname, color = tone.onContainer, style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill(stringResource(state.label()), dot = state)
                        if (machine.role.isNotEmpty()) Pill(machine.role)
                        if (machine.target.isNotEmpty()) Pill(machine.target)
                    }
                }
            }
            if (machine == null) {
                NothingYet()
                return@Column
            }
            // the main actions, right under the header; a machine still on its way is set up on the control page
            val changed = seen.network?.changed?.contains(name) == true
            if (changed && onRun != null && machine.phase !in FRESH) {
                Text(
                    stringResource(R.string.changes_wait, name),
                    Modifier.padding(start = Gutter, end = Gutter, top = 12.dp),
                    color = State.Warn.tone().color,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (onRun != null && machine.phase !in FRESH) {
                // what the last look asks for first: a disk that waits to be unlocked, a machine that does not answer
                val locked = seen.troubleOf(machine).any { "disk is locked" in it.lowercase() }
                val down = state == State.Down
                if (locked || down) {
                    FlowRow(Modifier.padding(start = Gutter, end = Gutter, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (locked) Button(onClick = { onRun("unlock") }, enabled = !starting) { Text(stringResource(R.string.unlock_it)) }
                        if (down) Button(onClick = { onRun("wake") }, enabled = !starting) { Text(stringResource(R.string.wake_it)) }
                    }
                    Text(
                        stringResource(if (locked) R.string.unlock_it_what else R.string.wake_it_what),
                        Modifier.padding(horizontal = Gutter, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                FlowRow(
                    Modifier.padding(horizontal = Gutter, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Apply is the main button only when something waits to be applied (the control node's `changed`)
                    if (changed) Button(onClick = { asking = "apply" }, enabled = !starting) { Text(stringResource(R.string.apply)) }
                    OutlinedButton(onClick = { onRun("plan") }, enabled = !starting) { Text(stringResource(R.string.preview)) }
                    OutlinedButton(onClick = { onRun("status") }, enabled = !starting) { Text(stringResource(R.string.check)) }
                    if (onSettings != null) OutlinedButton(onClick = onSettings) { Text(stringResource(R.string.settings)) }
                    // the rarer ones in its ⋮ menu: Apply again, Reboot, Power off, the MTU of a node's tunnel
                    Box {
                        var more by remember { mutableStateOf(false) }
                        IconButton(onClick = { more = true }, enabled = !starting) { Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_actions)) }
                        DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                            // the control page's order: Reboot, Power off, Measure the MTU, Apply again
                            DropdownMenuItem(text = { Text(stringResource(R.string.reboot) + "…") }, onClick = { more = false; asking = "reboot" })
                            DropdownMenuItem(text = { Text(stringResource(R.string.switch_off) + "…") }, onClick = { more = false; asking = "poweroff" })
                            if (machine.role == "node") DropdownMenuItem(text = { Text(stringResource(R.string.measure_mtu)) }, onClick = { more = false; onRun("mtu") })
                            if (!changed) DropdownMenuItem(text = { Text(stringResource(R.string.apply_again) + "…") }, onClick = { more = false; asking = "apply" })
                            // the page's: greyed with the control node's reason where it cannot be
                            if (netboot != null && onNetboot != null) DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(stringResource(R.string.netboot_menu))
                                        Text(
                                            if (netboot.can) stringResource(R.string.netboot_menu_line) else netboot.cantWhy.ifEmpty { stringResource(R.string.netboot_not_now) },
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                },
                                onClick = { more = false; askingNetboot = true },
                                enabled = netboot.can,
                            )
                            if (onRebuild != null) DropdownMenuItem(text = { Text(stringResource(R.string.rebuild) + "…") }, onClick = { more = false; onRebuild() })
                            if (!seenHere) DropdownMenuItem(text = { Text(stringResource(R.string.remove) + "…") }, onClick = { more = false; asking = "remove" })
                        }
                    }
                }
                if (starting) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Gutter))
            }
            // Kiwi Server's tabs (and the control page's): Overview, Services, Settings, Backups, Audit log;
            // Settings and the Audit log are pages of their own here
            var tab by rememberSaveable(name) { mutableStateOf(firstTab) }
            androidx.compose.material3.SecondaryScrollableTabRow(selectedTabIndex = tab, edgePadding = Gutter) {
                listOf(
                    R.string.tab_overview to { tab = 0 },
                    R.string.nav_services to { tab = 1 },
                    R.string.settings to { onSettings?.invoke() ?: Unit },
                    R.string.backups to { tab = 3 },
                    R.string.audit_log to { onHistory?.invoke() ?: Unit },
                ).forEachIndexed { i, (label, go) ->
                    androidx.compose.material3.Tab(selected = tab == i, onClick = go, text = { Text(stringResource(label)) })
                }
            }
            // the last look's problems with the page's hint and buttons; the fleet's own errors and warnings around them
            if (tab == 0) {
            if (netboot != null && onNetboot != null) {
                NetbootCard(netboot, enabled = !starting, onCancel = { onNetboot(true, false) }, onAgain = { askingNetboot = true }.takeIf { netboot.can })
            }
            val troubles = seen.look?.health?.get(name)?.let { h -> h.troubles.ifEmpty { h.problems.map { Trouble(it, "", emptyList()) } } }.orEmpty()
            Problems(
                machine.errors.map { Trouble(it, "", emptyList()) } + troubles + machine.warnings.map { Trouble(it, "", emptyList()) },
                enabled = !starting && onRun != null && machine.phase !in FRESH,
            ) { a ->
                when {
                    a.run == "apply" -> ({ asking = "apply" })
                    a.run == "firmware" && firmware != null && onFirmware != null -> ({ askingFirmware = false })
                    a.run == "switch" && a.part.isNotEmpty() && onRunPart != null -> ({ askingSwitch = "${a.label}|${a.part}" })
                    a.run in setOf("wake", "save", "status") && onRun != null -> ({ onRun(a.run) })
                    a.app == "unlock-picture" && onDisks != null -> onDisks
                    // the disk waits for its password where the problem says so (a rebuilt machine's first start too);
                    // where its words say "disk is locked", "Unlock it" is above already
                    a.run == "unlock" && onRun != null && seen.troubleOf(machine).none { "disk is locked" in it.lowercase() } -> ({ onRun("unlock") })
                    // Recovery and Backups are the control page's and the desktop app's
                    else -> null
                }
            }
            // its install media: made on the control node, fetched to the phone for a stick or an SD card
            if (onMedia != null && media != null && media.state !in setOf("absent", "unknown") && (media.state != "none" || machine.phase != "applied")) {
                Heading(R.string.media)
                Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        when (media.state) {
                            "ready" -> stringResource(R.string.media_ready, media.file, sizeWords(media.size ?: 0))
                            "building" -> stringResource(R.string.media_building)
                            else -> stringResource(R.string.media_none)
                        },
                    )
                    val mine = fetch?.takeIf { it.name == name }
                    if (mine != null) {
                        when (mine.state) {
                            "running" -> {
                                Text(stringResource(R.string.media_fetching, mine.file, sizeWords(mine.done), sizeWords(mine.total)), style = MaterialTheme.typography.bodySmall)
                                LinearProgressIndicator(progress = { if (mine.total > 0) mine.done.toFloat() / mine.total else 0f }, modifier = Modifier.fillMaxWidth())
                            }
                            "done" -> Text(stringResource(R.string.media_fetched, mine.file), color = State.Ok.tone().color)
                            "done-own" -> Text(stringResource(R.string.media_fetched_own, mine.file), color = State.Ok.tone().color)
                            else -> Trouble(mine.problem, null)
                        }
                    }
                    if (media.state == "ready") Text(stringResource(R.string.media_what), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when {
                            mine?.state == "running" -> OutlinedButton(onClick = onStopFetch) { Text(stringResource(R.string.media_stop)) }
                            media.state == "ready" && onFetch != null -> Button(onClick = onFetch) { Text(stringResource(R.string.media_download)) }
                            media.state == "none" -> Button(onClick = { onMedia(true) }, enabled = !starting) { Text(stringResource(R.string.media_make)) }
                        }
                        if (media.state == "ready" && mine?.state != "running") OutlinedButton(onClick = { onMedia(false) }, enabled = !starting) { Text(stringResource(R.string.media_drop)) }
                    }
                }
            }
            if (firmware != null && onFirmware != null && machine.phase !in FRESH) {
                Heading(R.string.firmware)
                Text(
                    stringResource(R.string.firmware_offers, firmware.list) + " " + firmware.restart,
                    Modifier.padding(horizontal = Gutter),
                )
                FlowRow(Modifier.padding(horizontal = Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { askingFirmware = false }, enabled = !starting) { Text(stringResource(R.string.firmware_install)) }
                    if (firmware.needsRestart) OutlinedButton(onClick = { askingFirmware = true }, enabled = !starting) { Text(stringResource(R.string.firmware_install_now)) }
                }
                if (firmware.needsRestart && firmware.now.isNotEmpty()) {
                    Text(firmware.now, Modifier.padding(horizontal = Gutter), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            // on the VPN: one address, or one on each master in use
            Lines(
                R.string.on_the_vpn,
                if (machine.places.size > 1) machine.places.map { (master, address) -> "$address · $master" } else listOfNotNull(machine.vpnIp.takeIf { it.isNotEmpty() }),
            )
            Lines(R.string.next, listOf(machine.next).filter { it.isNotBlank() })
            Lines(R.string.notes, seen.look?.health?.get(name)?.notes.orEmpty())
            if (machine.modules.isNotEmpty()) {
                Heading(R.string.modules)
                FlowRow(
                    Modifier.padding(horizontal = Gutter),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    machine.modules.forEach { Pill(it, MaterialTheme.colorScheme.surfaceContainerHighest) }
                }
            }
            }
            val health = seen.look?.health?.get(name)
            // Services: open one, its logins, its containers
            if (tab == 1) {
            if (machine.sites.isNotEmpty()) {
                Heading(Destination.Services.label)
                Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    machine.sites.forEach { site ->
                        ServiceTile(Service(site, name, site in machine.adminSites), Modifier.fillMaxWidth(), address = true) {
                            uris.openUri("https://$site")
                        }
                    }
                }
                Heading(R.string.logins)
                Logins(logins, onLogins)
            }
            if (onService != null && health != null) {
                Containers(health.containers, health.units, enabled = !starting, onService = onService, onStop = { askingService = "stop $it" })
            }
            if (machine.sites.isEmpty() && (health == null || onService == null)) NothingYet()
            }
            // Backups: its backups, and its apps kept ready on another machine or moved
            if (tab == 3) {
            // nothing to back up or move on a machine still on its way: said, not a blank tab
            val anyMoves = moves != null && onMove != null && machine.phase !in FRESH && (moves.standby.isNotEmpty() || moves.targets.isNotEmpty())
            if ((onRun == null || machine.phase in FRESH) && !anyMoves) NothingYet()
            if (onRun != null && machine.phase !in FRESH) {
                Heading(R.string.backups)
                // as the control page's Backups: saved and brought back only where the backup part is
                if ("backup" in machine.modules) {
                    Text(stringResource(R.string.backups_what), Modifier.padding(horizontal = Gutter), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    FlowRow(Modifier.padding(horizontal = Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onRun("save") }, enabled = !starting) { Text(stringResource(R.string.save_now)) }
                        if (onSnapshots != null) OutlinedButton(onClick = onSnapshots) { Text(stringResource(R.string.bring_something_back)) }
                        OutlinedButton(onClick = { askingService = "restore" }, enabled = !starting) { Text(stringResource(R.string.restore_all)) }
                    }
                } else {
                    Text(stringResource(R.string.backups_none), Modifier.padding(horizontal = Gutter), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                // a machine that keeps the others' backups: whose, and its old snapshots removed
                health?.backupStore?.let { store ->
                    Text(
                        stringResource(R.string.backups_keeps, store.clients.joinToString(", ") { (c, n) -> "$c ($n)" }) +
                            (store.freeKib?.let { " · " + stringResource(R.string.backups_free, it / 1024 / 1024) } ?: ""),
                        Modifier.padding(horizontal = Gutter, vertical = 4.dp),
                    )
                    OutlinedButton(onClick = { askingService = "prune" }, enabled = !starting, modifier = Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.prune_now)) }
                }
            }
            // its parts moved to another machine, or kept ready there and switched over
            if (moves != null && onMove != null && machine.phase !in FRESH && (moves.standby.isNotEmpty() || moves.targets.isNotEmpty())) {
                Heading(R.string.moving_parts)
                Text(stringResource(R.string.moving_parts_what), Modifier.padding(horizontal = Gutter), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                moves.standby.forEach { l ->
                    val age = l.age
                    Text(
                        stringResource(
                            when {
                                age == null -> R.string.kept_ready_none
                                age < 90 -> R.string.kept_ready_current
                                else -> R.string.kept_ready_old
                            },
                            l.part, l.readyOn, age?.let { ageWords(it) }.orEmpty(),
                        ),
                        Modifier.padding(horizontal = Gutter, vertical = 4.dp),
                    )
                    if (onRunPart != null) {
                        Button(onClick = { givingTo = "${l.part}|${l.readyOn}" }, enabled = !starting, modifier = Modifier.padding(horizontal = Gutter)) {
                            Text(stringResource(R.string.switch_to, l.readyOn))
                        }
                    }
                }
                if (moves.targets.isNotEmpty() && machine.modules.isNotEmpty()) {
                    OutlinedButton(onClick = onMove, modifier = Modifier.padding(horizontal = Gutter, vertical = 8.dp)) { Text(stringResource(R.string.move_a_part)) }
                }
            }
            }
        }
    }
}

/**
 * A machine's containers as the last look saw them, with Restart, Stop, Start and Log for those
 * of its stack; and Kiwi's own units, folded away unless one failed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Containers(
    containers: List<Container>,
    units: List<KiwiUnit>,
    enabled: Boolean,
    onService: (name: String, op: String) -> Unit,
    onStop: (name: String) -> Unit,
) {
    @Composable
    fun Row(name: String, said: String, state: State, ops: List<Pair<String, Int>>) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 6.dp)) {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(state)
                Text(name, fontWeight = FontWeight.SemiBold)
                Text(said, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            if (ops.isNotEmpty()) {
                FlowRow(Modifier.padding(start = 10.dp)) {
                    ops.forEach { (op, label) ->
                        OutlinedButton(onClick = { if (op == "stop") onStop(name) else onService(name, op) }, enabled = enabled) { Text(stringResource(label)) }
                    }
                }
            }
        }
    }
    if (containers.isNotEmpty()) {
        Heading(R.string.containers)
        containers.forEach { c ->
            val said = listOfNotNull(
                if (c.asleep) stringResource(R.string.container_asleep) else c.health.ifEmpty { c.state },
                stringResource(R.string.container_not_stack).takeIf { !c.stack },
            ).joinToString(" · ")
            val ops = if (!c.stack) {
                emptyList()
            } else {
                listOfNotNull(
                    "restart" to R.string.restart,
                    ("stop" to R.string.stop).takeIf { c.running },
                    ("start" to R.string.start).takeIf { !c.running },
                    "logs" to R.string.log,
                )
            }
            Row(c.name, said, if (c.well) State.Ok else State.Bad, ops)
        }
    }
    if (units.isNotEmpty()) {
        val failed = units.count { it.active == "failed" }
        var open by rememberSaveable { mutableStateOf(failed > 0) }
        TextButton(onClick = { open = !open }, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(
                if (failed > 0) stringResource(R.string.units_failed, units.size, failed) else stringResource(R.string.units, units.size),
                color = if (failed > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            androidx.compose.material3.Icon(if (open) androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp else androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown, contentDescription = null)
        }
        if (open) {
            units.forEach { u ->
                val ops = listOfNotNull(
                    ("restart" to R.string.restart).takeIf { u.active == "active" },
                    ("start" to R.string.start).takeIf { u.active != "active" },
                    "logs" to R.string.log,
                )
                Row(u.name, "${u.active} · ${u.sub}", when (u.active) { "failed" -> State.Bad; "active" -> State.Ok; else -> State.Unknown }, ops)
            }
        }
    }
}

/** The logins of a machine's services: asked for by the owner, passwords behind another tap, gone with the page. */
@Composable
private fun Logins(logins: Shown<List<Login>>?, onLogins: (show: Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (logins == null) {
            Text(stringResource(R.string.logins_what), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            FilledTonalButton(onClick = { onLogins(true) }) { Text(stringResource(R.string.logins_show)) }
            return@Column
        }
        if (logins.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        Trouble(logins.problem, logins.detail)
        val found = logins.value ?: return@Column
        // while passwords may be on the screen it is kept out of screenshots and the list of recent apps
        KeepOutOfScreenshots()
        if (found.isEmpty()) Text(stringResource(R.string.nothing_yet), color = MaterialTheme.colorScheme.onSurfaceVariant)
        found.forEach { LoginCard(it) }
        OutlinedButton(onClick = { onLogins(false) }) { Text(stringResource(R.string.logins_hide)) }
    }
}

@Composable
private fun LoginCard(login: Login) {
    Card(Modifier.fillMaxWidth()) { LoginLines(login) }
}

/** One login: where, as whom, and its password behind Show. */
@Composable
internal fun LoginLines(login: Login, side: androidx.compose.ui.unit.Dp = 16.dp) {
    val context = LocalContext.current
    var shown by remember { mutableStateOf(false) }
    val password = login.password
    Column(Modifier.padding(horizontal = side, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(login.label, style = MaterialTheme.typography.titleMedium)
        if (login.address.isNotEmpty()) {
            Text(bareAddress(login.address), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (login.user.isNotEmpty()) SelectionContainer { Text(login.user) }
        if (password != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (shown) password else "••••••••",
                    modifier = Modifier.weight(1f),
                    fontFamily = FontFamily.Monospace,
                )
                OutlinedButton(onClick = { shown = !shown }) {
                    Text(stringResource(if (shown) R.string.hide else R.string.show))
                }
                OutlinedButton(onClick = {
                    copy(context, login.label, password)
                }) {
                    Text(stringResource(R.string.copy))
                }
            }
        }
        if (login.note.isNotEmpty()) {
            Text(login.note, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Refreshing(seen: Seen, onRefresh: () -> Unit, skeletons: Boolean = false, content: @Composable () -> Unit) {
    // read for the first time where skeletons shimmer (Home): no spinner beside them; elsewhere the spinner
    PullRefresh(loading = seen.loading && (seen.network != null || !skeletons), onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        content()
    }
}

/** A card across the screen: a letter in the color of the state, a title, a line or two, and where it leads. */
@Composable
private fun WideCard(state: State, letter: String, title: String, text: String, trailing: String? = null, onClick: () -> Unit) {
    val tone = state.tone()
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Letter(letter, tone)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = text,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (trailing != null) {
                Text(trailing, color = tone.color, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.labelLarge)
            } else {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A site as the page's table has it: how many machines and desktops, and how they are, the worst first. */
@Composable
private fun SiteCard(name: String, group: io.github.derlocke_ng.kiwi.core.TableGroup, onClick: () -> Unit) {
    val state = if (group.fine) State.Ok else stOf(group.counts.firstOrNull()?.key.orEmpty())
    val tone = state.tone()
    Card(onClick = onClick, modifier = Modifier.width(172.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Letter(name, tone, 48.dp)
            Spacer(Modifier.height(8.dp))
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(
                pluralStringResource(R.plurals.site_holds, group.machines.size, group.machines.size) +
                    if (group.desktops.isEmpty()) "" else " · " + pluralStringResource(R.plurals.site_desktops, group.desktops.size, group.desktops.size),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                group.counts.firstOrNull()?.let { if (group.fine) stringResource(R.string.st_ok) else "${it.n} ${it.words}" } ?: "",
                color = tone.color,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** A site's name as the page's filter takes it (kiwi-server's slug): small letters, digits and dashes. */
internal fun slugOf(text: String): String = text.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

/** A service: what it is called, where it runs, a lock where it is for the owner only. With [address], its whole address. */
@Composable
private fun ServiceTile(service: Service, modifier: Modifier = Modifier, address: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Card(onClick = onClick, modifier = modifier) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Letter(service.name(), Tone(scheme.secondary, scheme.secondaryContainer, scheme.onSecondaryContainer))
            Column(Modifier.weight(1f)) {
                Text(service.name(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = if (address) service.address else service.machine,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (service.admin) {
                Icon(Icons.Filled.Lock, contentDescription = stringResource(R.string.admin), modifier = Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
            }
        }
    }
}

/** The first letter of a name in a circle: what stands for a machine or a service. */
@Composable
internal fun Letter(name: String, tone: Tone, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(tone.container), contentAlignment = Alignment.Center) {
        Text(
            text = name.take(1).uppercase(),
            color = tone.onContainer,
            fontWeight = FontWeight.SemiBold,
            style = if (size >= 48.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun Pill(text: String, color: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), dot: State? = null) {
    Surface(shape = CircleShape, color = color, contentColor = MaterialTheme.colorScheme.onSurface) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (dot != null) Dot(dot)
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The machines still to set up, each with its words and buttons as the control node gives them. */
/** [line] with each of [links]' words, where they stand in it, a link to its page. */
@Composable
internal fun linked(line: String, links: List<Pair<String, String>>, onPage: (String) -> Unit): androidx.compose.ui.text.AnnotatedString {
    val style = androidx.compose.ui.text.TextLinkStyles(
        androidx.compose.ui.text.SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
    )
    val spans = links.mapNotNull { (words, go) -> line.indexOf(words).takeIf { it >= 0 }?.let { Triple(it, it + words.length, go) } }
        .sortedBy { it.first }.fold(emptyList<Triple<Int, Int, String>>()) { kept, s -> if (kept.lastOrNull()?.let { s.first < it.second } == true) kept else kept + s }
    return androidx.compose.ui.text.buildAnnotatedString {
        var i = 0
        spans.forEach { (from, to, go) ->
            append(line.substring(i, from))
            withLink(androidx.compose.ui.text.LinkAnnotation.Clickable(go, style) { onPage(go) }) { append(line.substring(from, to)) }
            i = to
        }
        append(line.substring(i))
    }
}

/** A big file of the control node fetched into Downloads (a board's image), where Kiwi can; null in pictures. */
internal val LocalFetchFile = androidx.compose.runtime.compositionLocalOf<((io.github.derlocke_ng.kiwi.core.Act.Fetch) -> Unit)?> { null }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SetupSteps(steps: List<SetupCard>, onStep: (StepAction, String) -> Unit, onPage: (String) -> Unit, title: String? = null) {
    val fetchFile = LocalFetchFile.current
    // a button that asks first (a confirm, or the machine's address right now): "machine|label"
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    var at by rememberSaveable { mutableStateOf("") }
    // the question as it was asked: new steps from the control node meanwhile never change it under the finger, and what was
    // read is what is sent (it refuses an answer to an old question)
    var held by remember { mutableStateOf<StepAction?>(null) }
    val pending = asking?.let { key -> held ?: steps.firstNotNullOfOrNull { c -> c.actions.firstOrNull { "${c.machine}|${it.label}" == key } } }
    androidx.compose.runtime.SideEffect { held = pending }
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { asking = null },
            text = {
                // (a server, its disks and its media: longer than a small phone)
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pending.confirm.isNotEmpty()) Text(pending.confirm)
                    if (pending.askAt != null) {
                        OutlinedTextField(
                            value = at,
                            onValueChange = { at = it.trim() },
                            label = { Text(pending.askAt.orEmpty().ifEmpty { "IP" }) },
                            supportingText = pending.askAtHelp.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
                            singleLine = true,
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.OutlinedButton(onClick = { asking = null; onStep(pending, at) }, enabled = pending.askAt == null || at.isNotEmpty()) { Text(pending.label) }
            },
            dismissButton = { androidx.compose.material3.OutlinedButton(onClick = { asking = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (title == null) Heading(R.string.setup_steps) else PageSection(title)
    Column(Modifier.padding(horizontal = Gutter).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        steps.forEach { c ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Letter(c.machine, Tone(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer))
                        Column {
                            Text(c.machine, fontWeight = FontWeight.SemiBold)
                            if (c.role.isNotEmpty()) Text(c.role, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (c.title.isNotEmpty()) Text(c.title)
                    // the words that name a setting lead to where it is set (kiwi-server 1254)
                    c.text.forEach { Text(linked(it, c.links, onPage), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                    if (c.actions.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            c.actions.forEachIndexed { i, a ->
                                val go = {
                                    val fetch = a.fetch
                                    when {
                                        fetch != null && fetchFile != null -> fetchFile(fetch)
                                        a.href.isNotEmpty() -> onPage(a.href)
                                        a.confirm.isNotEmpty() || a.askAt != null -> { at = ""; asking = "${c.machine}|${a.label}" }
                                        else -> onStep(a, "")
                                    }
                                }
                                if (i == 0) Button(onClick = go) { Text(a.label) } else OutlinedButton(onClick = go) { Text(a.label) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The + in the corner: one menu of what can be added, each with one line. */
@Composable
fun AddMenu(onAdd: (what: String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_title)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            // the same entries, order, lines and sections as the control page's + (kiwi-server's areas.py, ADD and ADD_SECTION):
            // what a person has, the network's machines, then the rest
            listOf(
                Triple("phone", R.string.menu_phone, R.string.menu_phone_what),
                Triple("pc", R.string.menu_pc, R.string.menu_pc_what),
                Triple("node", R.string.menu_node, R.string.menu_node_what),
                Triple("board", R.string.menu_board, R.string.menu_board_what),
                Triple("master", R.string.menu_master, R.string.menu_master_what),
                Triple("router", R.string.menu_router, R.string.menu_router_what),
                Triple("app", R.string.menu_app, R.string.menu_app_what),
                Triple("account", R.string.menu_account, R.string.menu_account_what),
                Triple("linked", R.string.menu_linked, R.string.menu_linked_what),
                Triple("controller", R.string.menu_controller, R.string.menu_controller_what),
            ).forEach { (what, title, line) ->
                if (what == "node" || what == "app") HorizontalDivider()
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(stringResource(title))
                            Text(stringResource(line), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    onClick = { open = false; onAdd(what) },
                )
            }
        }
    }
}

/** A size in bytes, in short words: MB or GB. */
/** The size of a file of any size, as the control page's own list has it: 840 kB, 3.7 MB, 61 GB. */
internal fun fileSize(bytes: Long): String {
    var n = bytes.toDouble()
    val units = ArrayDeque(listOf("B", "kB", "MB", "GB", "TB"))
    while (n >= 999.5 && units.size > 1) { n /= 1000; units.removeFirst() }
    return (if (n < 9.95 && units.first() !in setOf("B", "kB")) "%.1f" else "%.0f").format(java.util.Locale.ROOT, n) + " " + units.first()
}

internal fun sizeWords(bytes: Long): String =
    if (bytes >= 1_000_000_000) "%.1f GB".format(bytes / 1e9) else "%d MB".format(bytes / 1_000_000)

/** How old a copy is, in short words: minutes, hours or days. */
@Composable
internal fun ageWords(seconds: Long): String = when {
    seconds < 2 * 3600 -> stringResource(R.string.age_minutes, (seconds / 60).coerceAtLeast(1))
    seconds < 2 * 86400 -> stringResource(R.string.age_hours, seconds / 3600)
    else -> stringResource(R.string.age_days, seconds / 86400)
}

/** A machine's problems, each with the hint the page gives and the buttons it offers that the app has. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Problems(troubles: List<Trouble>, enabled: Boolean, onAction: (ProblemAction) -> (() -> Unit)?) {
    if (troubles.isEmpty()) return
    Heading(R.string.problems)
    Card(Modifier.fillMaxWidth().padding(horizontal = Gutter)) {
        Column(Modifier.padding(vertical = 4.dp)) {
            troubles.forEachIndexed { i, t ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(t.text)
                    if (t.hint.isNotEmpty()) Text(t.hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    val buttons = t.actions.mapNotNull { a -> onAction(a)?.let { a.label to it } }
                    if (buttons.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            buttons.forEach { (label, go) -> FilledTonalButton(onClick = go, enabled = enabled) { Text(label) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Lines(@StringRes title: Int, lines: List<String>) {
    if (lines.isEmpty()) return
    Heading(title)
    Card(Modifier.fillMaxWidth().padding(horizontal = Gutter)) {
        Column(Modifier.padding(vertical = 4.dp)) {
            lines.forEachIndexed { i, line ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Text(line, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            }
        }
    }
}

/** What a part of a screen is called, and a way to all of it where there is one. */
@Composable
internal fun Heading(@StringRes title: Int, onAll: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = Gutter, end = 4.dp, top = 16.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(title), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
        if (onAll != null) androidx.compose.material3.OutlinedButton(onClick = onAll) { Text(stringResource(R.string.all)) }
    }
}

@Composable
internal fun Title(text: String, sub: String = "") {
    // one header bar for every screen: Kiwi's own ones had an empty bar, and their title large under it
    val bar = LocalBar.current
    if (bar.there) {
        // which screen says it, not only that one does: a title in a list goes on being true when it is scrolled away
        val screen = (androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current as? androidx.navigation.NavBackStackEntry)?.id
        androidx.compose.runtime.SideEffect { bar.own = screen to text; bar.ownSub = sub }
        Spacer(Modifier.height(12.dp))
        return
    }
    Text(
        text = text,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
        style = MaterialTheme.typography.headlineLarge,
    )
}

@Composable
internal fun Dot(state: State) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(state.tone().color))
}

@Composable
internal fun NothingYet() {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.nothing_yet),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Pull to refresh, whose wheel comes down only when the owner pulled: a screen opened, a tab
 * switched or a read the control node's events asked for shows none (the owner, 13 Dec 2026).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PullRefresh(loading: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    // the read the pull asked for has ended: the wheel goes
    LaunchedEffect(loading) { if (!loading) pulled = false }
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = pulled && loading,
        onRefresh = { pulled = true; onRefresh() },
        modifier = modifier,
        content = content,
    )
}

/** An address as words: without https:// and a slash at the end. http:// and a port stay: they say something. */
internal fun bareAddress(url: String): String =
    url.removePrefix("https://").removeSuffix("/").removeSuffix(".git")
