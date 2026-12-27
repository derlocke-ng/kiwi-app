package io.github.derlocke_ng.kiwi.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.derlocke_ng.kiwi.ui.theme.tone
import io.github.derlocke_ng.kiwi.core.State
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Card
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import io.github.derlocke_ng.kiwi.JoinStep
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Session
import io.github.derlocke_ng.kiwi.core.Invite
import io.github.derlocke_ng.kiwi.core.Lock
import io.github.derlocke_ng.kiwi.core.MIN_PASSWORD
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.controllerNameFrom
import io.github.derlocke_ng.kiwi.core.isControllerName
import io.github.derlocke_ng.kiwi.lock.askOwner

/** What the owner reads for a problem: short, and what to do. */
@StringRes
fun Problem.text(): Int = when (this) {
    Problem.NotAnInvite -> R.string.problem_not_an_invite
    Problem.BadName -> R.string.problem_bad_name
    Problem.NoName -> R.string.problem_no_name
    Problem.CodeVpnSilent -> R.string.problem_code_vpn
    Problem.BlankAddress -> R.string.problem_blank_address
    Problem.NoLocalNetwork -> R.string.problem_no_local_network
    Problem.NoAnswer -> R.string.problem_no_answer
    Problem.NotTrusted -> R.string.problem_not_trusted
    Problem.NotAControlNode -> R.string.problem_not_a_control_node
    Problem.NotANetwork -> R.string.problem_not_a_network
    Problem.NoLan -> R.string.problem_no_lan
    Problem.WrongFleet -> R.string.problem_wrong_fleet
    Problem.OtherNetwork -> R.string.problem_other_network
    Problem.InviteRefused -> R.string.problem_invite_refused
    Problem.SetUpAlready -> R.string.problem_set_up_already
    Problem.RekeyPending -> R.string.problem_rekey_pending
    Problem.OldInvite -> R.string.problem_old_invite
    Problem.LanTooBig -> R.string.problem_lan_too_big
    Problem.LanV6Only -> R.string.problem_lan_v6_only
    Problem.NoMedia -> R.string.problem_no_media
    Problem.NoFile -> R.string.problem_no_file
    Problem.MediaBuilding -> R.string.problem_media_building
    Problem.Stopped -> R.string.problem_stopped
    Problem.WrongSum -> R.string.problem_wrong_sum
    Problem.NotAStarter -> R.string.problem_not_a_starter
    Problem.UnknownController -> R.string.problem_unknown_controller
    Problem.JoinWaits -> R.string.problem_join_waits
    Problem.JoinRefused -> R.string.problem_join_refused
    Problem.JoinGone -> R.string.problem_join_gone
    Problem.OtherKey -> R.string.problem_other_key
    Problem.NotInCharge -> R.string.problem_not_in_charge
    Problem.AdminOnly -> R.string.problem_admin_only
    Problem.OperatorOnly -> R.string.problem_operator_only
    Problem.NoPerson -> R.string.problem_no_person
    Problem.WrongKey -> R.string.problem_wrong_key
    Problem.LoggedOut -> R.string.problem_logged_out
    Problem.VpnOnly -> R.string.problem_vpn_only
    Problem.OldControlNode -> R.string.problem_old_control_node
    Problem.BadAnswer -> R.string.problem_bad_answer
    Problem.NoScreenLock -> R.string.problem_no_screen_lock
    Problem.NoBiometric -> R.string.problem_no_biometric
    Problem.WeakPassword -> R.string.problem_weak_password
    Problem.WrongPassword -> R.string.problem_wrong_password
    Problem.StoreStaysClosed -> R.string.problem_store_stays_closed
    Problem.WrongRecoveryKey -> R.string.problem_wrong_recovery_key
    Problem.Locked -> R.string.problem_locked
    Problem.LastLock -> R.string.problem_last_lock
    Problem.NotAVpnConfig -> R.string.problem_not_a_vpn_config
    Problem.DeviceExists -> R.string.problem_device_exists
    Problem.DeviceRefused -> R.string.problem_device_refused
    Problem.KeyElsewhere -> R.string.problem_key_elsewhere
    Problem.JobRefused -> R.string.problem_job_refused
    Problem.Refused -> R.string.problem_refused
    Problem.VpnNotAllowed -> R.string.problem_vpn_not_allowed
    Problem.VpnFailed -> R.string.problem_vpn_failed
    Problem.MasterSilent -> R.string.problem_master_silent
    Problem.MasterOtherKey -> R.string.problem_master_other_key
    Problem.MasterNotLetIn -> R.string.problem_master_not_let_in
    Problem.NotSaved -> R.string.problem_not_saved
    Problem.Unexpected -> R.string.problem_unexpected
    Problem.KeyLost -> R.string.problem_key_lost
    Problem.KeptUnread -> R.string.problem_kept_unread
    Problem.KeptUnwritten -> R.string.problem_kept_unwritten
}

/** This phone's VPN as it stands, for what a silent control node is told with; null where Kiwi has none. */
internal val LocalVpnSeen = androidx.compose.runtime.compositionLocalOf<io.github.derlocke_ng.kiwi.vpn.VpnSeen?> { null }

/** What says only that nothing answered, without the question whether the VPN is on; null for anything else. */
@StringRes
internal fun Problem.silence(): Int? = when (this) {
    Problem.NoAnswer -> R.string.silent_no_answer
    Problem.NoName -> R.string.silent_no_name
    Problem.BlankAddress -> R.string.silent_blank_address
    else -> null
}

/** The problems whose detail is an exception's words, not the control node's. */
private val TECHNICAL = setOf(
    Problem.NoAnswer, Problem.CodeVpnSilent, Problem.NoName, Problem.BlankAddress, Problem.NoLocalNetwork, Problem.NotTrusted, Problem.NotAControlNode,
    Problem.BadAnswer, Problem.VpnFailed, Problem.Unexpected, Problem.NotANetwork,
)

/**
 * What stands under a problem: the control node's own words as they are; an exception's, which are for whoever is
 * asked for help, behind Details (the owner, 19 Dec 2026, over raw exception text on Home).
 */
@Composable
internal fun Detail(problem: Problem, detail: String, align: androidx.compose.ui.text.style.TextAlign? = null) {
    var open by rememberSaveable(detail) { mutableStateOf(problem !in TECHNICAL) }
    if (open) {
        Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = align)
    } else {
        androidx.compose.material3.OutlinedButton(onClick = { open = true }) { Text(stringResource(R.string.details)) }
    }
}

/** What a lock is called. */
@StringRes
fun Lock.label(): Int = when (this) {
    Lock.Password -> R.string.lock_password
    Lock.Biometric -> R.string.lock_biometric
    Lock.ScreenLock -> R.string.lock_screen_lock
}

/**
 * What the invite's field holds once it says [now]. An invite that is [held] stays: its field has given way to the network's
 * card, and what the field still says after that is from before. A pasted invite was wiped by it at once (27 Dec 2026).
 */
internal fun linkAfter(held: String, now: String): String = if (wholeInvite(held) != null) held else now

/** [link] as an invite, once it is one from end to end: half typed, or of an older kiwi-server, its mark is too short. */
internal fun wholeInvite(link: String): Invite? = runCatching { Invite.parse(link) }.getOrNull()?.takeIf { !it.tooOld }

/** Not in a fleet yet: paste the invite link, name the phone, choose a password or none, join. */
@Composable
fun JoinScreen(
    state: Session.Out,
    model: String,
    offered: String? = null,
    onOffered: () -> Unit = {},
    onCancel: () -> Unit = {},
    onJoin: (link: String, name: String, password: String?) -> Unit,
) {
    // the invite (its code, a one-time config with its key) is never put in saved state
    var link by remember { mutableStateOf("") }
    if (link.isNotEmpty()) KeepOutOfScreenshots()
    var name by rememberSaveable { mutableStateOf(controllerNameFrom(model)) }
    // a link handed to the app (kiwi://): filled in, with the name it brings
    LaunchedEffect(offered) {
        if (offered != null) {
            link = offered
            runCatching { Invite.parse(offered) }.getOrNull()?.name?.let { name = it }
            onOffered()
        }
    }
    // a password is never saved with the screen's state
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val passwordFits = password.isEmpty() || (password.length >= MIN_PASSWORD && password == again)
    var scanning by rememberSaveable { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed -> scanning = allowed }
    if (scanning) {
        BackHandler { scanning = false }
        Box(Modifier.fillMaxSize()) {
            // anything that is not an invite is looked past
            Scanner(
                onText = { text ->
                    runCatching { Invite.parse(text) }.getOrNull()?.let { invite ->
                        link = text.trim()
                        // a phone's one code names the phone
                        invite.name?.let { name = it }
                        scanning = false
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Column(
                Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.scan_how), color = Color.White)
                Button(onClick = { scanning = false }) { Text(stringResource(R.string.cancel)) }
            }
        }
        return
    }
    // joined, nothing read yet: only the key to compare, until a device that is in says yes (kiwi-server 953)
    if (state.step == JoinStep.Waits && state.fingerprint != null) {
        Page {
            Text(stringResource(R.string.join_step_waits), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.join_waits), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.join_key), style = MaterialTheme.typography.labelLarge)
            KeyPrint(state.fingerprint)
            LinearProgressIndicator(Modifier.fillMaxWidth())
            OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
        return
    }
    Page {
        Text(stringResource(R.string.join_title), style = MaterialTheme.typography.headlineLarge)
        // a phone's one code: its name, and a one-time VPN to join through
        val invite = remember(link) { wholeInvite(link) }
        // an invite that is read is the network it is for, not its link; Change scans or pastes another
        if (invite != null) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val host = invite.url.removePrefix("https://").substringBefore('/').substringBefore(':')
                    Letter(host.removePrefix("control."), State.Ok.tone(), 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(host, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(if (invite.vpn != null) R.string.join_with_vpn else R.string.join_link), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.OutlinedButton(onClick = { link = "" }, enabled = !state.busy) { Text(stringResource(R.string.join_change)) }
                }
            }
        } else {
            Text(stringResource(R.string.join_how), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { camera.launch(Manifest.permission.CAMERA) }, enabled = !state.busy) { Text(stringResource(R.string.scan)) }
        }
        if (invite == null) OutlinedTextField(
            value = link,
            onValueChange = { now ->
                link = linkAfter(link, now)
                runCatching { Invite.parse(link) }.getOrNull()?.name?.let { name = it }
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.join_link)) },
            enabled = !state.busy,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.join_name)) },
            supportingText = { Text(stringResource(R.string.problem_bad_name)) },
            isError = !isControllerName(name),
            enabled = !state.busy,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                keyboardType = KeyboardType.Ascii,
                autoCorrectEnabled = false,
            ),
        )
        PasswordFields(password, { password = it }, again, { again = it }, R.string.join_password, !state.busy)
        // this phone's key, as the device that allows it shows it: from the join on, and after a refusal
        state.fingerprint?.let { print ->
            Text(stringResource(R.string.join_key), style = MaterialTheme.typography.labelLarge)
            KeyPrint(print)
        }
        Trouble(state.problem, state.detail)
        if (state.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            state.step?.let { step ->
                Text(
                    stringResource(
                        when (step) {
                            JoinStep.Vpn -> R.string.join_step_vpn
                            JoinStep.Join -> R.string.join_step_join
                            JoinStep.Waits -> R.string.join_step_waits
                            JoinStep.OwnPlace -> R.string.join_step_own
                        },
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Button(
            onClick = { onJoin(link, name, password.ifEmpty { null }) },
            enabled = !state.busy && link.isNotBlank() && isControllerName(name) && passwordFits,
        ) {
            Text(stringResource(R.string.join))
        }
    }
}

/** Joined, the key locked: every lock that is set opens it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LockedScreen(
    state: Session.Locked,
    onUnlock: (lock: Lock, password: String?, afterAsking: Boolean) -> Unit,
    onAsked: (declined: Boolean) -> Unit,
    onForget: () -> Unit,
    onVpn: () -> Unit = {},
    vpnOn: Boolean = false,
    repin: String? = null,
    onRepinLook: () -> Unit = {},
    onRepinSame: (Boolean) -> Unit = {},
    onPage: () -> Unit = {},
) {
    val activity = LocalActivity.current as? FragmentActivity
    // the first machine made a new certificate (its page restarted): compared with its screen again
    if (repin != null) {
        AlertDialog(
            onDismissRequest = { onRepinSame(false) },
            title = { Text(stringResource(R.string.first_compare)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.first_compare_what))
                    Text(repin, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                }
            },
            confirmButton = { androidx.compose.material3.Button(onClick = { onRepinSame(true) }) { Text(stringResource(R.string.first_same)) } },
            dismissButton = { androidx.compose.material3.OutlinedButton(onClick = { onRepinSame(false) }) { Text(stringResource(R.string.first_not_same)) } },
        )
    }
    val title = stringResource(R.string.unlock_title)
    val subtitle = stringResource(R.string.unlock_what)
    val cancel = stringResource(R.string.cancel)
    LaunchedEffect(state.ask) {
        val lock = state.ask
        if (lock != null && activity != null) {
            onAsked(false)
            askOwner(activity, lock, title, subtitle, cancel) { yes -> if (yes) onUnlock(lock, null, true) else onAsked(true) }
        }
    }

    var password by remember { mutableStateOf("") }
    var forgetting by rememberSaveable { mutableStateOf(false) }
    Page {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
        // the network this phone manages, as a card: its name, this phone's, and the ways to open Kiwi
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val host = state.membership.url.removePrefix("https://").substringBefore('/').substringBefore(':')
                    Letter(host.removePrefix("control."), (if (state.problem != null) State.Warn else State.Ok).tone(), 48.dp)
                    Column(Modifier.weight(1f)) {
                        Text(host, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.this_phone_is, state.membership.name), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (state.problem == null && !state.busy) {
                    when (state.why) {
                        Session.Why.Started -> R.string.why_started
                        Session.Why.Idle -> R.string.why_idle
                        null -> null
                    }?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Trouble(state.problem, state.detail)
                if (state.membership.pin != null && state.problem == Problem.NotTrusted) {
                    OutlinedButton(onClick = onRepinLook, enabled = !state.busy) { Text(stringResource(R.string.repin)) }
                } else if (state.problem == Problem.NotTrusted) {
                    // off through the whole overlap of a CA rotation: the way back, in words (the button is below)
                    Text(stringResource(R.string.ca_new_perhaps))
                }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (Lock.Password in state.locks) {
                    KeepOutOfScreenshots()
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.kiwi_password)) },
                        // the control page has a password of its own: told apart where one is asked for
                        supportingText = { Text(stringResource(R.string.kiwi_password_what)) },
                        enabled = !state.busy,
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = {
                            if (!state.busy && password.isNotEmpty()) { onUnlock(Lock.Password, password, false); password = "" }
                        }),
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (Lock.Password in state.locks) {
                        Button(onClick = { onUnlock(Lock.Password, password, false); password = "" }, enabled = !state.busy && password.isNotEmpty()) {
                            Text(stringResource(R.string.unlock))
                        }
                    }
                    // the first way that asks nothing typed is the main button
                    listOf(Lock.Biometric, Lock.ScreenLock).filter { it in state.locks }.forEachIndexed { i, lock ->
                        if (i == 0 && Lock.Password !in state.locks) {
                            Button(onClick = { onUnlock(lock, null, false) }, enabled = !state.busy) { Text(stringResource(lock.label())) }
                        } else {
                            OutlinedButton(onClick = { onUnlock(lock, null, false) }, enabled = !state.busy) { Text(stringResource(lock.label())) }
                        }
                    }
                }
            }
        }
        // the VPN is what leads to the control node: it is reached with Kiwi locked
        VpnCard(onVpn, vpnOn)
        OutlinedButton(onClick = { forgetting = true }, enabled = !state.busy) {
            Text(stringResource(R.string.join_again))
        }
        OutlinedButton(onClick = onPage, enabled = !state.busy) { Text("Open control page") }
    }
    if (forgetting) {
        AlertDialog(
            onDismissRequest = { forgetting = false },
            title = { Text(stringResource(R.string.forget_title)) },
            text = { Text(stringResource(R.string.forget_what, state.membership.name)) },
            confirmButton = {
                androidx.compose.material3.Button(colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.error, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onError), onClick = { forgetting = false; onForget() }) { Text(stringResource(R.string.forget)) }
            },
            dismissButton = {
                androidx.compose.material3.OutlinedButton(onClick = { forgetting = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** A new password, typed twice. The second field shows once the first has something in it. */
@Composable
fun PasswordFields(
    password: String,
    onPassword: (String) -> Unit,
    again: String,
    onAgain: (String) -> Unit,
    @StringRes label: Int,
    enabled: Boolean,
) {
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)
    // (an empty one is no secret: the join screen offers it to everybody)
    if (password.isNotEmpty()) KeepOutOfScreenshots()
    OutlinedTextField(
        value = password,
        onValueChange = onPassword,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        supportingText = { Text(stringResource(R.string.problem_weak_password)) },
        isError = password.isNotEmpty() && password.length < MIN_PASSWORD,
        enabled = enabled,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = keyboard,
    )
    if (password.isNotEmpty()) {
        OutlinedTextField(
            value = again,
            onValueChange = onAgain,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.password_again)) },
            isError = again.isNotEmpty() && again != password,
            enabled = enabled,
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = keyboard,
        )
    }
}

@Composable
internal fun Page(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            content()
        }
    }
}

/** A problem in the owner's words and, for the problems of the connection, what the system said. */
@Composable
fun Trouble(problem: Problem?, detail: String?, modifier: Modifier = Modifier) {
    if (problem == null) return
    // the line under the header bar says it, for every screen at once
    if (LocalSilent.current && problem.silence() != null) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Kiwi's own VPN: it knows whether it is on, so it says so instead of asking, and spares the system's words
        val vpn = LocalVpnSeen.current?.takeIf { it.has }
        val silent = vpn?.let { problem.silence() }
        if (vpn != null && silent != null) {
            Text(stringResource(silent) + " " + stringResource(if (vpn.on) R.string.vpn_is_on else R.string.vpn_is_off), color = MaterialTheme.colorScheme.error)
        } else {
            // the lock put away by its owner is nothing that went wrong
            Text(stringResource(problem.text()), color = if (problem == Problem.Locked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
        }
        // a wrong password is said in full above: what the cipher threw says nothing more
        if (detail != null && silent == null && problem != Problem.WrongPassword) Detail(problem, detail)
        if (problem.mayBeTheClock()) PhoneClockNote()
    }
}
