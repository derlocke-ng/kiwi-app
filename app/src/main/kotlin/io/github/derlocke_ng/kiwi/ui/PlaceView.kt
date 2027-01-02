package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

/*
 * A place of the control page drawn as the page draws it (kiwi-server's ui.py, its uihtml.py on a
 * phone): libadwaita's groups with their boxed lists, rows with a dot, two lines, pills, buttons and
 * a ⋮, tiles, tables, forms and sheets of settings. What a button does is the page's own (`do`):
 * Kiwi asks what it is and does it, and leaves a button out where the page has no way for it.
 */

private val Side = 16.dp

// ---- reading the place's JSON as it comes: a missing or odd field is simply not drawn ----
internal fun JsonObject.s(key: String): String = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content.orEmpty()
internal fun JsonObject.b(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull == true
internal fun JsonObject.o(key: String): JsonObject? = this[key] as? JsonObject
internal fun JsonObject.a(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()
internal fun JsonObject.objs(key: String): List<JsonObject> = a(key).filterIsInstance<JsonObject>()
private fun JsonElement.str(): String = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content.orEmpty()

/** What drawing a place needs from where it is shown: what a `do` is, and doing it. */
internal data class PlaceHands(
    /** Whether the page has a way for a `do` (null: not known, drawn). */
    val has: (String) -> Boolean = { true },
    /** A `do` (or a row's `go`), with what was typed where it comes from a form or a sheet, and the question asked first. */
    val doIt: (doing: String, typed: List<Pair<String, String>>, ask: Ask?) -> Unit = { _, _, _ -> },
    /** The page's slots Kiwi draws itself (the network map, a machine's details …). */
    val slot: @Composable (name: String, part: JsonObject) -> Unit = { _, _ -> },
    /** Whether something is being sent now: the buttons wait. */
    val busy: Boolean = false,
    /** A row's drop-down that acts at once (kiwi-server 1228): its `do`, where `%s` stands for [value], the value chosen. */
    val pick: (doing: String, value: String) -> Unit = { doing, value -> doIt(doing.replace("%s", value), emptyList(), null) },
    /** Whether a row's `go` opens a place (its chevron): a path, or a `do` whose act is one (`card-drive:…`). */
    val leads: (String) -> Boolean = { it.startsWith("/") },
    /** One more form a person has changed something in (1), or one less (-1): the page is not read again under it. */
    val typing: (Int) -> Unit = {},
    /** A folder of a backup (`files`): only its own screen draws it ([BackupScreen]), which has the ways. */
    val files: @Composable (part: JsonObject) -> Unit = {},
    /** How the page's long lists are looked at ([io.github.derlocke_ng.kiwi.core.Places.looks]). */
    val looks: String = "",
)

/** Tells the page while this form [holds] what a person typed or switched. */
@Composable
private fun Holding(hands: PlaceHands, holds: Boolean) = androidx.compose.runtime.DisposableEffect(holds) {
    if (holds) hands.typing(1)
    onDispose { if (holds) hands.typing(-1) }
}

/** The parts of a place, in their order. */
@Composable
internal fun PlaceParts(parts: List<JsonObject>, hands: PlaceHands) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        parts.forEach { p ->
            when (p.s("kind")) {
                "tiles" -> PlaceTiles(p, hands)
                "group" -> PlaceGroup(p, hands)
                "fold" -> PlaceFold(p, hands)
                "note" -> PlaceNote(p, hands)
                "status" -> PlaceStatus(p, hands)
                "banner" -> PlaceBanner(p, hands)
                "filters" -> PlaceFilters(p, hands)
                "form" -> PlaceForm(p, hands)
                "sheet" -> PlaceSheet(p, hands)
                "table" -> if (p.o("filter") != null && p.a("widths").isEmpty()) PlaceMachineTable(p, hands) else PlaceGrid(p, hands)
                "slot" -> hands.slot(p.s("name"), p)
                "code" -> PlaceCode(p)
                "files" -> hands.files(p)
                // groups that are one long list (Services)
                "many" -> {
                    ListSearch(p, hands)
                    PlaceParts(p.objs("parts"), hands)
                }
            }
        }
    }
}

/** The longest label that still leaves a row's own words room beside it on a phone. */
private const val SHORT_BUTTON = 12

// ---- the colours and the small pieces ----
private fun levelOf(level: String): State = when (level) {
    "ok" -> State.Ok
    "warn", "warning" -> State.Warn
    "bad", "error", "down" -> State.Bad
    else -> State.Unknown
}

@Composable
private fun levelText(level: String): Color = if (levelOf(level) == State.Unknown) MaterialTheme.colorScheme.onSurface else levelOf(level).tone().color

@Composable
internal fun AdwDot(level: String, big: Boolean = false) {
    val color = when (level) {
        "ok", "warn", "warning", "bad", "error", "down" -> levelOf(level).tone().color
        "acc", "linked" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outline
    }
    Box(Modifier.size(if (big) 14.dp else 10.dp).clip(CircleShape).background(color))
}

/** A pill in its kind: a state's colours, the accent's for a tag, grey for anything else. */
@Composable
internal fun AdwPill(text: String, kind: String) {
    val state = levelOf(kind)
    val (bg, fg) = when {
        state != State.Unknown -> state.tone().container to state.tone().onContainer
        kind == "acc" -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text, Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 8.dp, vertical = 2.dp),
        color = fg, style = MaterialTheme.typography.labelMedium, maxLines = 1,
    )
}

/** A button of the page in its style: suggested (the one blue), destructive (red), flat, or plain. */
@Composable
private fun AdwButton(b: JsonObject, hands: PlaceHands, typed: () -> List<Pair<String, String>> = { emptyList() }, small: Boolean = false) {
    val doing = b.s("do")
    if (doing.isEmpty() || !hands.has(doing)) return
    // a button that is only its icon on the page (the onion address's copy): its one short word here
    val label = if (b.b("only_icon") && b.s("icon") == "edit-copy-symbolic") stringResource(R.string.copy) else b.s("label")
    val ask = askOf(b)
    val onClick = { hands.doIt(doing, typed(), ask) }
    val pad = if (small) PaddingValues(horizontal = 12.dp, vertical = 4.dp) else ButtonDefaults.ContentPadding
    val shape = RoundedCornerShape(9.dp)
    when (b.s("style")) {
        "suggested" -> Button(onClick, enabled = !hands.busy, shape = shape, contentPadding = pad) { Text(label, fontWeight = FontWeight.Bold) }
        "destructive" -> Button(
            onClick, enabled = !hands.busy, shape = shape, contentPadding = pad,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
        ) { Text(label, fontWeight = FontWeight.Bold) }
        // (the page's flat button is a button here too: an action never looks like plain text)
        "flat" -> OutlinedButton(onClick, enabled = !hands.busy, shape = shape, contentPadding = pad) { Text(label, fontWeight = FontWeight.Bold) }
        else -> FilledTonalButton(onClick, enabled = !hands.busy, shape = shape, contentPadding = pad) { Text(label, fontWeight = FontWeight.Bold) }
    }
}

/** The rows that start open, by their `opens` (only for the pictures: a person opens them). */
internal val LocalRowsOpen = androidx.compose.runtime.staticCompositionLocalOf { emptySet<String>() }

/** A question before something is done, in the page's words, with its switch where it has one. */
internal data class Ask(val heading: String, val body: String = "", val verb: String = "", val switch: io.github.derlocke_ng.kiwi.core.AskSwitch? = null)

/** A button's question ([heading, body, verb, switch]) where the page asks one. */
internal fun askOf(o: JsonObject): Ask? = (o["ask"] as? JsonArray)?.let { a ->
    fun word(i: Int) = (a.getOrNull(i) as? JsonPrimitive)?.str().orEmpty()
    if (word(0).isEmpty()) null else Ask(word(0), word(1), word(2), io.github.derlocke_ng.kiwi.core.AskSwitch.of(a.getOrNull(3)))
}

/** ⓘ: its text in a dialog, as Kiwi Server's popover. */
@Composable
internal fun InfoMark(text: String, open: MutableState<Boolean> = remember { mutableStateOf(false) }) {
    if (text.isEmpty()) return
    var open by open
    IconButton(onClick = { open = true }, Modifier.size(36.dp)) {
        Icon(Icons.Filled.Info, contentDescription = stringResource(R.string.more_about), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, text = { Text(text) }, confirmButton = { androidx.compose.material3.OutlinedButton({ open = false }) { Text(stringResource(R.string.close)) } })
}

/** ⋮ with its entries, a line between sections, each with its line under it; greyed where it cannot be now. */
@Composable
internal fun AdwMenu(entries: List<JsonObject>, hands: PlaceHands, title: String) {
    // in its sections, as ui.menu_lines has them: Remove… and the like (`apart`) last, in one of their own
    val shown = entries.filter { it.s("do").isNotEmpty() && hands.has(it.s("do")) }
        .withIndex().sortedWith(compareBy({ menuSection(it.value) }, { it.index })).map { it.value }
    if (shown.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, Modifier.size(40.dp)) { Icon(Icons.Filled.MoreVert, contentDescription = title) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            var section = 0
            shown.forEachIndexed { i, e ->
                val s = menuSection(e)
                if (i > 0 && s != section) HorizontalDivider()
                section = s
                DropdownMenuItem(
                    enabled = !e.b("off") && !hands.busy,
                    text = {
                        Column {
                            Text(e.s("label"), fontWeight = FontWeight.SemiBold)
                            if (e.s("line").isNotEmpty()) Text(e.s("line"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    // (Kiwi Server's submenu: a place of its own with its entries)
                    trailingIcon = if (e.b("more")) ({ Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }) else null,
                    onClick = { open = false; hands.doIt(e.s("do"), emptyList(), askOf(e)) },
                )
            }
        }
    }
}

// ---- groups and rows: AdwPreferencesGroup with its boxed list ----
@Composable
private fun GroupHead(p: JsonObject, hands: PlaceHands, folded: Boolean? = null, onFold: () -> Unit = {}) {
    val title = p.s("title")
    val desc = p.s("desc")
    val buttons = p.objs("buttons")
    if (title.isEmpty() && desc.isEmpty() && p.s("info").isEmpty() && buttons.isEmpty() && folded == null) {
        // two lists without a word between them are still two
        Spacer(Modifier.height(12.dp))
        return
    }
    // only its ⓘ, and that short: said as a line, not an icon alone above the list
    val info = p.s("info")
    if (title.isEmpty() && desc.isEmpty() && buttons.isEmpty() && folded == null && info.length <= 120) {
        Text(info, Modifier.padding(start = Side, end = Side, top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Row(
        Modifier.fillMaxWidth().then(if (folded != null) Modifier.clickable(onClick = onFold) else Modifier)
            // a button ends where the list under it ends; an ⓘ alone has its own air
            .padding(start = Side, end = if (buttons.isEmpty() || p.objs("menu").isNotEmpty()) 8.dp else Side, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (desc.isNotEmpty()) Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        InfoMark(p.s("info"))
        buttons.forEachIndexed { i, b ->
            if (i > 0) Spacer(Modifier.width(8.dp))
            AdwButton(b, hands, small = true)
        }
        // what a whole group has (a linked network's End link…)
        if (p.objs("menu").isNotEmpty()) AdwMenu(p.objs("menu"), hands, title)
        if (folded != null) Icon(if (folded) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.KeyboardArrowDown, contentDescription = null)
    }
}

@Composable
internal fun BoxedList(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier.fillMaxWidth().padding(horizontal = Side),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) { Column { content() } }
}

@Composable
internal fun RowLine() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

@Composable
private fun PlaceGroup(p: JsonObject, hands: PlaceHands, sheet: SheetState? = null) {
    val fold = p.b("fold")
    var folded by rememberSaveable(p.s("key"), p.s("title")) { mutableStateOf(fold) }
    val anchor = LocalAnchor.current
    Column(Modifier.anchored(p.s("key").replace(':', '-'), anchor)) {
    GroupHead(p, hands, if (fold) folded else null) { folded = !folded }
    if (!fold || !folded) ListSearch(p, hands)
    // a group of something shown once (a rescue system's root password): its Show asks the address that shows it
    // once, out of screenshots and kept in no place, instead of the page that puts it into itself
    val secret = p.s("secret").takeIf { it.startsWith("/api/") }
    val hands = if (secret == null) hands else hands.copy(has = { true }, doIt = { _, _, _ -> hands.doIt(SECRET + secret, emptyList(), null) })
    val rows = p.objs("rows").filter { r -> rowShown(r, hands) && (sheet == null || r.o("field")?.let(sheet::shows) != false) }
    if (rows.isEmpty() || (fold && folded)) return@Column
    val dots = dotted(rows)
    BoxedList {
        rows.forEachIndexed { i, r ->
            if (i > 0) RowLine()
            if (anchor != null && r.s("anchor") == anchor.name) Box(Modifier.anchored(r.s("anchor"), anchor)) { PlaceRow(r, hands, sheet, dots) } else PlaceRow(r, hands, sheet, dots)
        }
    }
    }
}

/**
 * The search of a long list (ui.long_lists): what is typed is asked of the control node, which searches every row, also the ones
 * that are not here. It waits for a pause in the typing; the other lists of the page stay as they are.
 */
@Composable
private fun ListSearch(p: JsonObject, hands: PlaceHands) {
    // (a table has it as its filter: Devices' own, or the one of a long list)
    val search = p.o("long")?.o("search") ?: p.o("filter")?.takeIf { it.s("go").isNotEmpty() } ?: return
    val name = search.s("name").ifEmpty { "q" }
    val says = search.s("q")
    var q by remember(name) { mutableStateOf(says) }
    // what was asked last: a list that comes searched for something else was looked at anew (its area opened again), and the field says so too
    var asked by remember(name) { mutableStateOf(says) }
    androidx.compose.runtime.LaunchedEffect(says) { if (says.trim() != asked.trim()) { q = says; asked = says } }
    val ask = {
        val others = search.o("keep").orEmpty().filterKeys { it != name }.map { (k, v) -> k to v.str() }
        val all = others + if (q.isBlank()) emptyList() else listOf(name to q.trim())
        val to = search.s("go") + if (all.isEmpty()) "" else "?" + all.joinToString("&") { (k, v) -> k + "=" + java.net.URLEncoder.encode(v, "UTF-8") }
        if (q.trim() != says.trim()) { asked = q; hands.doIt(to, emptyList(), null) }
    }
    // (after the pause by what the list is then, not by what it was as the typing began)
    val now by androidx.compose.runtime.rememberUpdatedState(ask)
    androidx.compose.runtime.LaunchedEffect(q) { kotlinx.coroutines.delay(350); now() }
    OutlinedTextField(
        q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 6.dp), singleLine = true,
        placeholder = { Text(search.s("label").ifEmpty { stringResource(R.string.search) }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (q.isEmpty()) null else ({ IconButton(onClick = { q = "" }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.clear)) } }),
        shape = RoundedCornerShape(50),
        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { ask() }),
    )
}

/** Show 50 more under a table, as a group has it in its last row. */
@Composable
private fun MoreRow(p: JsonObject, hands: PlaceHands) {
    val more = p.o("more") ?: return
    Spacer(Modifier.height(12.dp))
    BoxedList { PlaceRow(more, hands) }
}

/** Where an address's `#…` leads (`/access#tor`, `/help#about`): the group or row so named says where it stands. */
internal class Anchor(val name: String, val at: (y: Float) -> Unit)

internal val LocalAnchor = androidx.compose.runtime.staticCompositionLocalOf<Anchor?> { null }

/** Where it stands is kept too: asked for again (its button tapped a second time) nothing moves, so nothing would say it. */
@Composable
internal fun Modifier.anchored(name: String, anchor: Anchor?): Modifier {
    if (name.isEmpty()) return this
    val here = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    androidx.compose.runtime.LaunchedEffect(anchor) {
        if (name == anchor?.name) here[0]?.takeIf { it.isAttached }?.let { anchor.at(it.positionInRoot().y) }
    }
    return onGloballyPositioned { here[0] = it; if (name == anchor?.name) anchor.at(it.positionInRoot().y) }
}

/** A row the page would leave out: a button row, or a row that is only its action, where the page has no way; a hidden field. */
private fun rowShown(r: JsonObject, hands: PlaceHands): Boolean =
    // (`where: app`: about the computer Kiwi Server runs on, never this phone)
    if (r.o("field")?.s("kind") == "hidden" || r.s("where") == "app") false
    else if (r.b("button_row") || r.b("act")) r.s("go").isNotEmpty() && hands.has(r.s("go")) else true

/** One of a list's rows begins with a dot: every other keeps its place free, so that the names stand in one line. */
private fun dotted(rows: List<JsonObject>): Boolean = rows.any { it.s("dot").isNotEmpty() || it["icon"] is JsonArray }

private val DOT_PLACE = 22.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaceRow(r: JsonObject, hands: PlaceHands, sheet: SheetState? = null, dots: Boolean = false) {
    r.o("field")?.let { f -> if (sheet != null) { FieldRow(r, f, hands, sheet); return } }
    val title = r.s("title")
    val go = r.s("go").takeIf { it.isNotEmpty() && hands.has(it) }
    if (r.b("button_row") && go != null) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable(enabled = !hands.busy) { hands.doIt(go, emptyList(), askOf(r)) }.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Text(title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            // (of how many, under Show 50 more)
            if (r.s("more").isNotEmpty()) Text(r.s("more"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    // a drop-down that acts at once (At boot, Required responses): the page's AdwComboRow
    r.o("choice")?.let { c ->
        val doing = c.s("do")
        if (doing.isNotEmpty() && hands.has(doing)) {
            val options = c.a("options").mapNotNull { o -> (o as? JsonArray)?.let { it.getOrNull(0)?.str().orEmpty() to it.getOrNull(1)?.str().orEmpty() } }
            ChoiceRow(title, r.s("sub"), options, c.s("value"), r.s("info"), enabled = !hands.busy) { v -> if (v != c.s("value")) hands.pick(doing, v) }
            return
        }
    }
    if (r.b("off")) {
        Column(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 12.dp, vertical = 8.dp).padding(start = if (dots) DOT_PLACE else 0.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
            if (r.s("sub").isNotEmpty()) Text(r.s("sub"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val expand = r.objs("expand")
    val startsOpen = LocalRowsOpen.current.let { it.isNotEmpty() && r.s("opens") in it }
    var open by rememberSaveable(title, r.a("mark").joinToString()) { mutableStateOf(startsOpen) }
    // a row that leads nowhere tells its ⓘ wherever it is tapped
    val telling = remember { mutableStateOf(false) }
    val onRow: (() -> Unit)? = when {
        expand.isNotEmpty() -> { { open = !open } }
        go != null -> { { hands.doIt(go, emptyList(), askOf(r)) } }
        r.s("info").isNotEmpty() -> { { telling.value = true } }
        else -> null
    }
    val buttons = r.objs("buttons").filter { it.s("do").isNotEmpty() && hands.has(it.s("do")) }
    // a row that is only its buttons (Deny and Accept at a sign-up request's foot): them alone, at the end
    if (title.isEmpty() && r.s("sub").isEmpty() && buttons.isNotEmpty() && expand.isEmpty()) {
        FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp).padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            buttons.forEach { AdwButton(it, hands, small = true) }
        }
        return
    }
    // the one button that opens the row (`opens`: Review on a sign-up request, whose Accept and Deny stand only inside)
    val opens = r.s("opens").takeIf { expand.isNotEmpty() }.orEmpty()
    // one short button stands at the row's end; more, or a long one, or a row full already, get a line of their own
    val beside = buttons.singleOrNull()?.takeIf {
        it.s("label").length <= SHORT_BUTTON && r.s("tag").isEmpty() && r.s("value").isEmpty() && r.a("pills").isEmpty() && r.o("switch") == null && r.objs("menu").isEmpty()
    }
    // (several sentences as the value, a program's whole answer: under the title, over the whole width)
    val whole = r.s("value").takeIf { it.length > WHOLE_VALUE }.orEmpty()
    // pills and a value both, with the buttons on a line of their own: they stand there too, or they leave the words no room (a login's kind and who has it)
    val below = whole.isEmpty() && buttons.size == 1 && beside == null && r.a("pills").isNotEmpty() && r.s("value").isNotEmpty()
    val whose: @Composable () -> Unit = {
        (r["pills"] as? JsonArray)?.forEach { pill ->
            (pill as? JsonArray)?.let { AdwPill(it.getOrNull(0)?.str().orEmpty(), it.getOrNull(1)?.str().orEmpty()); Spacer(Modifier.width(4.dp)) }
        }
    }
    Column(Modifier.fillMaxWidth().then(if (onRow != null) Modifier.clickable(enabled = !hands.busy, onClick = onRow) else Modifier).heightIn(min = 56.dp).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            r.s("dot").takeIf { it.isNotEmpty() }?.let { AdwDot(it); Spacer(Modifier.width(12.dp)) }
            if (dots && !dotted(listOf(r))) Spacer(Modifier.width(DOT_PLACE))
            (r["icon"] as? JsonArray)?.let { icon ->
                val level = icon.getOrNull(1)?.str().orEmpty()
                AdwDot(level.ifEmpty { "plain" })
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                val whole = r["lines"]?.str() == "0"
                if (r.b("property")) {
                    Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r.s("sub").isNotEmpty()) Text(r.s("sub"), style = MaterialTheme.typography.bodyLarge, fontFamily = if (r.b("copy")) FontFamily.Monospace else null)
                } else {
                    Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = if (whole) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                    // never cut, as on the page: why a change failed stands at its end
                    if (r.s("sub").isNotEmpty()) {
                        Text(
                            r.s("sub"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = if (r.b("copy")) FontFamily.Monospace else null,
                        )
                    }
                }
            }
            // the end of the row: its bars, pills and tag, its value, its switch, its ⓘ and ⋮, then where it leads
            // (the bars only on a wide screen, as the page: on a phone they leave the name no room)
            (r["spark"] as? JsonArray)?.takeIf { androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp > 1150 }?.let { Spark(it.filterIsInstance<JsonObject>()) }
            if (!below) whose()
            if (r.s("tag").isNotEmpty()) { AdwPill(r.s("tag"), "acc"); Spacer(Modifier.width(4.dp)) }
            // (a whole sentence as the value takes half the row at most: it left the title no room at all)
            val sentence = r.s("value").length > LONG_VALUE
            if (!below && whole.isEmpty() && r.containsKey("value") && r["value"] !is JsonNull) Text(
                r.s("value"), (if (sentence) Modifier.widthIn(max = 190.dp) else Modifier).padding(end = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium, textAlign = if (sentence) TextAlign.End else null,
            )
            r.o("switch")?.let { sw ->
                val doing = sw.s("do")
                if (doing.isNotEmpty() && hands.has(doing)) Switch(checked = sw.b("on"), onCheckedChange = { hands.doIt(doing, emptyList(), askOf(sw)) }, enabled = !hands.busy)
            }
            InfoMark(r.s("info"), telling)
            beside?.let { AdwButton(it, hands, small = true); Spacer(Modifier.width(8.dp)) }
            AdwMenu(r.objs("menu"), hands, title)
            when {
                opens.isNotEmpty() -> {
                    val shape = RoundedCornerShape(9.dp)
                    val pad = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    if (open) {
                        OutlinedButton({ open = false }, enabled = !hands.busy, shape = shape, contentPadding = pad) { Text(opens, fontWeight = FontWeight.Bold) }
                    } else {
                        FilledTonalButton({ open = true }, enabled = !hands.busy, shape = shape, contentPadding = pad) { Text(opens, fontWeight = FontWeight.Bold) }
                    }
                    Spacer(Modifier.width(8.dp))
                }
                expand.isNotEmpty() -> Icon(if (open) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                go != null && hands.leads(go) && buttons.none { it.s("do") == go } -> Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                go != null && r.b("link") -> Icon(AreaIcons["out"], contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        if (whole.isNotEmpty()) Text(whole, Modifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        // its buttons under its words, at the end, as the page on a phone
        if (below) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                whose()
                Text(r.s("value"), Modifier.weight(1f).padding(start = 4.dp, end = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons.forEach { AdwButton(it, hands, small = true) } }
            }
        } else if (buttons.isNotEmpty() && beside == null) {
            FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                buttons.forEach { AdwButton(it, hands, small = true) }
            }
        }
    }
    if (expand.isNotEmpty() && open) {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).padding(start = 12.dp)) {
            val inside = dotted(expand)
            expand.forEach { x -> RowLine(); PlaceRow(x, hands, sheet, inside) }
        }
    }
}

/** The last 90 days of a service, a bar a day: full where it answered, lower where it did not. */
@Composable
private fun Spark(bars: List<JsonObject>) {
    if (bars.isEmpty()) return
    val ok = State.Ok.tone().color
    val warn = State.Warn.tone().color
    val bad = State.Bad.tone().color
    val none = MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.height(18.dp).padding(end = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        bars.takeLast(30).forEach { b ->
            val pct = (b["pct"] as? JsonPrimitive)?.doubleOrNull
            val color = when {
                pct == null -> none
                pct >= 99.9 -> ok
                pct >= 95 -> warn
                else -> bad
            }
            val h = if (pct == null || pct >= 99.9) 1f else (pct.toFloat() / 100f).coerceIn(0.25f, 1f)
            Box(Modifier.width(2.dp).height((18 * h).dp).background(color))
        }
    }
}

// ---- tiles, notes, folds, filters, a status page, a banner ----
@Composable
private fun PlaceTiles(p: JsonObject, hands: PlaceHands) {
    val tiles = p.objs("tiles")
    Column(Modifier.padding(horizontal = Side, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { t ->
                    val go = t.s("go").takeIf { it.isNotEmpty() && hands.has(it) }
                    // one that filters what is shown (Compliance, kiwi-server 16 Dec 2026) says whether it does now: ringed, as the page's
                    val filters = t["on"] != null
                    val shape = RoundedCornerShape(12.dp)
                    Surface(
                        Modifier.weight(1f).clip(shape).then(
                            if (go == null) Modifier
                            else Modifier.clickable(onClickLabel = t.s("tip").ifEmpty { null }) { hands.doIt(go, emptyList(), null) }
                                .semantics { if (filters) selected = t.b("on") },
                        ),
                        shape = shape, color = MaterialTheme.colorScheme.surfaceContainer,
                        border = if (t.b("on")) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(t.s("value"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = levelText(t.s("level")))
                            Text(t.s("label"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/**
 * Text as a machine has it (kiwi-server 748, Inspect: its status, its Compose file, its role script; secrets
 * masked on the control node): small and monospaced on a card, every line wrapped to the phone's width.
 */
@Composable
private fun PlaceCode(p: JsonObject) {
    Column(Modifier.padding(horizontal = Side, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (p.s("title").isNotEmpty()) Text(p.s("title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (p.s("desc").isNotEmpty()) Text(p.s("desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val text = remember(p.s("code")) { readableLog(p.s("code")).trimEnd() }
        androidx.compose.material3.Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(
                    text, Modifier.padding(12.dp),
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                )
            }
        }
    }
}

@Composable
private fun PlaceNote(p: JsonObject, hands: PlaceHands) {
    Column(Modifier.padding(horizontal = Side, vertical = 8.dp)) {
        // a warning's colour and dot (nothing sets a machine in RAM up again)
        if (p.b("warn")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AdwDot("warn")
                Spacer(Modifier.width(8.dp))
                Text(p.s("text"), style = MaterialTheme.typography.bodySmall, color = levelOf("warn").tone().color)
            }
        } else {
            Text(p.s("text"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        (p["links"] as? JsonArray)?.forEach { l ->
            val pair = l as? JsonArray ?: return@forEach
            val label = pair.getOrNull(0)?.str().orEmpty()
            val go = pair.getOrNull(1)?.str().orEmpty()
            if (go.isNotEmpty() && hands.has(go)) {
                OutlinedButton(
                    { hands.doIt(go, emptyList(), null) }, Modifier.padding(top = 6.dp), enabled = !hands.busy,
                    shape = RoundedCornerShape(9.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) { Text(label, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun PlaceFold(p: JsonObject, hands: PlaceHands) {
    var open by rememberSaveable(p.s("title")) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = Side, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (open) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(p.s("title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
    if (open) PlaceParts(p.objs("parts"), hands)
}

@Composable
private fun PlaceFilters(p: JsonObject, hands: PlaceHands) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
            p.objs("items").filter { hands.has(it.s("do")) }.forEach { i ->
                val on = i.b("on")
                Text(
                    i.s("label"),
                    Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .clickable { hands.doIt(i.s("do"), emptyList(), null) }.padding(vertical = 8.dp),
                    textAlign = TextAlign.Center, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                )
            }
        }
        InfoMark(p.s("info"))
    }
}

@Composable
private fun PlaceStatus(p: JsonObject, hands: PlaceHands) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(p.s("title"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (p.s("desc").isNotEmpty()) Text(p.s("desc"), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        p.objs("buttons").forEach { AdwButton(it, hands) }
    }
}

@Composable
private fun PlaceBanner(p: JsonObject, hands: PlaceHands) {
    val state = levelOf(p.s("level"))
    val tone = state.tone()
    Surface(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 8.dp), shape = RoundedCornerShape(12.dp), color = if (state == State.Unknown) MaterialTheme.colorScheme.surfaceContainerHigh else tone.container) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(p.s("title"), color = if (state == State.Unknown) MaterialTheme.colorScheme.onSurface else tone.onContainer, fontWeight = FontWeight.SemiBold)
            p.o("button")?.let { AdwButton(it, hands) }
        }
    }
}

/** A row's value longer than this is a sentence. */
private const val LONG_VALUE = 28

/** What a form's field starts with. A switch that is on is sent as 1, however the place says it (`true` was sent as that word, and read as off). */
private fun formStart(f: JsonObject): String = if (f.s("kind") == "check" && f.b("value")) "1" else f.s("value")

/** A row's value longer than this is no value but somebody's whole answer. */
private const val WHOLE_VALUE = 80

// ---- a form: its fields as entry rows, its button under them ----
@Composable
private fun PlaceForm(p: JsonObject, hands: PlaceHands) {
    val doing = p.s("do")
    if (doing.isEmpty() || !hands.has(doing)) return
    val values = remember(p.s("key"), doing) { mutableStateMapOf<String, String>().apply { p.objs("fields").forEach { f -> put(f.s("name"), formStart(f)) } } }
    Holding(hands, p.objs("fields").any { values[it.s("name")].orEmpty() != formStart(it) })
    // a field that takes a file (another network's link file): read as the share sheet's are, bounded and not on the screen's thread
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var filling by remember { mutableStateOf<String?>(null) }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        val name = filling ?: return@rememberLauncherForActivityResult
        if (uri != null) scope.launch {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FORM_FILE.text { context.contentResolver.openInputStream(uri) } }
            if (text != null) values[name] = text.trim()
        }
    }
    GroupHead(p, hands)
    // a form of a button alone (Use for data's Use it): no empty box above it
    if (p.objs("fields").isNotEmpty()) BoxedList {
        p.objs("fields").forEachIndexed { i, f ->
            if (i > 0) RowLine()
            val name = f.s("name")
            when (f.s("kind")) {
                "check" -> Row(Modifier.fillMaxWidth().turns(values[name] == "1") { values[name] = if (it) "1" else "" }.heightIn(min = 50.dp).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.s("label"))
                        if (f.s("hint").isNotEmpty()) Text(f.s("hint"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = values[name] == "1", onCheckedChange = null)
                }
                "choice" -> ChoiceRow(f.s("label"), "", f.a("options").mapNotNull { o -> (o as? JsonArray)?.let { it.getOrNull(0)?.str().orEmpty() to it.getOrNull(1)?.str().orEmpty() } }, values[name].orEmpty()) { values[name] = it }
                else -> Column {
                    EntryRow(f.s("label"), f.s("hint"), values[name].orEmpty(), password = f.s("kind") == "password", number = f.b("number"), lines = if (f.s("kind") == "text") 6 else 1) { values[name] = it }
                    if (f.b("file")) {
                        OutlinedButton(onClick = { filling = name; pick.launch(arrayOf("*/*")) }, Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            Text(stringResource(R.string.link_open_file))
                        }
                    }
                }
            }
        }
    }
    val submit = p.o("submit") ?: JsonObject(mapOf("label" to JsonPrimitive(stringResource(R.string.save)), "do" to JsonPrimitive(doing), "style" to JsonPrimitive("suggested")))
    Row(Modifier.padding(horizontal = Side, vertical = 8.dp)) {
        val ready = p.objs("fields").all { f -> fieldFits(f, values[f.s("name")].orEmpty()) }
        AdwButton(JsonObject(submit + ("do" to JsonPrimitive(doing))), if (ready) hands else hands.copy(busy = true), typed = {
            p.objs("fields").mapNotNull { f ->
                val v = values[f.s("name")].orEmpty()
                if (f.s("kind") == "check" && v.isEmpty()) null else f.s("name") to v
            }
        })
    }
}

@Composable
private fun EntryRow(label: String, hint: String, value: String, password: Boolean = false, number: Boolean = false, lines: Int = 1, info: String = "", onChange: (String) -> Unit) {
    if (password) KeepOutOfScreenshots()
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label) },
        placeholder = { if (hint.isNotEmpty()) Text(hint) },
        trailingIcon = if (info.isEmpty()) null else ({ InfoMark(info) }),
        singleLine = lines == 1, minLines = lines,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else if (number) KeyboardType.Number else KeyboardType.Text),
        keyboardActions = KeyboardActions.Default,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ChoiceRow(title: String, sub: String, options: List<Pair<String, String>>, value: String, info: String = "", enabled: Boolean = true, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val chosen = options.firstOrNull { it.first == value }?.second ?: value
    // a long one (a sentence) stands under the title: beside it, it would leave the title one letter's width
    val below = chosen.length > 24
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // the menu opens under the whole row and is as wide: never a box beside its arrow
        ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it && enabled }, modifier = Modifier.weight(1f)) {
            Row(
                Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title)
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (below) Text(chosen, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!below) Text(chosen, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
            }
            ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHighest) {
                options.forEach { (v, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onChange(v) }) }
            }
        }
        InfoMark(info)
    }
}

// ---- a sheet: groups of settings saved together, one Save at the foot ----
/** What is typed or switched in a sheet, by each field's name, beside what it was. */
internal class SheetState(
    val values: SnapshotStateMap<String, String>, val was: Map<String, String>, val multi: SnapshotStateMap<String, Set<String>>, val clear: SnapshotStateMap<String, Boolean>,
    private val fields: Map<String, JsonObject> = emptyMap(), val lists: Map<String, Set<String>> = multi.toMap(),
    /** Changed before the list was searched, its row not there now: sent as it was changed, in place of what the page sends for it unseen. */
    val aside: Map<String, Changed> = emptyMap(),
) {
    class Changed(val field: JsonObject, val value: String, val multi: Set<String>)

    val changed: Int get() = values.count { (k, v) -> was[k] != v } + clear.count { it.value } + aside.size

    /** What a person changed so far, by the fields' names. */
    fun changes(): Map<String, Changed> = aside + fields.filter { (name, _) -> values[name] != was[name] || multi[name] != lists[name] }
        .mapValues { (name, f) -> Changed(f, values[name].orEmpty(), multi[name].orEmpty()) }

    /** Whether [f] is asked now: a new account's fields only while *New account…* is chosen, its role only for a controller (kiwi-server 2.454, `when`). */
    fun shows(f: JsonObject): Boolean = when (f.s("when")) {
        "new_account" -> values["person"] == io.github.derlocke_ng.kiwi.core.PersonField.NEW
        "new_controller" -> values["person"] == io.github.derlocke_ng.kiwi.core.PersonField.NEW && values["manage"].let { it == null || it == "yes" }
        else -> true
    }

    /** Something that has to be said is not said yet: the page's browser does not send it either. */
    fun lacks(fields: List<JsonObject>): Boolean = fields.any { it.b("required") && shows(it) && values[it.s("name")].isNullOrBlank() }

    /** The switch [f] turned. One that goes `with` another is on whenever that one is, and one it `ties` comes on with it (ui.tied): as on the page. */
    fun turn(f: JsonObject, on: Boolean) {
        val with = f.s("with")
        values[f.s("name")] = if (on || with.isNotEmpty() && values[with] == "yes") "yes" else ""
        val ties = f.s("ties")
        if (on && ties in values) values[ties] = "yes"
    }
}

private fun fieldValue(f: JsonObject): String = when (val v = f["value"]) {
    is JsonPrimitive -> if (v.booleanOrNull != null) (if (v.booleanOrNull == true) "yes" else "") else v.str()
    else -> ""
}

private fun fieldsOf(parts: List<JsonObject>): List<JsonObject> = parts.flatMap { p ->
    p.objs("rows").flatMap { r -> listOfNotNull(r.o("field")) + r.objs("expand").mapNotNull { it.o("field") } } + fieldsOf(p.objs("parts"))
}

/** What stands at the foot of the screen, over what is scrolled: the bars of the sheets that were changed, by what their button does. */
internal val LocalFoot = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.snapshots.SnapshotStateMap<String, @Composable () -> Unit>?> { null }

@Composable
private fun PlaceSheet(p: JsonObject, hands: PlaceHands) {
    val save = p.objs("buttons").firstOrNull() ?: return
    if (!hands.has(save.s("do"))) return
    val fields = fieldsOf(p.objs("parts"))
    // a list in it is searched, or shows 50 more: the rows come anew, and what was changed stays changed (a read for any other reason starts over)
    val shown = remember { arrayOfNulls<Pair<String, SheetState>>(1) }
    val state = remember(p) {
        val changes = shown[0]?.takeIf { it.first != hands.looks }?.second?.changes().orEmpty()
        val start = fields.associate { it.s("name") to fieldValue(it) }
        val lists = fields.filter { it.s("kind") == "multi" }.associate { f -> f.s("name") to f.a("value").map { it.str() }.toSet() }
        val (here, aside) = changes.toList().partition { (name, _) -> fields.any { it.s("name") == name && it.s("kind") != "hidden" } }
        SheetState(
            mutableStateMapOf<String, String>().apply { putAll(start); here.forEach { (name, c) -> put(name, c.value) } }, start,
            mutableStateMapOf<String, Set<String>>().apply { putAll(lists); here.forEach { (name, c) -> if (name in lists) put(name, c.multi) } },
            mutableStateMapOf(), fields.associateBy { it.s("name") }, lists, aside.toMap(),
        ).also { shown[0] = hands.looks to it }
    }
    val lists = state.lists
    Holding(hands, state.changed > 0 || state.multi.toMap() != lists)
    p.objs("parts").forEach { part ->
        when (part.s("kind")) {
            "group" -> PlaceGroup(part, hands, state)
            else -> PlaceParts(listOf(part), hands)
        }
    }
    val pairs = { f: JsonObject, v: String, multi: Set<String> ->
        val name = f.s("post").ifEmpty { "f:" + f.s("name") }
        when (f.s("kind")) {
            // (Settings sends a switch turned off as its "off"; a sheet's is not sent when off)
            "switch" -> (if (f.s("post").isEmpty()) listOf(name to f.s("off").ifEmpty { "no" }) else emptyList()) + (if (v == "yes") listOf(name to "yes") else emptyList())
            "multi" -> listOf("multi:" + f.s("name") to "1") + multi.map { name to it }
            "password" -> (if (v.isNotEmpty()) listOf(name to v) else emptyList()) + (if (state.clear[f.s("name")] == true) listOf("clear:" + f.s("name") to "1") else emptyList())
            else -> listOf(name to v)
        }
    }
    val typed = {
        fields.filter { state.shows(it) && it.s("name") !in state.aside }.flatMap { f -> pairs(f, state.values[f.s("name")].orEmpty(), state.multi[f.s("name")].orEmpty()) } +
            state.aside.values.flatMap { c -> pairs(c.field, c.value, c.multi) }
    }
    // the bar at the foot: what is saved, then the buttons (Save and apply says so with then=apply)
    val bar by rememberUpdatedState<@Composable () -> Unit> {
        Row(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (state.changed > 0) stringResource(R.string.sheet_changed, state.changed) else p.s("note"),
                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val ready = if (state.lacks(fields)) hands.copy(busy = true) else hands
            p.objs("buttons").forEach { b -> AdwButton(b, ready, typed = { typed() + ("then" to if (b.s("do").startsWith("settings-apply")) "apply" else "") }) }
        }
    }
    // changed, it stays at the screen's foot, as the page's does on a phone: Save stood under fifty rows of the next list (1 Jan 2027)
    val foot = LocalFoot.current
    val changed = state.changed > 0 || state.multi.toMap() != lists
    if (foot == null || !changed) bar() else DisposableEffect(foot, save.s("do")) {
        foot[save.s("do")] = { bar() }
        onDispose { foot.remove(save.s("do")) }
    }
}

@Composable
private fun FieldRow(r: JsonObject, f: JsonObject, hands: PlaceHands, sheet: SheetState) {
    val name = f.s("name")
    val title = r.s("title")
    val error = f.s("error")
    Column(Modifier.fillMaxWidth()) {
        when (f.s("kind")) {
            "hidden" -> return
            "switch" -> Row(Modifier.fillMaxWidth().turns(sheet.values[name] == "yes") { sheet.turn(f, it) }.heightIn(min = 50.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title)
                    if (r.s("sub").isNotEmpty()) Text(r.s("sub"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (f.b("set")) AdwPill(stringResource(R.string.set_here), "dim")
                InfoMark(f.s("help"))
                Switch(checked = sheet.values[name] == "yes", onCheckedChange = null)
            }
            "choice" -> ChoiceRow(title, r.s("sub"), f.objs("options").map { it.s("value") to it.s("label") }, sheet.values[name].orEmpty(), info = f.s("help")) { sheet.values[name] = it }
            "multi" -> {
                Text(title, Modifier.padding(start = 12.dp, top = 12.dp))
                f.objs("options").forEach { o ->
                    val v = o.s("value")
                    val on = v in sheet.multi[name].orEmpty()
                    Row(Modifier.fillMaxWidth().turns(on) { sheet.multi[name] = if (it) sheet.multi[name].orEmpty() + v else sheet.multi[name].orEmpty() - v }.heightIn(min = 50.dp).padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(o.s("label"))
                            if (o.s("sub").isNotEmpty()) Text(o.s("sub"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = on, onCheckedChange = null)
                    }
                }
            }
            "password" -> {
                EntryRow(title, f.s("hint"), sheet.values[name].orEmpty(), password = true, info = f.s("help")) { sheet.values[name] = it }
                if (f.b("set")) Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = sheet.clear[name] == true, onCheckedChange = { sheet.clear[name] = it })
                    Text(stringResource(R.string.remove_it))
                }
            }
            "text" -> EntryRow(title, f.s("hint"), sheet.values[name].orEmpty(), lines = if (f.s("type") == "list") 2 else 4, info = f.s("help")) { sheet.values[name] = it }
            else -> EntryRow(title, f.s("hint"), sheet.values[name].orEmpty(), number = f.s("type") == "int", info = f.s("help")) { sheet.values[name] = it }
        }
        if (error.isNotEmpty()) Text(error, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        r.objs("buttons").takeIf { it.isNotEmpty() }?.let { bs -> Row(Modifier.padding(horizontal = 8.dp)) { bs.forEach { AdwButton(it, hands, small = true) } } }
    }
}

// ---- tables: the Machines table, and a table whose rows say their cells (Devices, Desktops) ----
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Counts(p: JsonObject, hands: PlaceHands) {
    val counts = p.objs("counts")
    if (counts.isEmpty()) return
    FlowRow(Modifier.padding(horizontal = Side, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        counts.forEach { c ->
            val on = c.b("on")
            val color = levelText(c.s("level"))
            Text(
                c.s("label"),
                Modifier.clip(RoundedCornerShape(9.dp))
                    .background(if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(enabled = c.s("go").isNotEmpty()) { hands.doIt(c.s("go"), emptyList(), null) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceMachineTable(p: JsonObject, hands: PlaceHands) {
    Counts(p, hands)
    val filter = p.o("filter")
    var q by rememberSaveable(filter?.s("q")) { mutableStateOf(filter?.s("q").orEmpty()) }
    Row(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            q, { q = it }, Modifier.weight(1f), singleLine = true,
            // the page's whole hint is cut off in the middle on a phone: its first word
            placeholder = { Text(filter?.s("placeholder").orEmpty().substringBefore(':'), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            shape = RoundedCornerShape(50),
            keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { hands.doIt("/machines" + if (q.isBlank()) "" else "?q=" + java.net.URLEncoder.encode(q.trim(), "UTF-8"), emptyList(), null) }),
        )
        AdwMenu(p.objs("menu"), hands, stringResource(R.string.for_every_machine))
    }
    // every button of the table in sight, Update network too: never folded into the ⋮ on a phone
    FlowRow(Modifier.padding(horizontal = Side), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        p.objs("buttons").forEach { AdwButton(it, hands) }
    }
    // the ticked ones (the page's selection): machines by `host`, desktops by `desk`, sent with the bar's button
    val ticked = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val bar = p.o("bar")
    val machinesTicked = ticked.filterValues { !it }.keys.toList()
    val desksTicked = ticked.filterValues { it }.keys.toList()
    if (bar != null && ticked.isNotEmpty()) {
        Surface(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 8.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ticked_count, ticked.size), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    androidx.compose.material3.OutlinedButton(onClick = { ticked.clear() }) { Text(stringResource(R.string.cancel)) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val sent = { machinesTicked.map { "host" to it } + desksTicked.map { "desk" to it } }
                    val apply = listOf("Apply to the ticked machines now?", "Apps that changed restart for a moment.", "Apply")
                    val rows = p.objs("groups").flatMap { it.objs("rows") }.filter { it.s("name") in machinesTicked }
                    if (machinesTicked.isNotEmpty()) bar.objs("machines").forEach { b ->
                        // (a switch with `when` is in the question only where a ticked row has that field; kiwi-server 2.462)
                        val switch = b.o("switch")?.takeIf { sw -> sw.s("when").let { w -> w.isEmpty() || rows.any { it.b(w) } } }
                        val withAsk = if (askOf(b) == null && b.s("do") == "ticked:apply") JsonObject(b + ("ask" to JsonArray(apply.map { JsonPrimitive(it) })))
                        else if (switch != null && b.a("ask").size == 3) JsonObject(b + ("ask" to JsonArray(b.a("ask") + switch))) else b
                        AdwButton(withAsk, hands, typed = sent, small = true)
                    }
                    if (desksTicked.isNotEmpty()) bar.objs("desktops").forEach { b -> AdwButton(b, hands, typed = sent, small = true) }
                }
            }
        }
    } else if (bar != null && bar.s("hint").isNotEmpty() && p.objs("groups").any { g -> g.objs("rows").any { it.b("tick") } }) {
        Text(bar.s("hint").trimEnd(':'), Modifier.padding(horizontal = Side, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    p.objs("groups").forEach { g ->
        var folded by rememberSaveable(g.s("title")) { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().clickable { folded = !folded }.padding(start = Side, end = Side, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (folded) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(g.s("title"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(" (${g.s("n")}) ", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (g.b("fine")) {
                Text(stringResource(R.string.all_ok), color = State.Ok.tone().color, style = MaterialTheme.typography.bodySmall)
            } else {
                // one text, so a site with many states goes onto a second line at a whole count ("1 suspended"), never inside a word
                Text(
                    buildAnnotatedString {
                        (g["counts"] as? JsonArray)?.mapNotNull { it as? JsonArray }?.forEachIndexed { i, pair ->
                            if (i > 0) append(" · ")
                            withStyle(SpanStyle(color = levelText(pair.getOrNull(1)?.str().orEmpty()))) { append(pair.getOrNull(0)?.str().orEmpty().replace(' ', '\u00A0')) }
                        }
                    },
                    Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (folded) return@forEach
        BoxedList {
            // the group's own tick: all of its machines and desktops at once
            val tickable = g.objs("rows").filter { it.b("tick") && bar != null }
            if (tickable.isNotEmpty()) {
                val all = tickable.all { it.s("name") in ticked }
                Row(Modifier.fillMaxWidth().clickable { tickable.forEach { t -> if (all) ticked.remove(t.s("name")) else ticked[t.s("name")] = t.b("desk") } }.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = all, onCheckedChange = { on -> tickable.forEach { t -> if (on) ticked[t.s("name")] = t.b("desk") else ticked.remove(t.s("name")) } })
                    Text(stringResource(R.string.tick_all), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                RowLine()
            }
            g.objs("rows").forEachIndexed { i, r ->
                if (i > 0) RowLine()
                val go = r.s("go").takeIf { it.isNotEmpty() && hands.has(it) }
                val name = r.s("name")
                val tick = r.b("tick") && bar != null
                Row(Modifier.fillMaxWidth().then(if (go != null) Modifier.clickable { hands.doIt(go, emptyList(), null) } else Modifier).heightIn(min = 50.dp).padding(start = if (tick) 0.dp else 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (tick) Checkbox(checked = name in ticked, onCheckedChange = { on -> if (on) ticked[name] = r.b("desk") else ticked.remove(name) })
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(r.s("name"), Modifier.alignByBaseline(), fontWeight = FontWeight.Bold)
                            val tags = r.a("tags").map { it.str() }.filter { it.isNotEmpty() }
                            if (tags.isNotEmpty()) Text("  " + tags.joinToString(" · "), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (r.s("sub").isNotEmpty()) Text(r.s("sub"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // its load, the table's column the phone has no room for (kiwi-server 2.439: "CPU 10 % · RAM 32 % · Disk 23 %")
                        if (r.s("load").isNotEmpty()) Text(r.s("load"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        (r["backup"] as? JsonArray)?.let { bk ->
                            val text = bk.getOrNull(0)?.str().orEmpty()
                            if (text.isNotEmpty() && text != "–") Text(stringResource(R.string.row_backup, text), style = MaterialTheme.typography.bodySmall, color = levelText(bk.getOrNull(1)?.str().orEmpty()).takeIf { bk.getOrNull(1)?.str() in setOf("warn", "bad") } ?: MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    (r["state"] as? JsonArray)?.let { st -> AdwPill(st.getOrNull(0)?.str().orEmpty(), st.getOrNull(1)?.str().orEmpty()) }
                    if (go != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (p.s("empty").isNotEmpty()) Text(p.s("empty"), Modifier.padding(horizontal = Side, vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    MoreRow(p, hands)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceGrid(p: JsonObject, hands: PlaceHands) {
    GroupHead(p, hands)
    ListSearch(p, hands)
    Counts(p, hands)
    val cols = p.a("cols").mapNotNull { c -> (c as? JsonArray)?.let { it.getOrNull(0)?.str().orEmpty() to it.getOrNull(1)?.str().orEmpty() } }
    p.objs("groups").forEach { g ->
        if (g.s("title").isNotEmpty()) Text(g.s("title"), Modifier.padding(start = Side, top = 12.dp, bottom = 6.dp), fontWeight = FontWeight.Bold)
        val rows = g.objs("rows")
        if (rows.isEmpty()) return@forEach
        BoxedList {
            rows.forEachIndexed { i, r ->
                if (i > 0) RowLine()
                val go = r.s("go").takeIf { it.isNotEmpty() && hands.has(it) }
                Row(Modifier.fillMaxWidth().then(if (go != null) Modifier.clickable { hands.doIt(go, emptyList(), null) } else Modifier).heightIn(min = 50.dp).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(r.s("name"), fontWeight = FontWeight.Bold)
                        if (r.s("sub").isNotEmpty()) Text(r.s("sub"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        // its cells, each under its column's name, in a line that wraps
                        val cells = r.o("cells")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            cols.forEach { (key, head) ->
                                val c = cells?.o(key) ?: return@forEach
                                val text = c.s("text")
                                val pill = (c["pill"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
                                // (a dash fills a column of the page's table; without columns it says nothing)
                                if (text.isEmpty() || text == "–") return@forEach
                                if (pill != null) {
                                    AdwPill(text, pill)
                                } else {
                                    Text(
                                        (if (head.isNotEmpty() && key !in setOf("name", "state")) headWord(head) + ": " else "") + text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (c.b("dim")) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        fontFamily = if (c.b("mono")) FontFamily.Monospace else null,
                                    )
                                }
                            }
                        }
                    }
                    AdwMenu(r.objs("menu"), hands, r.s("name"))
                    if (go != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (p.s("empty").isNotEmpty() && p.objs("groups").all { it.objs("rows").isEmpty() }) Text(p.s("empty"), Modifier.padding(horizontal = Side, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    MoreRow(p, hands)
}

/** A column's head as a word of a sentence: "VPN ADDRESS" stands over a column, "VPN address" before its value. */
internal fun headWord(head: String): String =
    if (head.any { it.isLowerCase() }) head
    else head.split(' ').mapIndexed { i, w -> if (w in SHORT_FORMS) w else if (i == 0) w.lowercase().replaceFirstChar { it.uppercase() } else w.lowercase() }.joinToString(" ")

private val SHORT_FORMS = setOf("VPN", "VM", "OS", "IP", "DNS", "MAC", "CPU", "RAM", "ID", "CA", "SSH", "LAN")

// ---- a machine's or a desktop's head: its dot, name and state, its line, story and chips; its tabs ----
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaceHero(h: JsonObject) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // its name stands in the header bar right above: here its state and what else is said of it in a word
        val chips = h.a("chips").mapNotNull { c -> (c as? JsonArray)?.let { it.getOrNull(0)?.str().orEmpty() to it.getOrNull(1)?.str().orEmpty() } }
        val pill = (h["pill"] as? JsonArray)?.let { it.getOrNull(0)?.str().orEmpty() to it.getOrNull(1)?.str().orEmpty() }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            AdwDot(h.s("dot"), big = true)
            (listOfNotNull(pill) + chips).forEach { (t, k) -> AdwPill(t, k) }
        }
        if (h.s("line").isNotEmpty()) Text(h.s("line"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (h.s("story").isNotEmpty()) Text(h.s("story"), style = MaterialTheme.typography.bodyMedium)
        if (h.s("pending").isNotEmpty()) Text(h.s("pending"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = State.Warn.tone().color)
    }
}

/** The place's tabs (Kiwi Server's view switcher): the one shown marked; another opens its own place. */
@Composable
internal fun PlaceTabs(tabs: List<JsonObject>, on: String, onTab: (String) -> Unit) {
    if (tabs.isEmpty()) return
    androidx.compose.material3.ScrollableTabRow(
        selectedTabIndex = tabs.indexOfFirst { it.s("key") == on }.coerceAtLeast(0),
        edgePadding = Side,
        containerColor = Color.Transparent,
    ) {
        tabs.forEach { t ->
            androidx.compose.material3.Tab(selected = t.s("key") == on, onClick = { if (t.s("key") != on) onTab(t.s("to")) }, text = { Text(t.s("title")) })
        }
    }
}

/** A machine's details as Kiwi knows them from the network's list: its role, system, VPN address and apps. */
@Composable
internal fun MachineDetails(m: io.github.derlocke_ng.kiwi.core.Machine) {
    BoxedList(Modifier.padding(vertical = 8.dp)) {
        listOf(
            R.string.details_role to m.role,
            R.string.details_system to m.target,
            R.string.details_vpn to m.vpnIp,
            R.string.details_apps to m.modules.joinToString(", "),
        ).filter { it.second.isNotEmpty() }.forEachIndexed { i, (label, value) ->
            if (i > 0) RowLine()
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value)
            }
        }
    }
}

/** A `do` of Kiwi's own: what follows is the address of something shown once (a group's `secret`). */
internal const val SECRET = "kiwi:secret:"

/** A menu entry's section, as ui.menu_lines sorts it: its number, what stands `apart` last. */
private fun menuSection(e: JsonObject): Int = if (e.b("apart")) 99 else e["section"]?.str()?.toIntOrNull() ?: 0

/** Whether what is typed in a form's field is what the page's form asks before it sends (required, minlength, pattern). */
internal fun fieldFits(f: JsonObject, v: String): Boolean {
    if (f.s("kind") == "check") return true
    if (v.isEmpty()) return !f.b("required")
    f["minlength"]?.str()?.toIntOrNull()?.let { if (v.length < it) return false }
    // as the browser takes a pattern: the whole value
    f.s("pattern").takeIf { it.isNotEmpty() }?.let { p -> runCatching { Regex(p) }.getOrNull()?.let { if (!it.matches(v)) return false } }
    return true
}

/** One file read into a form at a time, at most 64 KiB, given up after ten seconds. */
private val FORM_FILE = io.github.derlocke_ng.kiwi.SharedRead(64 * 1024)
