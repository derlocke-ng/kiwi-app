package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.res.pluralStringResource
import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Card
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Act
import io.github.derlocke_ng.kiwi.core.Change
import io.github.derlocke_ng.kiwi.core.Field
import io.github.derlocke_ng.kiwi.core.Saved
import io.github.derlocke_ng.kiwi.core.SettingsForm
import io.github.derlocke_ng.kiwi.core.SettingsItem
import io.github.derlocke_ng.kiwi.core.SettingsLayout
import io.github.derlocke_ng.kiwi.core.SettingsPages
import io.github.derlocke_ng.kiwi.core.SettingsPart

/**
 * The settings of one machine ([host]) or of every machine (null), as the control page's form
 * has them: the everyday ones, and the rest behind More. Only what is changed here is sent,
 * with Save or Save & apply; the control node checks every value.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    host: String?,
    form: Shown<SettingsForm>,
    busy: Boolean,
    saved: Saved?,
    onRead: () -> Unit,
    onSave: (changes: Map<String, Change>, apply: Boolean) -> Unit,
    saves: Int = 0,
    /** The section shown first (the pictures'). */
    start: String? = null,
    /** Fetch and save the file at this path (Documents for audits); null: not offered. */
    onDownload: ((path: String) -> Unit)? = null,
    /** Open a place of the control page (a field's button: Data disks' "Disks it has…"); null: such buttons are left out. */
    onOpen: ((path: String) -> Unit)? = null,
) {
    LaunchedEffect(host) { onRead() }
    val ways = FieldWays(onOpen, onDownload)
    // only this machine's form: one of another machine, read before, is not shown here
    val read = form.value?.takeIf { it.host == host }
    // what the owner changed, until the form is read again (after a save)
    val edits = remember(read, saves) { mutableStateMapOf<String, Change>() }
    // as the page: the everyday groups open, the others folded to their title; "More settings" per group
    var opened by rememberSaveable(host) { mutableStateOf(listOf<String>()) }
    var onlySet by rememberSaveable(host) { mutableStateOf(false) }
    var query by rememberSaveable(host) { mutableStateOf("") }
    val wrong = saved?.wrong.orEmpty()
    fun flip(id: String) {
        opened = if (id in opened) opened - id else opened + id
    }
    // the page's layout: a section opened from the list of sections, back to the list first
    val layout = read?.layout
    var section by rememberSaveable(host) { mutableStateOf<String?>(null) }
    // a link of the page to one section (`?section=`): opened once its layout came, by the name the page gives it now
    var started by rememberSaveable(host) { mutableStateOf(start.isNullOrEmpty()) }
    // the section a link opened: back from it leads back where the link was (Overview's Domain), not to the list
    var linked by rememberSaveable(host) { mutableStateOf<String?>(null) }
    LaunchedEffect(layout) {
        if (!started && layout != null) {
            started = true
            val key = layout.at.ifEmpty { start.orEmpty() }
            if (layout.sections.any { it.key == key }) {
                section = key
                linked = key
            }
        }
    }
    val inSection = layout?.sections?.firstOrNull { it.key == section }
    BackHandler(inSection != null && section != linked) { section = null }
    // what was wrong is shown: its section open, as the page does (`at`)
    LaunchedEffect(saved) { wrong.keys.firstNotNullOfOrNull { layout?.sectionOf(it) }?.let { section = it.key } }
    Column(Modifier.fillMaxSize()) {
        // (a section opened starts at its top, and the list stays where it was left)
        val listScroll = rememberScrollState()
        val sectionScroll = androidx.compose.runtime.key(section) { rememberScrollState() }
        val scroll = if (inSection == null) listScroll else sectionScroll
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(bottom = 16.dp)) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val whose = host ?: stringResource(R.string.settings_every)
                if (inSection != null) {
                    Title(inSection.title, whose)
                } else {
                    Title(whose, if (host != null) stringResource(R.string.settings) else "")
                    Text(
                        stringResource(if (host == null) R.string.settings_every_what else R.string.settings_what),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (form.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
            Trouble(form.problem, form.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            // read for the first time: the big indicator, as F-Droid shows it
            if (form.loading && form.value == null) {
                BigLoading(Modifier.height(320.dp))
                return@Column
            }
            if (read == null) return@Column
            if (layout != null) {
                PagesBody(read, layout, inSection, { section = it }, edits, wrong, busy, query, { query = it }, onlySet, { onlySet = it }, onDownload, ways)
                return@Column
            }
            if (read.groups.sumOf { it.fields.size } > 12 || query.isNotEmpty()) OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text(stringResource(R.string.settings_find)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                singleLine = true,
                shape = CircleShape,
            )
            if (host != null) {
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !onlySet, onClick = { onlySet = false }, label = { Text(stringResource(R.string.settings_all)) })
                    FilterChip(selected = onlySet, onClick = { onlySet = true }, label = { Text(stringResource(R.string.settings_only_set, host)) })
                }
            }
            // the parts that are on, as chosen here now: a part's own group shows only while it is on
            val partsField = read.groups.flatMap { it.fields }.firstOrNull { it.type == "modules" }
            val partsOn = partsField?.let { f -> (edits[f.name] as? Change.Modules)?.names ?: f.modules ?: f.inheritedModules.orEmpty() }
            val q = query.trim()
            fun matches(f: Field) = q.isEmpty() || f.label.contains(q, true) || f.help.contains(q, true) || f.name.contains(q, true)
            fun kept(f: Field) = matches(f) && (!onlySet || f.set || f.name in edits)
            val groups = read.groups.filter { g -> g.module.isEmpty() || (partsOn?.let { g.module in it } ?: !g.off) }
            var shown = 0
            groups.forEach { group ->
                val fields = group.fields.filter(::kept)
                if (fields.isEmpty()) return@forEach
                shown++
                val changed = group.fields.count { it.name in edits }
                // searching or only what is set: everything found is shown, nothing folded
                val open = q.isNotEmpty() || onlySet || !group.advanced || group.id in opened
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    ListItem(
                        headlineContent = { Text(group.title, fontWeight = FontWeight.SemiBold) },
                        supportingContent = if (!open || changed > 0) {
                            {
                                Text(
                                    listOfNotNull(
                                        pluralStringResource(R.plurals.settings_count, group.fields.size, group.fields.size).takeIf { !open },
                                        stringResource(R.string.settings_set_here, group.fields.count { it.set }).takeIf { !open && host != null && group.fields.any { it.set } },
                                        stringResource(R.string.settings_changed, changed).takeIf { changed > 0 },
                                    ).joinToString(" · "),
                                )
                            }
                        } else {
                            null
                        },
                        trailingContent = if (group.advanced && q.isEmpty() && !onlySet) {
                            { Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null) }
                        } else {
                            null
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = if (group.advanced && q.isEmpty() && !onlySet) Modifier.clickable { flip(group.id) } else Modifier,
                    )
                    if (open) {
                        if (group.help.isNotEmpty()) {
                            Text(group.help, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        val moreId = "more " + group.id
                        val showMore = q.isNotEmpty() || onlySet || moreId in opened
                        val everyday = fields.filter { !it.more }
                        val more = fields.filter { it.more }
                        (if (showMore) everyday + more else everyday).forEach { f ->
                            FieldRow(f, edits[f.name], host != null, wrong[f.name], enabled = !busy, ways) { change ->
                                if (change == null) edits.remove(f.name) else edits[f.name] = change
                            }
                        }
                        if (more.isNotEmpty() && q.isEmpty() && !onlySet) {
                            TextButton(onClick = { flip(moreId) }, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(stringResource(if (showMore) R.string.settings_less else R.string.settings_more_n, more.size))
                                androidx.compose.material3.Icon(if (showMore) androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp else androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown, contentDescription = null)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
            if (shown == 0) {
                Text(
                    stringResource(if (q.isNotEmpty()) R.string.settings_none_found else R.string.settings_none_set),
                    Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider()
        Surface {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                val said = when {
                    saved == null -> null
                    saved.wrong.isNotEmpty() -> saved.error ?: stringResource(R.string.settings_not_saved)
                    saved.error != null -> saved.error
                    // what brings it to the machines, as the page says it after Save (kiwi-server 1248)
                    saved.said.isNotEmpty() -> saved.said
                    else -> stringResource(R.string.settings_saved, saved.saved)
                }
                said?.let { Text(it, color = if (saved?.wrong?.isNotEmpty() == true || saved?.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { onSave(edits.toMap(), true) }, enabled = !busy && !form.loading && edits.isNotEmpty()) { Text(stringResource(R.string.save_apply)) }
                    OutlinedButton(onClick = { onSave(edits.toMap(), false) }, enabled = !busy && !form.loading && edits.isNotEmpty()) { Text(stringResource(R.string.save)) }
                }
            }
        }
    }
}

/**
 * What a setting is for, as it stands under it: one line. A longer help is its first sentence where that is
 * short enough, and all of it behind the ⓘ (second), as the control page does with a long one.
 */
internal fun shortHelp(help: String): Pair<String, String> {
    if (help.length <= ONE_LINE) return help to ""
    val first = help.split(SENTENCE_END, limit = 2).first().trim().trimEnd('.')
    return (if (first.length <= ONE_LINE) first else "") to help
}

private const val ONE_LINE = 52

// a sentence ends at its full stop, at a semicolon or a dash, not at "e.g."
private val SENTENCE_END = Regex("""(?<!e\.g|i\.e)\.\s+|;\s+|\s+[—–]\s+""")

/** The start of a long block of text, where it is only mentioned: three lines, and that there is more. */
internal fun fewLines(text: String): String = text.lines().let { if (it.size <= 3) text else it.take(3).joinToString("\n") + "\n…" }

/** One setting, by its kind; [change] is what the owner made of it here, or null. */
@OptIn(ExperimentalLayoutApi::class)
/** What a field's buttons can do here: open a place, save a file. A copy needs neither. */
internal class FieldWays(val open: ((String) -> Unit)?, val download: ((String) -> Unit)?) {
    fun can(act: Act): Boolean = when (act) {
        is Act.Open -> open != null && !act.to.startsWith("https://")
        is Act.Download -> download != null
        is Act.Copy -> true
        else -> false
    }
}

/** A field with its own buttons under it, as the page has them (kiwi-server 1279). */
@Composable
private fun FieldRow(f: Field, change: Change?, ofOne: Boolean, wrong: String?, enabled: Boolean, ways: FieldWays, onChange: (Change?) -> Unit) {
    FieldInput(f, change, ofOne, wrong, enabled, onChange)
    val buttons = f.buttons.filter { ways.can(it.act) }
    if (buttons.isEmpty()) return
    val context = androidx.compose.ui.platform.LocalContext.current
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        buttons.forEach { b ->
            val onClick: () -> Unit = {
                when (val act = b.act) {
                    is Act.Open -> ways.open?.invoke(act.to)
                    is Act.Download -> ways.download?.invoke(act.path)
                    is Act.Copy -> copy(context, "Kiwi", act.text)
                    else -> {}
                }
            }
            if (b.style == "suggested") {
                Button(onClick, enabled = enabled) { Text(b.label) }
            } else {
                OutlinedButton(onClick, enabled = enabled) { Text(b.label) }
            }
        }
    }
}

@Composable
private fun FieldInput(f: Field, change: Change?, ofOne: Boolean, wrong: String?, enabled: Boolean, onChange: (Change?) -> Unit) {
    // what the field says when nothing is set here: what every machine has
    val inherited = f.inherited?.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.settings_inherited, if (f.yaml) fewLines(it) else it) }
    val (line, all) = shortHelp(f.help)
    val info: (@Composable () -> Unit)? = if (all.isEmpty()) null else ({ InfoMark(all) })
    val supporting = wrong ?: inherited?.takeIf { f.value == null && ofOne }.let { from -> listOfNotNull((if (from != null) line.trimEnd('.') else line).takeIf { it.isNotEmpty() }, from) }.joinToString(" · ")
    when {
        f.type == "bool" -> {
            val on = (change as? Change.Yes)?.on ?: (f.shown == "yes" || f.shown == "true")
            ListItem(
                modifier = Modifier.turns(on, enabled = enabled) { now ->
                    val was = f.shown == "yes" || f.shown == "true"
                    onChange(if (now == was) null else Change.Yes(now))
                },
                headlineContent = { Text(f.label) },
                supportingContent = supporting.takeIf { it.isNotEmpty() }?.let { { Text(it, color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) } },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        info?.invoke()
                        Switch(checked = on, enabled = enabled, onCheckedChange = null)
                    }
                },
            )
        }
        f.type == "enum" -> {
            var choosing by remember { mutableStateOf(false) }
            val current = (change as? Change.Text)?.text ?: f.shown
            val chosen = f.choices.firstOrNull { it.value == current }?.label ?: current.ifEmpty { "–" }
            // the value at the end of the row with its arrow, as everywhere; a long one under the name. What it is for
            // stands apart from it, small: "poweroff · poweroff: remove the media" was read by nobody
            val below = chosen.length > 18
            ListItem(
                headlineContent = { Text(f.label) },
                supportingContent = if (!below && wrong == null && supporting.isEmpty()) null else {
                    {
                        Column {
                            if (below) Text(chosen, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                            if (supporting.isNotEmpty()) Text(supporting, color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        info?.invoke()
                        if (!below) Text(chosen, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                modifier = Modifier.clickable(enabled = enabled) { choosing = true },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            if (choosing) {
                AlertDialog(
                    onDismissRequest = { choosing = false },
                    title = { Text(f.label) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            val choices = f.choices.map { it.value to it.label } + if (ofOne && f.value != null) listOf("" to (f.inherited?.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.settings_as_every_value, it) } ?: stringResource(R.string.settings_as_every))) else emptyList()
                            choices.forEach { (value, label) ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        choosing = false
                                        onChange(if (value == (f.value ?: "")) null else Change.Text(value))
                                    }.padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = value == current || (value.isEmpty() && change == Change.Text("")), onClick = null)
                                    Text(label, Modifier.padding(start = 8.dp))
                                }
                            }
                        }
                    },
                    confirmButton = { androidx.compose.material3.OutlinedButton(onClick = { choosing = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
        }
        f.type == "modules" -> {
            val chosen = (change as? Change.Modules)?.names ?: f.modules ?: f.inheritedModules.orEmpty()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(f.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    info?.invoke()
                }
                if (supporting.isNotEmpty()) Text(supporting, color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    f.choices.forEach { c ->
                        FilterChip(
                            selected = c.value in chosen,
                            enabled = enabled,
                            onClick = {
                                val next = if (c.value in chosen) chosen - c.value else chosen + c.value
                                val was = f.modules ?: f.inheritedModules.orEmpty()
                                onChange(if (next.toSet() == was.toSet()) null else Change.Modules(next))
                            },
                            label = { Text(c.label) },
                        )
                    }
                }
            }
        }
        f.secret -> {
            val typed = (change as? Change.Text)?.text.orEmpty()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                KeepOutOfScreenshots()
                OutlinedTextField(
                    value = typed,
                    onValueChange = { onChange(if (it.isEmpty()) null else Change.Text(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(f.label) },
                    supportingText = {
                        Text(
                            wrong ?: when {
                                change == Change.Clear -> stringResource(R.string.settings_cleared)
                                f.set -> stringResource(R.string.settings_secret_set)
                                else -> line
                            },
                        )
                    },
                    trailingIcon = info,
                    isError = wrong != null,
                    enabled = enabled && change != Change.Clear,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                )
                if (f.set) {
                    OutlinedButton(onClick = { onChange(if (change == Change.Clear) null else Change.Clear) }, enabled = enabled) {
                        Text(stringResource(if (change == Change.Clear) R.string.settings_keep else R.string.settings_clear))
                    }
                }
            }
        }
        else -> {
            val text = (change as? Change.Text)?.text ?: f.value.orEmpty()
            OutlinedTextField(
                value = text,
                onValueChange = { now -> onChange(if (now == f.value.orEmpty()) null else Change.Text(now)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).let { if (f.yaml) it.heightIn(min = 140.dp, max = 320.dp) else if (f.multiline) it.height(140.dp) else it },
                label = { Text(f.label) },
                // YAML counts its spaces: every sign as wide as the next
                textStyle = if (f.type == "object") MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) else androidx.compose.material3.LocalTextStyle.current,
                placeholder = (f.inherited ?: f.placeholder).takeIf { it.isNotEmpty() }?.let { { Text(it) } },
                supportingText = supporting.takeIf { it.isNotEmpty() || !f.editable }?.let {
                    { Text(if (!f.editable) stringResource(R.string.settings_on_the_page) else it) }
                },
                trailingIcon = info,
                isError = wrong != null,
                enabled = enabled && f.editable,
                singleLine = !f.multiline,
                keyboardOptions = KeyboardOptions(keyboardType = if (f.type == "int") KeyboardType.Number else KeyboardType.Text, autoCorrectEnabled = false),
            )
        }
    }
}

/**
 * Settings as the control page lays them out (kiwi-server's sections): the list of sections under their headings, each
 * with what was changed or set here; a section opened shows its groups, a fold ("More") opens in place. Each field is
 * drawn as Kiwi's own, from `/api/settings`, and only what was changed is saved there. An app's section shows while it is on.
 */
@Composable
private fun PagesBody(
    read: SettingsForm,
    layout: SettingsLayout,
    open: SettingsItem.Section?,
    onOpen: (String) -> Unit,
    edits: MutableMap<String, Change>,
    wrong: Map<String, String>,
    busy: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onlySet: Boolean,
    onOnlySet: (Boolean) -> Unit,
    onDownload: ((String) -> Unit)?,
    ways: FieldWays,
) {
    val fields = remember(read) { read.groups.flatMap { it.fields }.associateBy { it.name } }
    val partsField = fields.values.firstOrNull { it.type == "modules" }
    val partsOn = partsField?.let { f -> (edits[f.name] as? Change.Modules)?.names ?: f.modules ?: f.inheritedModules.orEmpty() }
    fun shown(s: SettingsItem.Section) = s.module.isEmpty() || (partsOn?.let { s.module in it } ?: !s.off)
    fun kept(name: String) = !onlySet || name in edits || fields[name]?.set == true
    val ofOne = read.host != null
    @Composable
    fun FieldOf(name: String, title: String = "") {
        // in a section the row's own title ("URL"), as the page has it; the form's label names its group too ("Settings: URL")
        val f = fields[name]?.let { if (title.isNotEmpty()) it.copy(label = title) else it } ?: return
        FieldRow(f, edits[name], ofOne, wrong[name], enabled = !busy, ways) { change -> if (change == null) edits.remove(name) else edits[name] = change }
    }
    if (open != null) {
        var folds by rememberSaveable(open.key) { mutableStateOf(listOf<String>()) }
        open.parts.forEach { part ->
            when (part) {
                is SettingsPart.Apps -> Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) { FieldOf(part.field) }
                SettingsPart.Documents -> if (onDownload != null) DocumentsCard(busy, onDownload)
                is SettingsPart.Group -> {
                    val rows = part.rows.filter { r -> r.field.isEmpty() && r.expand.isEmpty() && !onlySet || r.field.isNotEmpty() && kept(r.field) || r.expand.any { kept(it.field) } }
                    if (rows.isEmpty()) return@forEach
                    if (part.title.isNotEmpty() || part.desc.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                if (part.title.isNotEmpty()) Text(part.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                if (part.desc.isNotEmpty()) Text(part.desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (part.info.isNotEmpty()) InfoMark(part.info)
                        }
                    }
                    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        rows.forEachIndexed { i, r ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            when {
                                r.field.isNotEmpty() -> FieldOf(r.field, r.title)
                                r.expand.isNotEmpty() -> {
                                    val id = part.title + "/" + r.title
                                    val inner = r.expand.filter { kept(it.field) }
                                    val unfolded = onlySet || id in folds || inner.any { it.field in wrong }
                                    val changed = inner.count { it.field in edits }
                                    ListItem(
                                        headlineContent = { Text(r.title) },
                                        supportingContent = listOfNotNull(r.sub.takeIf { it.isNotEmpty() }, stringResource(R.string.settings_changed, changed).takeIf { changed > 0 })
                                            .joinToString(" · ").takeIf { it.isNotEmpty() }?.let { { Text(it) } },
                                        trailingContent = { Icon(if (unfolded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null) },
                                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                        modifier = Modifier.clickable { folds = if (id in folds) folds - id else folds + id },
                                    )
                                    if (unfolded) inner.forEach { FieldOf(it.field, it.title) }
                                }
                                else -> ListItem(
                                    headlineContent = { Text(r.title) },
                                    supportingContent = r.sub.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }
    val visible = layout.sections.filter(::shown)
    val many = visible.sumOf { layout.fieldsOf(it).size } > 12
    if (many || query.isNotEmpty()) OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        placeholder = { Text(stringResource(R.string.settings_find)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        singleLine = true,
        shape = CircleShape,
    )
    layout.only?.let { only ->
        FilterChip(
            selected = onlySet,
            onClick = { onOnlySet(!onlySet) },
            label = { Text(only) },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
    val q = query.trim()
    if (q.isNotEmpty()) {
        // found: the settings themselves, under their section's title
        var found = 0
        visible.forEach { s ->
            val hits = layout.fieldsOf(s).filter { n -> kept(n) && fields[n]?.let { f -> f.label.contains(q, true) || f.help.contains(q, true) || f.name.contains(q, true) } == true }
            if (hits.isEmpty()) return@forEach
            found++
            Text(s.title, Modifier.padding(start = 16.dp, top = 16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) { hits.forEach { FieldOf(it) } }
        }
        if (found == 0) Text(stringResource(R.string.settings_none_found), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    // the list of sections, under their headings
    var listed = 0
    var heading = ""
    val groups = mutableListOf<Pair<String, MutableList<SettingsItem.Section>>>()
    layout.items.forEach { it ->
        when (it) {
            is SettingsItem.Heading -> heading = it.text
            is SettingsItem.Section -> if (shown(it) && (layout.fieldsOf(it).any(::kept) || !onlySet && onDownload != null && SettingsPart.Documents in it.parts)) {
                if (groups.lastOrNull()?.first != heading || groups.isEmpty()) groups.add(heading to mutableListOf())
                groups.last().second.add(it)
            }
        }
    }
    groups.forEach { (title, sections) ->
        if (title.isNotEmpty()) Text(title, Modifier.padding(start = 16.dp, top = 16.dp, bottom = 2.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            sections.forEachIndexed { i, s ->
                listed++
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                val names = layout.fieldsOf(s)
                val changed = names.count { it in edits }
                val bad = names.count { it in wrong }
                val set = if (ofOne) names.count { fields[it]?.set == true } else 0
                // an app's own title says what it is for ("Passwords (Vaultwarden)"): its first words, where they say more than its name
                val what = if (s.tip.endsWith(" (${s.title})")) s.tip.removeSuffix(" (${s.title})") else ""
                val line = listOfNotNull(
                    what.takeIf { it.isNotEmpty() },
                    stringResource(R.string.settings_set_here, set).takeIf { set > 0 },
                    stringResource(R.string.settings_changed, changed).takeIf { changed > 0 },
                ).joinToString(" · ")
                ListItem(
                    headlineContent = { Text(s.title) },
                    supportingContent = when {
                        bad > 0 -> ({ Text(stringResource(R.string.settings_not_saved), color = MaterialTheme.colorScheme.error) })
                        line.isNotEmpty() -> ({ Text(line) })
                        else -> null
                    },
                    trailingContent = { Icon(AreaIcons["go"], contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { onOpen(s.key) },
                )
            }
        }
    }
    if (listed == 0) Text(stringResource(R.string.settings_none_set), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Documents for audits: drafts written from what the network knows, in the language chosen, saved where the owner says. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DocumentsCard(busy: Boolean, onSave: (String) -> Unit) {
    var lang by rememberSaveable { mutableStateOf(SettingsPages.DOCUMENT_LANGUAGES.first().first) }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.documents_what), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.documents_who), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.documents_language), Modifier.weight(1f))
                SingleChoiceSegmentedButtonRow {
                    SettingsPages.DOCUMENT_LANGUAGES.forEachIndexed { i, (value, name) ->
                        SegmentedButton(
                            selected = lang == value,
                            onClick = { lang = value },
                            shape = SegmentedButtonDefaults.itemShape(i, SettingsPages.DOCUMENT_LANGUAGES.size),
                        ) { Text(name) }
                    }
                }
            }
            androidx.compose.material3.FilledTonalButton({ onSave(SettingsPages.documents(lang)) }, enabled = !busy) { Text(stringResource(R.string.documents_download)) }
        }
    }
}
