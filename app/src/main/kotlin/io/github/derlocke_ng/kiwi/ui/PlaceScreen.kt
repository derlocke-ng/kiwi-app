package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Act
import io.github.derlocke_ng.kiwi.core.PlaceAnswer
import io.github.derlocke_ng.kiwi.core.Sent
import kotlinx.coroutines.launch

/** What a place's buttons lead to in Kiwi: another place, the browser, a job, Kiwi's own screens. */
internal class PlaceWays(
    val act: (here: String, doing: String, then: (Act?) -> Unit) -> Unit,
    val send: (here: String, act: Act.Send, typed: List<Pair<String, String>>, then: (Sent) -> Unit) -> Unit,
    /** A path of the page: Kiwi's screen for it, or its place. */
    val open: (String) -> Unit,
    /** The same, in place of the one shown (another tab of a machine, a filter). */
    val replace: (String) -> Unit,
    val openUri: (String) -> Unit,
    val job: (String) -> Unit,
    val busy: Boolean = false,
    /** A machine's install media fetched into the phone's Downloads (the page's Fetch, `media-file:NAME`). */
    val fetch: ((name: String) -> Unit)? = null,
    /** A file of the control node (the network backup): saved where the owner says. */
    val save: (path: String) -> Unit = {},
    /** A big file of the download act (a board's image): into Downloads, resumed and checked. */
    val fetchFile: (Act.Fetch) -> Unit = {},
    /** The control page itself at a path, for what Kiwi does not draw ([PlaceSlots.onThePage]). */
    val page: (path: String) -> Unit = {},
    /** Counts what changed on the control node; [follow] reads the page on the screen again then, quietly. */
    val changes: Int = 0,
    val follow: (path: String) -> Unit = {},
    /** A place's long lists looked at another way: words searched in one, 50 rows more (`q-LIST`, `n-LIST`). */
    val looks: (path: String, looks: String) -> Unit = { _, _ -> },
    /** What a form was refused with, its screen left meanwhile: said at the foot of whatever is looked at now. */
    val late: (words: String) -> Unit = {},
)

/** What the page said to a form. Each is its own: the same words a second time are brought into sight again. */
private class Told(val text: String, val bad: Boolean)

/**
 * A place of the control page, as the page shows it on a phone: its header bar (Check now, the
 * title and its line, its ⋮), what the page said after the last action, a machine's head and tabs,
 * then its parts. [above] is Kiwi's own that comes first (a closed store, an incident).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaceScreen(
    path: String,
    shown: Shown<PlaceAnswer>?,
    onRead: () -> Unit,
    ways: PlaceWays,
    slot: @Composable (name: String, part: kotlinx.serialization.json.JsonObject) -> Unit = { _, _ -> },
    onCheckNow: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    above: @Composable () -> Unit = {},
    /** Another tab of the same place (a machine's Services): shown here; null: opened as [PlaceWays.replace] does. */
    onTab: ((String) -> Unit)? = null,
    /** A folder of a backup, on the screen that opens one. */
    files: @Composable (part: kotlinx.serialization.json.JsonObject) -> Unit = {},
    /** Check now in the ⋮: not where there is nothing to check (what lies in a backup). */
    check: Boolean = true,
) {
    // how its long lists are looked at: gone with this screen, there again on the way back to it
    var looks by androidx.compose.runtime.saveable.rememberSaveable(path) { mutableStateOf("") }
    LaunchedEffect(path) { ways.looks(path, looks); onRead() }
    val context = androidx.compose.ui.platform.LocalContext.current
    // left while its answer was on the way (a large network takes seconds for a Save): then the answer leads nobody away from where they went
    val here = remember(path) { booleanArrayOf(true) }
    androidx.compose.runtime.DisposableEffect(path) { here[0] = true; onDispose { here[0] = false } }
    // the spot of the address (`#…`), or of a button that leads to one on this very page (a machine's Logins…): nothing is read again for that
    var spot by remember(path) { mutableStateOf(path.substringAfter('#', "")) }
    var jumps by remember(path) { androidx.compose.runtime.mutableIntStateOf(0) }
    // a question first, in the page's words, and what then happens, with what its switch sends
    var asking by remember { mutableStateOf<Pair<Ask, (List<Pair<String, String>>) -> Unit>?>(null) }
    var said by remember(path) { mutableStateOf<Told?>(null) }
    // while another tab is read, the one before stays (its head and tabs): no blank screen between them
    var last by remember { mutableStateOf<PlaceAnswer?>(null) }
    shown?.value?.let { last = it }
    val answer = shown?.value ?: last.takeIf { shown == null || shown.loading }
    val place = answer?.place
    val acts = answer?.acts
    // fill: the value a row's drop-down chose, for the `%s` of its `do` and of the form it sends (kiwi-server 1228)
    val doWith = { doing: String, typed: List<Pair<String, String>>, ask: Ask?, fill: String? ->
        // a machine's LUKS password (its ⋮, kiwi-server 702): shown once, out of screenshots, and kept in no
        // place (the page shows it on its page; Kiwi asks the address that only shows it once)
        val luks = LUKS.matchEntire(doing)?.groupValues?.get(1)
        // install media: a file of a GB or more, streamed into Downloads by Kiwi (resumed, its SHA-256 checked)
        val media = MEDIA.matchEntire(doing)?.groupValues?.get(1)?.takeIf { ways.fetch != null }
        // Show 50 more, a list's search: this very page with that list read anew
        val asked = io.github.derlocke_ng.kiwi.core.Places.looks(path, doing)?.takeIf { doing.startsWith("/") && it != looks }
        val secret = doing.removePrefix(SECRET).takeIf { doing.startsWith(SECRET) && it.startsWith("/api/") && io.github.derlocke_ng.kiwi.core.Places.pathOk(it) }
        if (asked != null) {
            looks = asked
            ways.looks(path, asked)
        } else if (media != null) {
            ways.fetch?.invoke(media); Unit
        } else if (luks != null) {
            ways.open("/api/hosts/$luks/luks-password")
        } else if (secret != null) {
            ways.open(secret)
        } else if (doing.startsWith(SECRET)) {
            Unit
        } else if (doing == "/controllers/recovery") {
            ways.open(doing)
        } else ways.act(path, doing) { found ->
            val act = if (fill != null && found is Act.Send) found.filled(fill) else found
            when (act) {
                null -> Unit
                is Act.Open -> if (here[0]) when {
                    act.to.startsWith("https://") -> ways.openUri(act.to)
                    '#' in act.to && machineOwn(act.to) == null && act.to.substringBefore('#') == path.substringBefore('#') -> { spot = act.to.substringAfter('#'); jumps++ }
                    // the same place another way (the Audit log's All, Changes, Backups; a filter): switched here
                    onTab != null && machineOwn(act.to) == null && act.to.substringBefore('?').substringBefore('#') == path.substringBefore('#').substringBefore('?') -> onTab(act.to)
                    else -> ways.open(act.to)
                }
                // a machine's install media are a GB: fetched from their own place, resumed and checked
                is Act.Download -> if (installMediaPlace(act.path) != act.path) ways.open(act.path) else ways.save(act.path)
                is Act.Fetch -> ways.fetchFile(act)
                // (a code or a certificate as well as an address: which one it is, only the page knows)
                is Act.Copy -> copy(context, "Kiwi", act.text)
                is Act.Send -> {
                    val go = { switched: List<Pair<String, String>> ->
                        val typed = typed + switched
                        if (act.get) {
                            ways.open(act.path + if (typed.isEmpty()) "" else "?" + typed.joinToString("&") { (k, v) -> k + "=" + java.net.URLEncoder.encode(v, "UTF-8") })
                        } else {
                            // (what was said to the one before is not this one's answer)
                            said = null
                            ways.send(path, act, typed) { sent ->
                                // (what was saved or started is the notice's to say, wherever one is)
                                if (!here[0]) {
                                    if (sent is Sent.Said && !sent.passing && sent.text.isNotEmpty()) ways.late(sent.text)
                                } else when (sent) {
                                    is Sent.Job -> ways.job(sent.id)
                                    is Sent.Place -> if (sent.to.substringBefore('#') == path || savedFrom(sent.to, path, sent.said)) onRead() else ways.replace(sent.to)
                                    // a short word of what was done goes by at the foot (the view model's notice); the rest stands here
                                    // answered with the area above this page (Enable single sign-on: Accounts), not with this page: there, as a browser is
                                    is Sent.Said -> if (!sent.bad && sent.area.isNotEmpty() && sent.area != place?.s("key") && place?.o("back")?.s("to").orEmpty().startsWith("/")) {
                                        ways.replace(place?.o("back")?.s("to").orEmpty())
                                    } else said = sent.text.takeIf { it.isNotEmpty() && !sent.passing }?.let { Told(it, sent.bad) }
                                    is Sent.Shown -> said = sent.said.takeIf { it.isNotEmpty() }?.let { Told(it, sent.bad) }
                                }
                            }
                        }
                    }
                    val question = ask ?: act.confirm.takeIf { it.isNotEmpty() }?.let { c ->
                        val heading = c.substringBefore("? ", c).let { if ("? " in c) "$it?" else it }
                        Ask(heading, c.substringAfter("? ", ""), act.verb)
                    }
                    if (question != null) asking = question.copy(switch = question.switch ?: act.switch) to go else go(emptyList())
                }
            }
        }
    }
    val doIt = { doing: String, typed: List<Pair<String, String>>, ask: Ask? -> doWith(doing, typed, ask, null) }
    asking?.let { (q, go) ->
        val verb = q.verb.ifEmpty { verbOf(q.heading) ?: stringResource(R.string.yes) }
        var on by remember(q) { mutableStateOf(q.switch?.startsOn == true) }
        // the page's red verbs (uihtml.DESTRUCTIVE): what cannot be taken back
        val red = verb.substringBefore(' ').trimEnd('…') in setOf("Remove", "Revoke", "Delete", "Skip", "Prune", "Restore", "Reboot", "Power", "Reinstall", "Erase", "Withdraw", "Write") && verb != "Power on"
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(q.heading) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (q.body.isNotEmpty()) Text(q.body)
                    q.switch?.let { s ->
                        Row(Modifier.fillMaxWidth().turns(on) { on = it }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(s.label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                            androidx.compose.material3.Switch(checked = on, onCheckedChange = null)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { asking = null; go(q.switch?.sent(on).orEmpty()) },
                    colors = if (red) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError) else ButtonDefaults.buttonColors(),
                ) { Text(verb.trimEnd('…')) }
            },
            dismissButton = { androidx.compose.material3.OutlinedButton(onClick = { asking = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    // it stood there as it was when it was opened: "waiting", long after the job was through (31 Dec 2026). At most every four seconds, as the control page
    val since = remember(path) { ways.changes }
    var followed by remember(path) { androidx.compose.runtime.mutableLongStateOf(0L) }
    // what a person typed or switched stays under their fingers
    var typing by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val still = asking != null || ways.busy || typing > 0
    LaunchedEffect(path, ways.changes, still) {
        if (ways.changes == since || still) return@LaunchedEffect
        kotlinx.coroutines.delay((followed + 4_000 - android.os.SystemClock.uptimeMillis()).coerceAtLeast(500))
        followed = android.os.SystemClock.uptimeMillis()
        ways.follow(path)
    }
    val hands = PlaceHands(
        // (a new recovery key: the page's own is no place, so its way is null there; Kiwi makes one itself)
        has = { doing -> doing == "/controllers/recovery" || (ways.fetch != null && MEDIA.matches(doing)) || acts == null || !acts.containsKey(doing) || acts[doing] != null },
        doIt = doIt,
        slot = { name, part -> if (PlaceSlots.onThePage(name)) OnThePage(name, part.s("title")) { ways.page(path) } else slot(name, part) },
        busy = ways.busy,
        typing = { typing += it },
        pick = { doing, value -> doWith(doing, emptyList(), null, value) },
        files = files,
        looks = looks,
        leads = { go -> go.startsWith("/") || acts?.get(go) is io.github.derlocke_ng.kiwi.core.Act.Open },
    )
    // its title, line and buttons in the app's one header bar; Check now in its ⋮ and by a pull
    val checkLabel = stringResource(R.string.check_now)
    ScreenBar(place?.s("title").orEmpty(), place?.s("sub").orEmpty()) {
        actions()
        val checkNow = kotlinx.serialization.json.JsonObject(mapOf("label" to kotlinx.serialization.json.JsonPrimitive(checkLabel), "do" to kotlinx.serialization.json.JsonPrimitive("kiwi:check")))
        AdwMenu((if (check) listOf(checkNow) else emptyList()) + place?.objs("menu").orEmpty(), hands.copy(doIt = { doing, typed, ask -> if (doing == "kiwi:check") (onCheckNow ?: onRead)() else hands.doIt(doing, typed, ask) }, has = { it == "kiwi:check" || hands.has(it) }), stringResource(R.string.more))
    }
    val foot = remember(path) { androidx.compose.runtime.mutableStateMapOf<String, @Composable () -> Unit>() }
    Column(Modifier.fillMaxSize()) {
        PullRefresh(loading = shown?.loading == true && answer != null, onRefresh = onCheckNow ?: onRead, modifier = Modifier.weight(1f).fillMaxWidth()) {
            val scroll = rememberScrollState()
            // what is said after a button stands at the top: brought into sight from further down
            LaunchedEffect(said) { if (said != null) scroll.animateScrollTo(0) }
            // the same address became another page (Offboard NAME is under way now): from its top, where how far it is stands
            val title = place?.s("title").orEmpty()
            var before by remember(path) { mutableStateOf("") }
            LaunchedEffect(title) {
                if (before.isNotEmpty() && title.isNotEmpty() && before != title) scroll.scrollTo(0)
                if (title.isNotEmpty()) before = title
            }
            // an address with `#…` (Services' "Onion services" leads to /access#tor): brought into sight once, as the page's browser does
            var top by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
            var found by remember(path, spot, jumps) { mutableStateOf(false) }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val anchor = remember(path, spot, jumps) {
                if (spot.isEmpty()) null else Anchor(spot) { y ->
                    if (!found) {
                        found = true
                        scope.launch { scroll.animateScrollTo((y - top + scroll.value).toInt().coerceAtLeast(0)) }
                    }
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalAnchor provides anchor, LocalFoot provides foot) {
            Column(Modifier.fillMaxSize().onGloballyPositioned { top = it.positionInRoot().y }.verticalScroll(scroll).padding(bottom = 32.dp)) {
                // first: under Overview's setup steps a certificate that does not fit was said below the screen's edge
                Trouble(shown?.problem, shown?.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                above()
                (said?.let { it.text to it.bad } ?: answer?.error?.takeIf { it.isNotEmpty() }?.let { it to true } ?: answer?.said?.takeIf { it.isNotEmpty() }?.let { it to false })?.let { (text, bad) ->
                    Text(
                        text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        // a word of what happened stands out; a paragraph all in bold is not read (the owner, 22 Dec 2026)
                        fontWeight = if (text.length <= 120) FontWeight.SemiBold else null,
                        style = if (text.length <= 120) androidx.compose.material3.LocalTextStyle.current else MaterialTheme.typography.bodyMedium,
                    )
                }
                if (place == null) {
                    if (shown?.loading != false && shown?.problem == null) {
                        BigLoading(Modifier.padding(top = 120.dp))
                        // some pages ask the apps first, which takes them ten seconds and more
                        var slow by remember(path) { mutableStateOf(false) }
                        LaunchedEffect(path) { kotlinx.coroutines.delay(3_000); slow = true }
                        if (slow) Text(
                            stringResource(R.string.place_slow), Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                    // the line under the header bar says why; this page was not read before
                    if (LocalSilent.current && shown?.problem?.silence() != null) {
                        Text(
                            stringResource(R.string.place_silent), Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 96.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                    return@Column
                }
                // a card right under the header bar looks cut off: some air, where no name or tabs come first
                if (place.o("hero") == null && place.objs("tabs").isEmpty()) androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 12.dp))
                place.o("hero")?.let { PlaceHero(it) }
                PlaceTabs(place.objs("tabs"), place.s("tab")) { if (onTab != null) onTab(it) else ways.replace(it) }
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) { PlaceParts(place.objs("parts"), hands) }
            }
            }
            // what was pressed is on its way: some of it asks an app first, twenty seconds with nothing but a grey button (31 Dec 2026)
            var busy by remember { mutableStateOf(false) }
            LaunchedEffect(ways.busy) { if (ways.busy) kotlinx.coroutines.delay(500); busy = ways.busy }
            if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().align(androidx.compose.ui.Alignment.TopCenter))
        }
        foot.keys.sorted().forEach { name ->
            androidx.compose.material3.HorizontalDivider()
            foot[name]?.invoke()
        }
    }
}

/** The page's Fetch of a machine's install media, and the machine. */
private val MEDIA = Regex("media-file:([a-z0-9][a-z0-9-]{0,62})")

/** The ⋮ entry of a machine's LUKS password, and the machine it is for. */
private val LUKS = Regex("machine:luks:([a-z0-9][a-z0-9-]{0,62})")

/**
 * What the button of a question says: what it does ("Apply to crumble now?": Apply), not Yes. The page's own verb comes
 * first; this is for a question that brings none. Null where it does not begin with one.
 */
internal fun verbOf(question: String): String? {
    if (!question.trimEnd().endsWith('?')) return null
    val words = question.trim().trimEnd('?').split(' ')
    val first = words[0]
    if (first.length !in 3..12 || !first[0].isUpperCase() || !first.drop(1).all { it.isLowerCase() } || first in NO_VERBS) return null
    return if (words.getOrNull(1) in setOf("off", "on", "over", "back", "up", "out")) first + " " + words[1] else first
}

/** How a question begins that asks something else than whether to do it. */
private val NO_VERBS = setOf("Are", "Can", "Did", "Does", "Has", "Have", "How", "Its", "May", "The", "This", "Was", "What", "When", "Where", "Which", "Who", "Why", "Will", "You", "Your")
