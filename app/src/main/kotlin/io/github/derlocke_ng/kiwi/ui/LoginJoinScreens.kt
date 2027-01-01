package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.core.MIN_PASSWORD
import io.github.derlocke_ng.kiwi.core.Recovery
import io.github.derlocke_ng.kiwi.core.controllerNameFrom
import io.github.derlocke_ng.kiwi.core.isControllerName
import io.github.derlocke_ng.kiwi.core.passwordLength
import io.github.derlocke_ng.kiwi.ui.theme.tone

/** Why a login did not bring the phone in, as the control node says it in one word (kiwi-server 665). */
enum class LoginRefused { NoRole, NotAllowed, Blocked, Over }

/**
 * A phone that joins by its person's login (kiwi-server's design JOIN-BY-LOGIN). [network]: its domain. [fingerprint]: this
 * phone's controller key, to compare on another device. [by]: the person's own devices that can say yes; [admin] and
 * [recovery]: whether another admin or the recovery key can.
 */
data class LoginJoinState(
    val network: String,
    val fingerprint: String = "",
    val by: List<String> = emptyList(),
    val admin: Boolean = false,
    val recovery: Boolean = false,
    val busy: Boolean = false,
    /** What the control node said of a recovery key it did not take. */
    val said: String? = null,
    val step: LoginStep = LoginStep.Start,
    val refused: LoginRefused? = null,
    /** The page where the person logs in. */
    val page: String = "",
    val problem: io.github.derlocke_ng.kiwi.core.Problem? = null,
    val detail: String? = null,
    /** It waits for a yes though its person logged in with a second factor: that one is new. */
    val newFactor: Boolean = false,
)

enum class LoginStep { Start, Page, Waits, Elsewhere, Closed, Recovery, Refused }

/** The names the login goes over: the control page's own, and the accounts' (id.…) of the same domain. */
internal fun loginNames(page: String): (host: String) -> Boolean {
    val control = runCatching { java.net.URI(page).host }.getOrNull().orEmpty().lowercase()
    val domain = control.substringAfter('.', "")
    return { host -> host.lowercase().trimEnd('.').let { it == control && it.isNotEmpty() || domain.isNotEmpty() && it.startsWith("id.") && it.endsWith(".$domain") } }
}

/**
 * The accounts lost the thread: after a wrong password their "Return to Login" knows nothing of the join any more, and a login there
 * ends at their list of apps. Neither address stands on the way of a login that Kiwi's page began.
 */
internal fun lostThread(url: String): Boolean {
    val at = runCatching { java.net.URI(url) }.getOrNull() ?: return false
    return at.host.orEmpty().lowercase().startsWith("id.") && at.path.orEmpty().trimEnd('/') in setOf("/ui/login", "/ui/apps")
}

/** Joining by login, whichever step it is at. */
@Composable
fun LoginJoinScreen(
    state: LoginJoinState, caPem: String, lookup: io.github.derlocke_ng.kiwi.core.Lookup, model: String, screenLock: Boolean, onSetScreenLock: () -> Unit, onScan: (() -> Unit)?,
    onLogin: (name: String, password: String?) -> Unit, onElsewhere: () -> Unit, onRecovery: (open: Boolean) -> Unit, onKey: (String) -> Unit, onCancel: () -> Unit,
) {
    androidx.activity.compose.BackHandler(enabled = state.step != LoginStep.Start) { if (state.step == LoginStep.Recovery) onRecovery(false) else onCancel() }
    when (state.step) {
        LoginStep.Start -> LoginJoinStart(state, model, screenLock, onSetScreenLock, onScan, onLogin)
        LoginStep.Page -> {
            val ours = remember(state.page) { loginNames(state.page) }
            var at by remember(state.page) { mutableStateOf(state.page) }
            // back from the accounts: logged in, and another device is no help any more
            var been by remember(state.page) { mutableStateOf(false) }
            val host = android.net.Uri.parse(at).host.orEmpty()
            var round by remember(state.page) { mutableStateOf(0) }
            var noPasskey by remember(state.page) { mutableStateOf(false) }
            LoginPageFrame(host, onCancel, onElsewhere.takeUnless { been && !host.startsWith("id.") }, noPasskey) {
                androidx.compose.runtime.key(round) { Web(
                    state.page, "", caPem, listOf("*." + state.network), ours, lookup, bar = false,
                    onAt = {
                        // the join's own page once more: it leads to the login again
                        if (lostThread(it)) { round++; at = state.page } else {
                            at = it
                            if (android.net.Uri.parse(it).host.orEmpty().startsWith("id.")) been = true
                        }
                    }, onPasskey = { noPasskey = true }, onClose = onCancel,
                ) }
            }
        }
        LoginStep.Waits -> LoginWaitsScreen(state, { onRecovery(true) }, onCancel)
        LoginStep.Elsewhere -> LoginElsewhereScreen(state, { onRecovery(true) }, onCancel)
        LoginStep.Closed -> LoginStoreClosedScreen(state, { onRecovery(true) }, onCancel)
        LoginStep.Recovery -> LoginRecoveryScreen(state, onKey) { onRecovery(false) }
        LoginStep.Refused -> LoginRefusedScreen(state.refused ?: LoginRefused.NotAllowed, onCancel, onCancel)
    }
}

/** Join a network this phone knows: its account logs in, no code and no link. A phone that is new to it scans one. */
@Composable
fun LoginJoinStart(state: LoginJoinState, model: String, screenLock: Boolean, onSetScreenLock: () -> Unit, onScan: (() -> Unit)?, onLogin: (name: String, password: String?) -> Unit) {
    var name by rememberSaveable { mutableStateOf(controllerNameFrom(model)) }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var own by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val lockFits = when (own) {
        null -> false
        true -> passwordLength(password) >= MIN_PASSWORD && password == again
        false -> screenLock
    }
    Page {
        Text(stringResource(R.string.join_title), style = MaterialTheme.typography.headlineLarge)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Letter(state.network, State.Ok.tone(), 40.dp)
                Text(state.network, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            }
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.join_name)) },
            isError = !isControllerName(name),
            enabled = !state.busy,
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
        )
        Text(stringResource(R.string.lock_which), style = MaterialTheme.typography.titleMedium)
        LockChoice(own, screenLock, !state.busy, { own = it }, onSetScreenLock)
        if (own == true) PasswordFields(password, { password = it }, again, { again = it }, R.string.password_or_pin, !state.busy)
        Trouble(state.problem, state.detail)
        state.said?.takeIf { it.isNotEmpty() }?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(
            onClick = { onLogin(name, password.takeIf { own == true }) },
            enabled = !state.busy && isControllerName(name) && lockFits, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.login_join_do)) }
        if (onScan != null) OutlinedButton(onClick = onScan, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.login_join_scan)) }
    }
}

/**
 * The network's own login page inside Kiwi ([page]): the phone's browser does not know the network's CA. Close ends the join,
 * at any time: an account without a role never comes back from its login. A passkey does not work in here ([onOther]; null once
 * somebody is logged in): once the page asked for one ([noPasskey]), that is said, and the way that works is the button to press.
 */
@Composable
fun LoginPageFrame(host: String, onClose: () -> Unit, onOther: (() -> Unit)?, noPasskey: Boolean = false, page: @Composable () -> Unit) {
    KeepOutOfScreenshots()
    Surface(Modifier.fillMaxSize()) {
        // (not squeezed by the keyboard: the page lifts itself to the field typed in, Web)
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime))) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancel)) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.login_join_page), style = MaterialTheme.typography.titleMedium)
                    Text(host, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { page() }
            if (onOther != null) {
                HorizontalDivider()
                val wide = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                if (noPasskey) {
                    Text(stringResource(R.string.passkey_not_here), Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
                    Button(onClick = onOther, modifier = wide) { Text(stringResource(R.string.login_join_other)) }
                } else {
                    OutlinedButton(onClick = onOther, modifier = wide) { Text(stringResource(R.string.login_join_other)) }
                }
            }
        }
    }
}

/** Logged in, and without a second factor that is not enough: who can say yes, the person's own devices by their names. */
@Composable
fun LoginWaitsScreen(state: LoginJoinState, onRecovery: () -> Unit, onCancel: () -> Unit) = Page {
    Text(stringResource(R.string.join_step_waits), style = MaterialTheme.typography.headlineLarge)
    if (state.newFactor) Text(stringResource(R.string.login_waits_factor))
    if (state.by.isNotEmpty()) {
        Text(stringResource(R.string.login_waits_own), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            state.by.forEachIndexed { i, device ->
                if (i > 0) HorizontalDivider()
                Text(device, Modifier.padding(horizontal = 16.dp, vertical = 14.dp), fontWeight = FontWeight.SemiBold)
            }
        }
        if (state.admin) Text(stringResource(R.string.login_waits_or_admin), color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else if (state.admin) {
        Text(stringResource(R.string.login_waits_admin), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text(stringResource(R.string.login_waits_same), style = MaterialTheme.typography.labelLarge)
    KeyPrint(state.fingerprint)
    LinearProgressIndicator(Modifier.fillMaxWidth())
    WaysOn(state, onRecovery, onCancel)
}

/** The page's login does not work in here (a passkey, say): on a computer it does, and the yes is given there. */
@Composable
fun LoginElsewhereScreen(state: LoginJoinState, onRecovery: () -> Unit, onCancel: () -> Unit) = Page {
    Text(stringResource(R.string.login_join_other), style = MaterialTheme.typography.headlineLarge)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.login_other_1, "control." + state.network))
            Text(stringResource(R.string.login_other_2))
            Text(stringResource(R.string.login_other_3))
        }
    }
    KeyPrint(state.fingerprint)
    LinearProgressIndicator(Modifier.fillMaxWidth())
    WaysOn(state, onRecovery, onCancel)
}

/** After the control node's restart, say: accounts cannot log in before the store is open. It goes on by itself then. */
@Composable
fun LoginStoreClosedScreen(state: LoginJoinState, onRecovery: () -> Unit, onCancel: () -> Unit) = Page {
    Text(stringResource(R.string.login_closed), style = MaterialTheme.typography.headlineLarge)
    Text(stringResource(R.string.login_closed_what))
    Text(stringResource(R.string.login_closed_then), color = MaterialTheme.colorScheme.onSurfaceVariant)
    LinearProgressIndicator(Modifier.fillMaxWidth())
    WaysOn(state, onRecovery, onCancel)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaysOn(state: LoginJoinState, onRecovery: () -> Unit, onCancel: () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (state.recovery) OutlinedButton(onClick = onRecovery) { Text(stringResource(R.string.login_recovery)) }
    OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
}

/** The recovery key as the yes: typed or scanned here, never on the page. The login still says whose phone it is. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginRecoveryScreen(state: LoginJoinState, onKey: (String) -> Unit, onBack: () -> Unit) {
    KeepOutOfScreenshots()
    var key by remember { mutableStateOf("") }
    Page {
        Text(stringResource(R.string.login_recovery), style = MaterialTheme.typography.headlineLarge)
        Text(stringResource(R.string.login_recovery_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        RecoveryKeyField(key, state.said, !state.busy) { key = it }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onKey(key) }, enabled = !state.busy && Recovery.whole(key)) { Text(stringResource(R.string.login_recovery_do)) }
            OutlinedButton(onClick = onBack, enabled = !state.busy) { Text(stringResource(R.string.back)) }
        }
    }
}

/** The same person has a phone of that name in the network already: the one from before, as a rule. It goes only by their word. */
@Composable
fun OldPhoneDialog(old: io.github.derlocke_ng.kiwi.core.LoginJoin.Yours, onAnswer: (remove: Boolean) -> Unit) = androidx.compose.material3.AlertDialog(
    onDismissRequest = { onAnswer(false) },
    title = { Text(stringResource(R.string.old_phone, old.name)) },
    text = {
        Text(
            if (old.last <= 0) stringResource(R.string.old_phone_never)
            else stringResource(R.string.old_phone_last, android.text.format.DateUtils.getRelativeTimeSpanString(old.last * 1000).toString()),
        )
    },
    confirmButton = { Button(onClick = { onAnswer(true) }) { Text(stringResource(R.string.remove)) } },
    dismissButton = { OutlinedButton(onClick = { onAnswer(false) }) { Text(stringResource(R.string.old_phone_keep)) } },
)

/** The phone from before was removed, and [what] of it is still somewhere: not a line that goes by, as nothing says it again here. */
@Composable
fun OldPhoneLeftDialog(name: String, what: String, onClose: () -> Unit) = androidx.compose.material3.AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.removed_left, name)) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(what)
            Text(stringResource(R.string.removed_left_then), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    },
    confirmButton = { Button(onClick = onClose) { Text(stringResource(R.string.close)) } },
)

/** It ended without the phone in it, and what helps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginRefusedScreen(why: LoginRefused, onAgain: () -> Unit, onClose: () -> Unit) = Page {
    Text(stringResource(if (why == LoginRefused.Over) R.string.login_over else R.string.login_refused), style = MaterialTheme.typography.headlineLarge)
    Text(
        stringResource(
            when (why) {
                LoginRefused.NoRole -> R.string.login_no_role
                LoginRefused.NotAllowed -> R.string.login_not_allowed
                LoginRefused.Blocked -> R.string.login_blocked
                LoginRefused.Over -> R.string.login_over_what
            },
        ),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // (without a role, or before the password is another one, the next try ends the same way)
        if (why == LoginRefused.Over || why == LoginRefused.NotAllowed) {
            Button(onClick = onAgain) { Text(stringResource(R.string.try_again)) }
            OutlinedButton(onClick = onClose) { Text(stringResource(R.string.close)) }
        } else {
            Button(onClick = onClose) { Text(stringResource(R.string.close)) }
        }
    }
}
