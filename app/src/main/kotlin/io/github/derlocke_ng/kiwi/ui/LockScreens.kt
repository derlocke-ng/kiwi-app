package io.github.derlocke_ng.kiwi.ui

import android.os.SystemClock
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.SessionViewModel
import io.github.derlocke_ng.kiwi.SessionViewModel.LockSeen
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.MIN_PASSWORD
import io.github.derlocke_ng.kiwi.core.passwordLength
import io.github.derlocke_ng.kiwi.core.Phone
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.lock.askOwner
import io.github.derlocke_ng.kiwi.vpn.VpnSeen
import kotlinx.coroutines.delay

/** The VPN on the lock screen: on and off, no more of it while Kiwi is locked; [onOpen] shows how it stands. */
class LockedVpn(val seen: VpnSeen, val onSwitch: (Boolean) -> Unit, val onOpen: () -> Unit)

/**
 * Kiwi locked: whose it is, and the ways in. The password or PIN and beside it the fingerprint, or the phone's screen lock.
 * Wrong tries are told as they are counted; nothing is ever erased.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LockedScreen(
    state: Session.Locked,
    seen: LockSeen,
    whose: String,
    onUnlock: (lock: Lock, password: String?, afterAsking: Boolean, released: javax.crypto.Cipher?) -> Unit,
    onAsked: (declined: Boolean) -> Unit,
    onForget: () -> Unit,
    vpn: LockedVpn? = null,
    repin: String? = null,
    onRepinLook: () -> Unit = {},
    onRepinSame: (Boolean) -> Unit = {},
    onWaited: () -> Unit = {},
    /** The control page's address typed by hand, where Kiwi did not find it. */
    address: SessionViewModel.AddressAsked? = null,
    onAskAddress: (Boolean) -> Unit = {},
    onAddress: (String) -> Unit = {},
) {
    address?.let { AddressDialog(it, onAddress) { onAskAddress(false) } }
    val activity = LocalActivity.current as? FragmentActivity
    // the first machine made a new certificate (its page restarted): compared with its screen again
    if (repin != null) {
        AlertDialog(
            onDismissRequest = { onRepinSame(false) },
            title = { Text(stringResource(R.string.first_compare)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.first_compare_what))
                    Text(repin, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = { Button(onClick = { onRepinSame(true) }) { Text(stringResource(R.string.first_same)) } },
            dismissButton = { OutlinedButton(onClick = { onRepinSame(false) }) { Text(stringResource(R.string.first_not_same)) } },
        )
    }
    val title = stringResource(R.string.unlock_title)
    val subtitle = stringResource(R.string.unlock_what)
    val cancel = stringResource(R.string.cancel)
    // before Android 11 its own question lets a weak face through, which opens no key: there the phone's PIN page asks
    val byPin = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { answer ->
        if (answer.resultCode == android.app.Activity.RESULT_OK) onUnlock(Lock.ScreenLock, null, true, null) else onAsked(true)
    }
    LaunchedEffect(state.ask, state.cipher) {
        val lock = state.ask
        @Suppress("DEPRECATION")
        val pin = if (lock != Lock.ScreenLock || android.os.Build.VERSION.SDK_INT >= 30) null
        else activity?.getSystemService(android.app.KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(title, subtitle)
        if (pin != null) {
            onAsked(false)
            byPin.launch(pin)
        } else if (lock != null && activity != null) {
            val cipher = state.cipher
            onAsked(false)
            askOwner(activity, lock, title, subtitle, cancel, cipher) { yes, released -> if (yes) onUnlock(lock, null, true, released) else onAsked(true) }
        }
    }
    // the seconds of a wait, counted down where somebody looks at them
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(seen.waitUntil) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            if (now >= seen.waitUntil) break
            delay(500)
        }
        // (over, and written down as over)
        if (seen.waitUntil > 0) onWaited()
    }
    val waits = ((seen.waitUntil - now + 999) / 1000).coerceAtLeast(0)
    var password by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    // left half typed: whoever comes back begins anew
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { password = ""; shown = false }
    var forgetting by rememberSaveable { mutableStateOf(false) }
    Page {
        Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(44.dp))
            Text(stringResource(R.string.locked), Modifier.semantics { heading() }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineMedium)
            val network = state.membership.url.removePrefix("https://").substringBefore('/').substringBefore(':').removePrefix("control.")
            Text(network, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                buildAnnotatedString {
                    append(stringResource(R.string.logged_in_as))
                    append(" ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) { append(whose) }
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val own = Lock.Password in state.locks
                // why the quick way is not there this time
                when (seen.finger.takeIf { own }) {
                    Phone.Finger.Restarted -> R.string.finger_restarted
                    Phone.Finger.Changed -> R.string.finger_changed
                    else -> null
                }?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                // (what is wrong with the password stands at its field)
                val atField = state.problem == Problem.WrongPassword || state.problem == Problem.TooManyTries
                if (!(atField && own)) Trouble(state.problem.takeUnless { it == Problem.FingersChanged || it == Problem.PasswordFirst }, state.detail)
                if (state.membership.pin != null && state.problem == Problem.NotTrusted) {
                    OutlinedButton(onClick = onRepinLook, enabled = !state.busy) { Text(stringResource(R.string.repin)) }
                } else if (state.problem == Problem.NotTrusted) {
                    // off through the whole overlap of a CA rotation: the way back, in words (the button is below)
                    Text(stringResource(R.string.ca_new_perhaps))
                }
                if (state.problem == Problem.AddressGone) {
                    OutlinedButton(onClick = { onAskAddress(true) }, enabled = !state.busy) { Text(stringResource(R.string.address_type)) }
                }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (own) {
                    KeepOutOfScreenshots()
                    val may = !state.busy && waits == 0L && password.isNotEmpty()
                    val unlock = { onUnlock(Lock.Password, password, false, null); password = ""; shown = false }
                    val said = when {
                        waits > 0 -> stringResource(R.string.lock_waits, shortWait(waits))
                        state.problem == Problem.WrongPassword -> pluralStringResource(R.plurals.lock_wrong, seen.left, seen.left)
                        else -> null
                    }
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.password_or_pin)) },
                        // (a wait is read, though nothing can be typed meanwhile: not in the grey of a field that is off)
                        supportingText = said?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = if (waits > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error) } },
                        isError = waits == 0L && state.problem == Problem.WrongPassword,
                        enabled = !state.busy && waits == 0L,
                        singleLine = true,
                        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { ShowTyped(shown) { shown = it } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (may) unlock() }),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = unlock, enabled = may) { Text(stringResource(R.string.unlock_short)) }
                        if (seen.finger == Phone.Finger.Now) {
                            OutlinedButton(onClick = { password = ""; shown = false; onUnlock(Lock.Biometric, null, false, null) }, enabled = !state.busy) { Text(stringResource(R.string.lock_biometric)) }
                        }
                        // set beside the password by an older Kiwi: there until the password was given once
                        if (Lock.ScreenLock in state.locks) {
                            OutlinedButton(onClick = { password = ""; shown = false; onUnlock(Lock.ScreenLock, null, false, null) }, enabled = !state.busy) { Text(stringResource(R.string.lock_screen)) }
                        }
                    }
                } else {
                    val by = if (Lock.ScreenLock in state.locks) Lock.ScreenLock else Lock.Biometric
                    Button(onClick = { onUnlock(by, null, false, null) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.unlock_short))
                    }
                }
            }
        }
        OutlinedButton(onClick = { forgetting = true }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.join_again)) }
        // the VPN is what leads to the control node: it is reached with Kiwi locked
        if (vpn != null) if (vpn.seen.has) VpnOnLock(vpn) else VpnCard(vpn.onOpen, false)
    }
    if (forgetting) {
        AlertDialog(
            onDismissRequest = { forgetting = false },
            title = { Text(stringResource(R.string.forget_title)) },
            text = { Text(stringResource(R.string.forget_what, state.membership.name), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    onClick = { forgetting = false; onForget() },
                ) { Text(stringResource(R.string.forget)) }
            },
            dismissButton = { OutlinedButton(onClick = { forgetting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** What is typed, to be seen or not: a PIN is only right where the keyboard wrote what one means. */
@Composable
internal fun ShowTyped(shown: Boolean, onShown: (Boolean) -> Unit) {
    androidx.compose.material3.IconButton(onClick = { onShown(!shown) }) {
        Icon(if (shown) EyeShut else Eye, contentDescription = stringResource(if (shown) R.string.hide else R.string.show))
    }
}

/** An eye drawn as the areas' icons are: lines of one width. With a stroke through it where a tap hides what is seen. */
private fun eye(through: Boolean) = androidx.compose.ui.graphics.vector.ImageVector.Builder("eye", 24.dp, 24.dp, 24f, 24f).apply {
    val lines = listOf("M2 12C4.5 7.5 8 5.2 12 5.2S19.5 7.5 22 12C19.5 16.5 16 18.8 12 18.8S4.5 16.5 2 12Z", "M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12Z") + if (through) listOf("M4 20L20 4") else emptyList()
    for (line in lines) addPath(
        androidx.compose.ui.graphics.vector.addPathNodes(line), stroke = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black), strokeLineWidth = 1.8f,
        strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round, strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round,
    )
}.build()

private val Eye by lazy { eye(false) }
private val EyeShut by lazy { eye(true) }

/** "48 s", "5 min": a wait as it is said, rounded up. */
@Composable
private fun shortWait(seconds: Long): String =
    if (seconds < 60) stringResource(R.string.wait_seconds, seconds) else stringResource(R.string.wait_minutes, (seconds + 59) / 60)

@Composable
private fun VpnOnLock(vpn: LockedVpn) {
    var offing by rememberSaveable { mutableStateOf(false) }
    val seen = vpn.seen
    if (offing) ConfirmAction(R.string.vpn_off_blocks_ask, onYes = { offing = false; vpn.onSwitch(false) }, onNo = { offing = false })
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        SwitchLine(
            stringResource(R.string.vpn),
            stringResource(
                when {
                    seen.on && seen.quiet -> R.string.vpn_silent
                    seen.on -> R.string.vpn_lock_on
                    else -> R.string.vpn_lock_off
                },
            ),
            seen.on, enabled = !seen.busy,
        ) { on -> if (!on && seen.blocks) offing = true else vpn.onSwitch(on) }
        // how it stands and what went wrong: on its page, which changes nothing while Kiwi is locked
        OutlinedButton(onClick = vpn.onOpen, modifier = Modifier.padding(start = 16.dp, bottom = 12.dp)) { Text(stringResource(R.string.vpn_lock_look)) }
    }
}

/** A line that is one switch, for the finger and for TalkBack alike. */
@Composable
private fun SwitchLine(title: String, what: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(what, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked = on, onCheckedChange = null, enabled = enabled)
    }
}

/**
 * The one choice of what opens Kiwi: its own password, or the phone's screen lock. [own] null: nothing is chosen yet, and
 * nothing is chosen for anybody. A phone without a screen lock ([screenLock] false) is sent to set one.
 */
@Composable
internal fun LockChoice(own: Boolean?, screenLock: Boolean, enabled: Boolean, onOwn: (Boolean) -> Unit, onSetScreenLock: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.selectableGroup()) {
            ChoiceLine(stringResource(R.string.lock_own), stringResource(R.string.lock_own_what), own == true, enabled) { onOwn(true) }
            HorizontalDivider()
            ChoiceLine(stringResource(R.string.lock_android), stringResource(if (screenLock) R.string.lock_android_what else R.string.lock_android_none), own == false, enabled && screenLock) { onOwn(false) }
            if (!screenLock) {
                OutlinedButton(onClick = onSetScreenLock, modifier = Modifier.padding(start = 52.dp, bottom = 12.dp)) { Text(stringResource(R.string.lock_android_set)) }
            }
        }
    }
}

@Composable
private fun ChoiceLine(title: String, what: String, on: Boolean, enabled: Boolean = true, end: (@Composable () -> Unit)? = null, onChoose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(on, enabled = enabled, role = Role.RadioButton, onClick = onChoose).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RadioButton(selected = on, onClick = null, enabled = enabled)
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
            if (what.isNotEmpty()) Text(what, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        end?.invoke()
    }
}

/** App lock, under More: what opens Kiwi, the fingerprint beside its password, and when it locks by itself. */
@Composable
internal fun AppLockGroup(
    state: Session.In,
    can: (Lock) -> Boolean,
    onSetLock: (lock: Lock, on: Boolean, password: String?) -> Unit,
    autoLock: Int,
    onAutoLock: (Int) -> Unit,
    onSetScreenLock: () -> Unit,
    onLock: () -> Unit,
) {
    val own = Lock.Password in state.locks
    var typing by rememberSaveable { mutableStateOf(false) }
    var toAndroid by rememberSaveable { mutableStateOf(false) }
    var timing by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (own && Lock.ScreenLock in state.locks) Text(stringResource(R.string.lock_both_yet), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LockChoice(own, can(Lock.ScreenLock), !state.busy, { wants -> if (wants != own) if (wants) typing = true else toAndroid = true }, onSetScreenLock)
        if (own) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                val finger = can(Lock.Biometric)
                SwitchLine(
                    stringResource(R.string.lock_biometric), stringResource(if (finger) R.string.lock_biometric_after else R.string.problem_no_biometric),
                    Lock.Biometric in state.locks, enabled = !state.busy && (finger || Lock.Biometric in state.locks),
                ) { onSetLock(Lock.Biometric, it, null) }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.password_or_pin), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    OutlinedButton(onClick = { typing = true }, enabled = !state.busy) { Text(stringResource(R.string.change)) }
                }
            }
        }
        OutlinedCard(onClick = { timing = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.auto_lock), fontWeight = FontWeight.SemiBold)
                    Text(autoLockWords(autoLock), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
        Trouble(state.problem, null)
        OutlinedButton(onClick = onLock, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.lock_now)) }
    }
    if (typing) NewPasswordDialog(changes = own, onNo = { typing = false }) { typing = false; onSetLock(Lock.Password, true, it) }
    if (toAndroid) {
        AlertDialog(
            onDismissRequest = { toAndroid = false },
            title = { Text(stringResource(R.string.lock_android_ask)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.lock_android_ask_data))
                    Text(stringResource(R.string.lock_android_ask_who))
                }
            },
            confirmButton = { Button(onClick = { toAndroid = false; onSetLock(Lock.ScreenLock, true, null) }) { Text(stringResource(R.string.change)) } },
            dismissButton = { OutlinedButton(onClick = { toAndroid = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (timing) AutoLockDialog(autoLock, { timing = false }) { onAutoLock(it) }
}

/** Kiwi's own password or PIN, new or another; what it does with what Kiwi keeps, and what a forgotten one costs. */
@Composable
private fun NewPasswordDialog(changes: Boolean, onNo: () -> Unit, onYes: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onNo,
        properties = androidx.compose.ui.window.DialogProperties(securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
        title = { Text(stringResource(if (changes) R.string.password_or_pin else R.string.lock_own_ask)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!changes) Text(stringResource(R.string.lock_own_ask_data))
                PasswordFields(password, { password = it }, again, { again = it }, R.string.password_or_pin, true)
                Text(stringResource(R.string.lock_own_forgotten), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = { onYes(password) }, enabled = passwordLength(password) >= MIN_PASSWORD && password == again) { Text(stringResource(R.string.set)) } },
        dismissButton = { OutlinedButton(onClick = onNo) { Text(stringResource(R.string.cancel)) } },
    )
}

private val AUTO_LOCK = listOf(0, 1, 5, 15, 60)

/** "5 minutes after leaving Kiwi"; [minutes] 0: at once, below: never. */
@Composable
internal fun autoLockWords(minutes: Int): String = when {
    minutes < 0 -> stringResource(R.string.auto_lock_never)
    minutes == 0 -> stringResource(R.string.auto_lock_once)
    else -> stringResource(R.string.auto_lock_after, lockTime(minutes))
}

@Composable
private fun lockTime(minutes: Int): String =
    if (minutes % 60 == 0) pluralStringResource(R.plurals.hours, minutes / 60, minutes / 60) else pluralStringResource(R.plurals.minutes, minutes, minutes)

@Composable
private fun AutoLockDialog(minutes: Int, onClose: () -> Unit, onMinutes: (Int) -> Unit) {
    var custom by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf(if (minutes > 0 && minutes !in AUTO_LOCK) minutes.toString() else "45") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.auto_lock)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (custom) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(R.string.auto_lock_minutes)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    AutoLockChoices(minutes, { onMinutes(it); onClose() }) { custom = true }
                }
            }
        },
        confirmButton = {
            if (custom) Button(onClick = { onMinutes(typed.toInt()); onClose() }, enabled = (typed.toIntOrNull() ?: 0) in 1..1440) { Text(stringResource(R.string.set)) }
        },
        dismissButton = { OutlinedButton(onClick = { if (custom) custom = false else onClose() }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun AutoLockChoices(minutes: Int, onMinutes: (Int) -> Unit, onCustom: () -> Unit) {
    Column(Modifier.selectableGroup()) {
        AUTO_LOCK.forEach { m ->
            ChoiceLine(if (m == 0) stringResource(R.string.auto_lock_at_once) else lockTime(m), if (m == 0) stringResource(R.string.auto_lock_at_once_what) else "", minutes == m) { onMinutes(m) }
        }
        val own = minutes > 0 && minutes !in AUTO_LOCK
        ChoiceLine(
            stringResource(R.string.auto_lock_custom), if (own) lockTime(minutes) else "", own,
            end = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        ) { onCustom() }
        ChoiceLine(stringResource(R.string.never), stringResource(R.string.auto_lock_never_what), minutes < 0) { onMinutes(-1) }
        Text(stringResource(R.string.auto_lock_counted), Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

/** The control page's address typed by hand. */
@Composable
internal fun AddressDialog(asked: SessionViewModel.AddressAsked, onTake: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.address_title)) },
        text = { AddressForm(asked, text) { text = it } },
        confirmButton = { androidx.compose.material3.Button(onClick = { onTake(text) }, enabled = !asked.busy && text.isNotBlank()) { Text(stringResource(R.string.address_take)) } },
        dismissButton = { OutlinedButton(onClick = onDismiss, enabled = !asked.busy) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
internal fun AddressForm(asked: SessionViewModel.AddressAsked, text: String, onText: (String) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.address_what))
        Text(stringResource(R.string.address_checked), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = text, onValueChange = onText, modifier = Modifier.fillMaxWidth(), enabled = !asked.busy, singleLine = true,
            label = { Text(stringResource(R.string.address_label)) }, placeholder = { Text("control.example.home") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        )
        if (asked.wrong) Text(stringResource(R.string.address_wrong), color = MaterialTheme.colorScheme.error)
        if (asked.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
