package io.github.derlocke_ng.kiwi.ui

import android.Manifest
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.FirstRunState
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.Question
import io.github.derlocke_ng.kiwi.core.Rekey
import io.github.derlocke_ng.kiwi.core.SetupForm
import io.github.derlocke_ng.kiwi.core.Starter
import io.github.derlocke_ng.kiwi.core.controllerNameFrom
import io.github.derlocke_ng.kiwi.core.isControllerName

/** The network password: as long as kiwi-server asks for (control.MIN_PASSWORD). */
private const val PAGE_PASSWORD = 12

/**
 * A network made from the phone (kiwi-server's `/api/setup`): the first machine found by the QR
 * code on its screen, its questions asked here step by step, the network made with this phone as
 * its first controller, the recovery key shown once.
 */
@Composable
fun FirstRunScreen(
    state: FirstRunState,
    model: String,
    onAt: (text: String) -> Unit,
    onSame: (Boolean) -> Unit,
    onMake: (code: String, answers: Map<String, String>, password: String, name: String, apps: Map<String, List<String>>) -> Unit,
    onHoster: (code: String, hoster: String, keys: Map<String, String>) -> Unit,
    onDone: () -> Unit,
    onAgain: () -> Unit,
    /** The setup code asked by itself, before the questions; then on to them. */
    onCode: (code: String, then: () -> Unit) -> Unit = { _, then -> then() },
    /** The phone has no screen lock: its controller key would have no place to rest. Said first, not at the end. */
    noLock: Boolean = false,
    onSetLock: () -> Unit = {},
    /** Come to bring a network back from its backup ([RestoreNetwork]), not to make a new one. */
    restore: Boolean = false,
    onBackup: (android.net.Uri) -> Unit = {},
    onRestore: (code: String, opens: String, password: String, name: String, unsigned: Boolean) -> Unit = { _, _, _, _, _ -> },
    onOpenPage: () -> Unit = {},
    onRestoreFrom: (code: String, from: io.github.derlocke_ng.kiwi.core.BackupAt, opens: String, name: String) -> Unit = { _, _, _, _ -> },
    onStopAsking: () -> Unit = {},
) {
    var restoring by rememberSaveable { mutableStateOf(restore) }
    when {
        state.made != null -> Recovery(state, onDone)
        state.compare != null -> Compare(state.compare, onSame)
        state.form == null -> Find(state, onAt, noLock, onSetLock)
        restoring -> RestoreNetwork(state, model, onBackup, onCode, onRestore, { restoring = false }, onOpenPage, onSetLock, onFrom = onRestoreFrom, onStopAsking = onStopAsking)
        else -> Questions(state, model, onMake, onHoster, onAgain, onCode, onSetLock) { restoring = true }
    }
}

/** A screen lock first: what it is for, and the way to the phone's settings. */
@Composable
internal fun LockFirst(onSetLock: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.first_lock), fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.first_lock_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onSetLock) { Text(stringResource(R.string.first_lock_set)) }
        }
    }
}

/** The setup code from the machine's screen: typed first, and again where it was wrong. */
@Composable
internal fun CodeField(code: String, wrong: String?, enabled: Boolean, what: Int = R.string.first_code_what, onCode: (String) -> Unit) {
    KeepOutOfScreenshots()
    OutlinedTextField(
        value = code,
        onValueChange = { onCode(it.trimStart()) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.first_code)) },
        supportingText = { Text(wrong ?: stringResource(what)) },
        isError = wrong != null,
        enabled = enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
    )
}

/** Its QR code, or its address typed. */
@Composable
private fun Find(state: FirstRunState, onAt: (String) -> Unit, noLock: Boolean, onSetLock: () -> Unit) {
    var address by rememberSaveable { mutableStateOf("kiwi.local") }
    var scanning by rememberSaveable { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed -> scanning = allowed }
    if (scanning) {
        BackHandler { scanning = false }
        Box(Modifier.fillMaxSize()) {
            Scanner(
                // its QR code, with its certificate's sum or (an older starter) without: then it is compared by eye
                onText = { text -> if (io.github.derlocke_ng.kiwi.core.Stick.code(text) != null || text.startsWith("https://") && runCatching { Starter.parse(text) }.isSuccess) { scanning = false; onAt(text) } },
                modifier = Modifier.fillMaxSize(),
            )
            Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.first_scan_how), color = Color.White)
                Button(onClick = { scanning = false }) { Text(stringResource(R.string.cancel)) }
            }
        }
        return
    }
    Page {
        Text(stringResource(R.string.first_title), style = MaterialTheme.typography.headlineLarge)
        Text(stringResource(R.string.first_find_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (noLock) LockFirst(onSetLock)
        Button(onClick = { camera.launch(Manifest.permission.CAMERA) }, enabled = !state.busy && !noLock) { Text(stringResource(R.string.first_scan)) }
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.first_address)) },
            singleLine = true,
            enabled = !state.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        )
        OutlinedButton(onClick = { onAt(address) }, enabled = !state.busy && !noLock && address.isNotBlank()) { Text(stringResource(R.string.first_connect)) }
        Trouble(state.problem, state.detail)
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

/** A typed address: its certificate's start, to compare with its screen. */
@Composable
private fun Compare(pairs: String, onSame: (Boolean) -> Unit) {
    Page {
        Text(stringResource(R.string.first_compare), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.first_compare_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth()) {
            Text(pairs, Modifier.padding(16.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onSame(true) }) { Text(stringResource(R.string.first_same)) }
            OutlinedButton(onClick = { onSame(false) }) { Text(stringResource(R.string.first_not_same)) }
        }
    }
}

/** The questions, a step at a time: the setup code first, this phone and the page's password last. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Questions(
    state: FirstRunState,
    model: String,
    onMake: (code: String, answers: Map<String, String>, password: String, name: String, apps: Map<String, List<String>>) -> Unit,
    onHoster: (code: String, hoster: String, keys: Map<String, String>) -> Unit,
    onAgain: () -> Unit,
    onCode: (code: String, then: () -> Unit) -> Unit,
    onSetLock: () -> Unit,
    onRestore: () -> Unit,
) {
    val form = state.form ?: return
    val all = form.steps.flatMap { it.questions }
    // every answer starts as its default: the conditions read them
    // kept in the saved state: Android may end Kiwi while the hoster's sign-in is open in the browser
    val answers = rememberSaveable(form, saver = answersSaver(all.filter { it.secret }.map { it.id }.toSet())) { mutableStateMapOf<String, String>().apply { all.forEach { q -> if (q.type != "machines" && q.type != "apps") put(q.id, q.defaultText) } } }
    var page by rememberSaveable { mutableStateOf(0) }
    // the setup code opens the machine: never kept in the saved state
    var code by remember { mutableStateOf("") }
    // back after Android ended Kiwi: the answers are there, the setup code is typed again on the first page
    LaunchedEffect(Unit) { if (page > 0 && code.isEmpty()) page = 0 }
    var name by rememberSaveable { mutableStateOf(controllerNameFrom(model)) }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var more by rememberSaveable { mutableStateOf(false) }
    val last = form.steps.size
    // not while the network is being made: the phone would not keep its answer
    BackHandler(enabled = !state.busy) { if (page > 0) page-- else onAgain() }
    Page {
        LinearProgressIndicator(progress = { (page + 1f) / (last + 1) }, modifier = Modifier.fillMaxWidth())
        if (page < last) {
            val step = form.steps[page]
            Text(step.title, style = MaterialTheme.typography.headlineMedium)
            if (step.intro.isNotEmpty()) Text(step.intro)
            step.notes.forEach { Text("• $it", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            if (page == 0 && form.fromPhone.isNotEmpty()) Text(stringResource(R.string.first_from_phone, form.fromPhone.joinToString(", ")), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (page == 0) CodeField(code, state.wrong["code"], !state.busy) { code = it }
            val asked = step.questions.filter { it.asked(answers) }
            // the advanced ones are asked as any other, only behind their fold
            val ask: @Composable (Question) -> Unit = { q ->
                if (q.type == "apps") AppPicker(q.label, q.help, state.wrong[q.id], form.apps, form.apps.ticked(answers[q.id], answers[q.preset])) { answers[q.id] = it } else Ask(q, answers, state, code, form.thisMachine, onHoster, apps = all.filter { it.type == "apps" && it.preset == q.id }.map { it.id })
            }
            asked.filter { !it.advanced }.forEach { q -> ask(q) }
            val advanced = asked.filter { it.advanced }
            if (advanced.isNotEmpty()) {
                TextButton(onClick = { more = !more }) { Text(stringResource(if (more) R.string.settings_less else R.string.settings_more_n, advanced.size)); androidx.compose.material3.Icon(if (more) androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp else androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown, contentDescription = null) }
                if (more) advanced.forEach { q -> ask(q) }
            }
            // what still has no answer: named under the buttons, as the field may be far up the page
            val missing = (if (page == 0 && code.isBlank()) listOf(stringResource(R.string.first_code)) else emptyList()) +
                asked.filter { it.required && answers[it.id].isNullOrBlank() }.map { it.label }
            // what the code or the hoster's sign-in met: said on the page it belongs to
            Trouble(state.problem, state.detail)
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (page > 0) OutlinedButton(onClick = { page--; more = false }) { Text(stringResource(R.string.back)) }
                Button(
                    // a wrong setup code is said here, not after every question
                    onClick = { if (page == 0) onCode(code) { page = 1; more = false } else { page++; more = false } },
                    enabled = missing.isEmpty() && !state.busy,
                ) { Text(stringResource(R.string.next)) }
            }
            if (missing.isNotEmpty()) Text(stringResource(R.string.first_missing, missing.joinToString(", ")), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (page == 0 && !state.busy) RestoreCard(onRestore)
        } else {
            Text(stringResource(R.string.first_last), style = MaterialTheme.typography.headlineMedium)
            PhoneAndPassword(
                name, null, { name = it },
                password, state.wrong["password"], { password = it },
                again, { again = it }, !state.busy,
            )
            // what the control node found wrong, by question: said here, and the way back to it
            state.wrong.filterKeys { it !in setOf("password", "code") }.forEach { (id, why) ->
                Text("${all.firstOrNull { it.id == id }?.label ?: id}: $why", color = MaterialTheme.colorScheme.error)
            }
            // an older starter checks the code only now: typed again here, not four pages back
            state.wrong["code"]?.let { why -> CodeField(code, why, !state.busy) { code = it } }
            if (state.problem == io.github.derlocke_ng.kiwi.core.Problem.NoScreenLock) {
                LockFirst(onSetLock)
            } else {
                Trouble(state.problem.takeIf { state.wrong.isEmpty() }, state.detail)
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { page-- }, enabled = !state.busy) { Text(stringResource(R.string.back)) }
                Button(
                    onClick = {
                        val asked = all.filter { it.type != "machines" && it.type != "apps" && it.asked(answers) }.associate { it.id to answers[it.id].orEmpty() }
                        val apps = all.filter { it.type == "apps" && it.asked(answers) && it.id in answers }.associate { it.id to form.apps.ticked(answers[it.id], null) }
                        onMake(code, asked, password, name, apps)
                    },
                    enabled = !state.busy && isControllerName(name) && password.length >= PAGE_PASSWORD && password == again && code.isNotBlank(),
                ) { Text(stringResource(R.string.first_make)) }
            }
        }
    }
}

/** This phone's name as a controller. */
@Composable
internal fun PhoneName(name: String, wrong: String?, enabled: Boolean, onName: (String) -> Unit) = OutlinedTextField(
    value = name,
    onValueChange = onName,
    modifier = Modifier.fillMaxWidth(),
    label = { Text(stringResource(R.string.join_name)) },
    supportingText = wrong?.let { { Text(it) } },
    isError = wrong != null || !isControllerName(name),
    enabled = enabled,
    singleLine = true,
)

/** This phone's name as a controller, and the network password twice: the last page of a first run and of a restore. */
@Composable
internal fun PhoneAndPassword(
    name: String,
    nameWrong: String?,
    onName: (String) -> Unit,
    password: String,
    passwordWrong: String?,
    onPassword: (String) -> Unit,
    again: String,
    onAgain: (String) -> Unit,
    enabled: Boolean,
    label: Int = R.string.first_password,
) {
    KeepOutOfScreenshots()
    PhoneName(name, nameWrong, enabled, onName)
    OutlinedTextField(
        value = password,
        onValueChange = onPassword,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        supportingText = { Text(passwordWrong ?: stringResource(R.string.first_password_what, PAGE_PASSWORD)) },
        isError = passwordWrong != null,
        enabled = enabled,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
    )
    OutlinedTextField(
        value = again,
        onValueChange = onAgain,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.first_password_again)) },
        isError = again.isNotEmpty() && again != password,
        enabled = enabled,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
    )
}

/** One question, by its kind. */
@Composable
private fun Ask(q: Question, answers: MutableMap<String, String>, state: FirstRunState, code: String, thisMachine: String?, onHoster: (String, String, Map<String, String>) -> Unit, apps: List<String> = emptyList()) {
    val wrong = state.wrong[q.id]
    if (q.secret) KeepOutOfScreenshots()
    when (q.type) {
        "choice" -> Column {
            // a preset picked anew starts its apps' ticks again, as in Kiwi Server
            val pick = { value: String -> if (answers[q.id] != value) { answers[q.id] = value; apps.forEach(answers::remove) } }
            Text(q.label, fontWeight = FontWeight.SemiBold)
            if (q.help.isNotEmpty()) Text(q.help, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            q.options.forEach { o ->
                Row(Modifier.fillMaxWidth().clickable { pick(o.value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = answers[q.id] == o.value, onClick = { pick(o.value) })
                    Column {
                        Text(o.label)
                        if (o.help.isNotEmpty()) Text(o.help, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (wrong != null) Text(wrong, color = MaterialTheme.colorScheme.error)
        }
        // a server at the hoster: signed in there, its servers listed, one chosen
        "lookup" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(q.label, fontWeight = FontWeight.SemiBold)
            val signIn = state.hoster
            if (signIn?.servers.isNullOrEmpty()) {
                val hoster = answers[q.lookup].orEmpty()
                HosterAsk(q.keys[hoster].orEmpty(), enabled = code.isNotBlank() && !state.busy) { onHoster(code, hoster, it) }
                if (signIn != null && signIn.userCode.isNotEmpty()) Text(stringResource(R.string.first_hoster_code, signIn.userCode), fontFamily = FontFamily.Monospace)
                if (signIn?.error?.isNotEmpty() == true) Text(signIn.error, color = MaterialTheme.colorScheme.error)
            } else {
                signIn?.servers?.forEach { server ->
                    Row(
                        Modifier.fillMaxWidth().clickable { answers[q.id] = server.id; answers["master_address"] = server.address }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = answers[q.id] == server.id, onClick = { answers[q.id] = server.id; answers["master_address"] = server.address })
                        Text("${server.name} · ${server.address}")
                    }
                }
            }
        }
        // the machines at home: this machine is the first; more come later from Add
        "machines" -> Column {
            Text(q.label, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.first_this_machine, thisMachine.orEmpty().ifEmpty { "–" }), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> OutlinedTextField(
            value = answers[q.id].orEmpty(),
            onValueChange = { answers[q.id] = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(q.label + if (q.required) " *" else "") },
            supportingText = (wrong ?: shortHelp(q.help).first.takeIf { it.isNotEmpty() })?.let { { Text(it) } },
            trailingIcon = shortHelp(q.help).second.takeIf { it.isNotEmpty() }?.let { { InfoMark(it) } },
            isError = wrong != null,
            singleLine = true,
            visualTransformation = if (q.secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = if (q.secret) KeyboardType.Password else KeyboardType.Text),
        )
    }
}

/** The recovery key, once: kept out of screenshots, and on only with its last characters typed back. */
@Composable
private fun Recovery(state: FirstRunState, onDone: () -> Unit) {
    val made = state.made ?: return
    KeepOutOfScreenshots()
    var typed by remember { mutableStateOf("") }
    Page {
        Text(stringResource(if (made.restored) R.string.restore_done else R.string.first_made), style = MaterialTheme.typography.headlineMedium)
        // a restored network that keeps its own recovery key has none to show: Kiwi goes on by itself
        if (made.recoveryKey.isNotEmpty()) KeyWrittenDown(made.recoveryKey, stringResource(R.string.first_recovery_apart), typed) { typed = it }
        if (made.error.isNotEmpty()) Text(made.error, color = MaterialTheme.colorScheme.error)
        Trouble(state.problem, state.detail)
        Button(onClick = onDone, enabled = !state.busy && (made.recoveryKey.isEmpty() || Rekey.typedRight(made.recoveryKey, typed))) { Text(stringResource(R.string.next)) }
    }
}

/** The first run's answers for the saved state, which Android writes to its storage: a [secret] one is left empty there. */
internal fun answersKept(answers: Map<String, String>, secret: Set<String>): List<String> =
    answers.flatMap { (k, v) -> listOf(k, if (k in secret) "" else v) }

/** The first run's answers, kept in the saved state as id, answer, id, answer; the [secret] ones are typed again. */
private fun answersSaver(secret: Set<String>) = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateMap<String, String>, String>(
    save = { m -> answersKept(m, secret) },
    restore = { l -> mutableStateMapOf<String, String>().apply { l.chunked(2).forEach { if (it.size == 2) put(it[0], it[1]) } } },
)
