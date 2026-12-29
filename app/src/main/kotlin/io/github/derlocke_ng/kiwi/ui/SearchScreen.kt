package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.PageFound
import io.github.derlocke_ng.kiwi.Seen
import io.github.derlocke_ng.kiwi.core.Machine
import io.github.derlocke_ng.kiwi.core.Service
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

/** What a search found: the sites, machines and services that fit, the best first. */
data class Found(val sites: List<String>, val machines: List<Machine>, val services: List<Service>) {
    val empty: Boolean get() = sites.isEmpty() && machines.isEmpty() && services.isEmpty()
}

/**
 * Everything the network has that fits [query]: a name that begins with it first, then one
 * that holds it, then what is said of it (its role, its apps, its problems, its site).
 */
fun find(seen: Seen, query: String, sitesOf: (Machine) -> String = { it.site }): Found {
    val q = query.trim()
    val network = seen.network ?: return Found(emptyList(), emptyList(), emptyList())
    if (q.length < 2) return Found(emptyList(), emptyList(), emptyList())
    fun rank(name: String, more: List<String>): Int? = when {
        name.startsWith(q, true) -> 0
        name.contains(q, true) -> 1
        more.any { it.contains(q, true) } -> 2
        else -> null
    }
    val machines = network.machines.mapNotNull { m ->
        val said = listOf(m.role, m.target, sitesOf(m)) + m.modules + m.errors + m.warnings +
            seen.look?.health?.get(m.name)?.problems.orEmpty()
        rank(m.name, said)?.let { it to m }
    }.sortedWith(compareBy({ it.first }, { it.second.name })).map { it.second }
    val services = network.services.mapNotNull { s -> rank(s.address, listOf(s.machine))?.let { it to s } }
        .sortedWith(compareBy({ it.first }, { it.second.address })).map { it.second }
    val sites = network.machines.map(sitesOf).filter { it.isNotEmpty() }.distinct().filter { it.contains(q, true) }.sorted()
    return Found(sites, machines, services)
}

/**
 * Search, as F-Droid's: its own screen, the field focused with the keyboard up, results while
 * typing (a moment after the last key), the recent searches while the field is empty.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, FlowPreview::class)
@Composable
fun SearchScreen(
    seen: Seen,
    recent: List<String>,
    onSearched: (String) -> Unit,
    onClearRecent: () -> Unit,
    onBack: () -> Unit,
    onMachine: (String) -> Unit,
    onService: (Service) -> Unit,
    onSite: (String) -> Unit,
    sitesOf: (Machine) -> String = { it.site },
    startText: String = "",
    areas: List<io.github.derlocke_ng.kiwi.core.AreaEntry> = emptyList(),
    onArea: (String) -> Unit = {},
    /** The page's Find: what it found for a text (actions, apps, settings), asking it, and doing one. */
    pageFound: Pair<String, List<PageFound>> = "" to emptyList(),
    onFindOnPage: (String) -> Unit = {},
    onFound: (PageFound) -> Unit = {},
    /** The machines that wait for unlock: their boot system answers, so they are not simply unreachable. */
    waits: List<String> = emptyList(),
) {
    var text by rememberSaveable { mutableStateOf(startText) }
    // what is searched: the text a moment after the last key, or at once on the keyboard's search key
    var query by rememberSaveable { mutableStateOf(startText) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (text.isEmpty()) focus.requestFocus() }
    LaunchedEffect(Unit) {
        snapshotFlow { text }.distinctUntilChanged().debounce(300).collect { query = it.trim() }
    }
    // a search kept among the recent ones once it was looked at for a moment
    LaunchedEffect(query) {
        if (query.length >= 2) {
            kotlinx.coroutines.delay(1500)
            onSearched(query)
        }
    }
    val found = remember(seen, query) { find(seen, query, sitesOf) }
    LaunchedEffect(query) { onFindOnPage(query) }
    // what only the page finds: its machines, services and areas Kiwi lists itself
    val onPage = if (pageFound.first == query) pageFound.second.filter { it.kind == "action" || it.kind == "app" || it.kind == "setting" } else emptyList()
    // the menu's own words lead there too: who looks for "backups" finds the page
    val places = remember(areas, query) { if (query.length < 2) emptyList() else areas.filter { it.title.contains(query, true) } }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) } },
            title = {
                TextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    trailingIcon = {
                        if (text.isNotEmpty()) IconButton(onClick = { text = ""; query = ""; focus.requestFocus() }) { Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.clear)) }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onSearch = { query = text.trim(); keyboard?.hide() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
            },
        )
        HorizontalDivider()
        when {
            query.length < 2 -> Recent(recent, onClearRecent) { text = it; query = it; keyboard?.hide() }
            found.empty && places.isEmpty() && onPage.isEmpty() -> Text(
                stringResource(R.string.search_none),
                Modifier.fillMaxWidth().padding(32.dp),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(places, key = { i, a -> "a $i ${a.to}" }) { _, a ->
                    ListItem(
                        headlineContent = { Text(a.title) },
                        leadingContent = {
                            Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainer, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(AreaIcons[a.icon], contentDescription = null, Modifier.size(20.dp))
                            }
                        },
                        modifier = Modifier.animateItem().clickable { onArea(a.to) },
                    )
                }
                if (found.sites.isNotEmpty()) {
                    item {
                        FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            found.sites.forEach { site -> AssistChip(onClick = { onSite(site) }, label = { Text(site) }) }
                        }
                    }
                }
                if (found.machines.isNotEmpty()) {
                    item { Label(R.string.nav_machines) }
                    itemsIndexed(found.machines, key = { i, m -> "m $i ${m.name}" }) { _, m ->
                        val waiting = m.name in waits
                        val state = if (waiting) State.Warn else seen.look?.stateOf(m.name) ?: State.Unknown
                        ListItem(
                            headlineContent = { Text(m.name) },
                            supportingContent = {
                                Text(
                                    listOf(stringResource(if (waiting) R.string.waiting_for_unlock else state.label()), m.role, sitesOf(m)).filter { it.isNotEmpty() }.joinToString(" · "),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            leadingContent = { Letter(m.name, state.tone()) },
                            modifier = Modifier.animateItem().clickable { onMachine(m.name) },
                        )
                    }
                }
                listOf("action" to R.string.find_actions, "app" to R.string.find_apps, "setting" to R.string.find_settings).forEach { (kind, label) ->
                    val these = onPage.filter { it.kind == kind }
                    if (these.isNotEmpty()) {
                        item(key = "label $kind") { Label(label) }
                        itemsIndexed(these, key = { i, f -> "f $kind $i ${f.title}" }) { _, f ->
                            ListItem(
                                headlineContent = { Text(f.title) },
                                supportingContent = f.where.takeIf { it.isNotEmpty() }?.let { { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                                modifier = Modifier.animateItem().clickable { onFound(f) },
                            )
                        }
                    }
                }
                if (found.services.isNotEmpty()) {
                    item { Label(R.string.nav_services) }
                    itemsIndexed(found.services, key = { i, s -> "s $i ${s.machine} ${s.address}" }) { _, s ->
                        ListItem(
                            headlineContent = { Text(s.address.substringBefore('.')) },
                            supportingContent = { Text(s.address, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                            leadingContent = { Letter(s.address, State.Ok.tone()) },
                            modifier = Modifier.animateItem().clickable { onService(s) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(title: Int) {
    Text(
        stringResource(title),
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** The searches of before, newest first; one taps back in. */
@Composable
private fun Recent(recent: List<String>, onClear: () -> Unit, onPick: (String) -> Unit) {
    if (recent.isEmpty()) return
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.search_recent), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                androidx.compose.material3.OutlinedButton(onClick = onClear) { Text(stringResource(R.string.clear)) }
            }
        }
        itemsIndexed(recent, key = { i, q -> "r $i $q" }) { _, q ->
            ListItem(
                headlineContent = { Text(q) },
                leadingContent = {
                    Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainer, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                    }
                },
                modifier = Modifier.clickable { onPick(q) },
            )
        }
    }
}
