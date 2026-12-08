package io.github.derlocke_ng.kiwi.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.AccountsView
import io.github.derlocke_ng.kiwi.core.Person
import io.github.derlocke_ng.kiwi.core.ShownOnce
import io.github.derlocke_ng.kiwi.core.isAccountName
import java.text.DateFormat
import java.util.Date

/** One of the Accounts page's buttons. */
sealed interface AccountOp {
    data class Accept(val hint: String, val jabber: Boolean = false) : AccountOp
    data class Deny(val hint: String, val jabber: Boolean = false) : AccountOp
    data class Withdraw(val hint: String, val jabber: Boolean = false) : AccountOp
    data class Invite(val note: String, val uses: Int, val days: Int, val jabber: Boolean = false) : AccountOp
    data class Create(val name: String) : AccountOp
    data class Link(val name: String) : AccountOp
    data class Delete(val name: String) : AccountOp
    data class Member(val group: String, val name: String, val on: Boolean) : AccountOp
}

/** The network's accounts: who waits, the people, the invite codes; and a new account or code. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(accounts: Shown<AccountsView>, busy: Boolean, onRead: () -> Unit, onDo: (AccountOp) -> Unit, onErase: (String) -> Unit = {}) {
    LaunchedEffect(Unit) { onRead() }
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    val seen = accounts.value
    seen?.people?.firstOrNull { it.name == person }?.let { p -> PersonDialog(p, onDo, { person = null; onErase(p.name) }) { person = null } }
    PullToRefreshBox(isRefreshing = accounts.loading, onRefresh = onRead, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) { Title(stringResource(R.string.accounts)) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            Trouble(accounts.problem, accounts.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            // read for the first time: the big indicator, as F-Droid shows it
            if (accounts.loading && accounts.value == null) {
                BigLoading(Modifier.height(320.dp))
                return@Column
            }
            if (seen == null) return@Column
            seen.error?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.error) }
            if (!seen.available) {
                Text(stringResource(R.string.accounts_none), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }

            if (seen.waiting.isNotEmpty()) {
                Heading(R.string.accounts_waiting)
                Waiting(seen.waiting, busy, jabber = false, onDo)
            }

            Heading(R.string.accounts_people)
            if (seen.people.isEmpty()) Text(stringResource(R.string.nothing_yet), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            seen.people.forEach { p ->
                val groups = listOfNotNull(
                    stringResource(R.string.group_admins).takeIf { p.admin },
                    stringResource(R.string.group_computers).takeIf { p.computers },
                    stringResource(R.string.group_games).takeIf { p.games },
                    stringResource(R.string.group_jabber).takeIf { p.jabber },
                )
                ListItem(
                    headlineContent = { Text(if (p.display != p.name) "${p.display} (${p.name})" else p.name) },
                    supportingContent = if (groups.isEmpty()) null else ({ Text(groups.joinToString(" · ")) }),
                    modifier = Modifier.clickable(enabled = !busy) { person = p.name },
                )
            }
            var name by rememberSaveable { mutableStateOf("") }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.lowercase() },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.accounts_new)) },
                    isError = name.isNotEmpty() && !isAccountName(name),
                    enabled = !busy,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                )
                OutlinedButton(onClick = { onDo(AccountOp.Create(name)); name = "" }, enabled = !busy && isAccountName(name)) { Text(stringResource(R.string.make)) }
            }

            Heading(R.string.accounts_codes)
            Codes(seen.invites, busy, jabber = false, onDo)

            // Jabber's own sign-up, where the network has one
            seen.jabber?.let { jabber ->
                Heading(R.string.jabber)
                Text(stringResource(R.string.jabber_what), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                if (jabber.waiting.isEmpty()) {
                    Text(stringResource(R.string.jabber_nobody), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Waiting(jabber.waiting, busy, jabber = true, onDo)
                }
                Codes(jabber.invites, busy, jabber = true, onDo)
            }
        }
    }
}

/** Who asked for an account and waits: Accept or Deny. */
@Composable
private fun Waiting(waiting: List<io.github.derlocke_ng.kiwi.core.Request>, busy: Boolean, jabber: Boolean, onDo: (AccountOp) -> Unit) {
    waiting.forEach { r ->
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(r.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                if (r.why.isNotEmpty()) Text(r.why)
                r.at?.let { Text(dateOf(it), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onDo(AccountOp.Accept(r.hint, jabber)) }, enabled = !busy) { Text(stringResource(R.string.accept)) }
                    OutlinedButton(onClick = { onDo(AccountOp.Deny(r.hint, jabber)) }, enabled = !busy) { Text(stringResource(R.string.deny)) }
                }
            }
        }
    }
}

/** The invite codes still good, with Withdraw; and a new one. */
@Composable
private fun Codes(invites: List<io.github.derlocke_ng.kiwi.core.InviteCode>, busy: Boolean, jabber: Boolean, onDo: (AccountOp) -> Unit) {
    val live = invites.filter { it.live }
    if (live.isEmpty()) Text(stringResource(R.string.accounts_no_codes), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    live.forEach { i ->
        ListItem(
            headlineContent = { Text("…${i.hint}" + if (i.note.isNotEmpty()) " · ${i.note}" else "") },
            supportingContent = {
                Text(listOfNotNull(stringResource(R.string.used_of, i.used, i.uses), i.until?.let { stringResource(R.string.good_until, dateOf(it)) }).joinToString(" · "))
            },
            trailingContent = { OutlinedButton(onClick = { onDo(AccountOp.Withdraw(i.hint, jabber)) }, enabled = !busy) { Text(stringResource(R.string.withdraw)) } },
        )
    }
    var note by rememberSaveable(jabber) { mutableStateOf("") }
    var uses by rememberSaveable(jabber) { mutableStateOf("1") }
    var days by rememberSaveable(jabber) { mutableStateOf("14") }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(note, { note = it.take(80) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.code_for)) }, enabled = !busy, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val number = KeyboardOptions(keyboardType = KeyboardType.Number)
            OutlinedTextField(uses, { uses = it.filter(Char::isDigit).take(2) }, Modifier.width(110.dp), label = { Text(stringResource(R.string.code_uses)) }, enabled = !busy, singleLine = true, keyboardOptions = number)
            OutlinedTextField(days, { days = it.filter(Char::isDigit).take(2) }, Modifier.width(110.dp), label = { Text(stringResource(R.string.code_days)) }, enabled = !busy, singleLine = true, keyboardOptions = number)
        }
        val u = uses.toIntOrNull()
        val d = days.toIntOrNull()
        Button(
            onClick = { onDo(AccountOp.Invite(note.trim(), u!!, d!!, jabber)); note = "" },
            enabled = !busy && u != null && u in 1..50 && d != null && d in 1..90,
        ) {
            Text(stringResource(if (jabber) R.string.jabber_code_new else R.string.code_new))
        }
    }
}

/** What can be done for one person: a new password link, the groups, delete. */
@Composable
private fun PersonDialog(p: Person, onDo: (AccountOp) -> Unit, onErase: () -> Unit, onClose: () -> Unit) {
    var deleting by rememberSaveable(p.name) { mutableStateOf(false) }
    if (deleting) {
        ConfirmAction(R.string.confirm_delete_account, p.name, onYes = { deleting = false; onClose(); onDo(AccountOp.Delete(p.name)) }, onNo = { deleting = false })
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(p.display) },
        text = {
            Column {
                @Composable
                fun Choice(text: String, op: () -> Unit) = TextButton(onClick = { onClose(); op() }) { Text(text) }
                Choice(stringResource(R.string.account_link)) { onDo(AccountOp.Link(p.name)) }
                Choice(stringResource(if (p.admin) R.string.admin_off else R.string.admin_on)) { onDo(AccountOp.Member("admins", p.name, !p.admin)) }
                Choice(stringResource(if (p.computers) R.string.computers_off else R.string.computers_on)) { onDo(AccountOp.Member("computers", p.name, !p.computers)) }
                TextButton(onClick = onErase) { Text(stringResource(R.string.account_erase), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { deleting = true }) { Text(stringResource(R.string.account_delete), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

/**
 * What the control node shows this once (a code, a link): with Copy, kept out of screenshots
 * and of the keyboard's clipboard preview, and gone when closed.
 */
@Composable
fun ShownOnceDialog(shown: ShownOnce, onClose: () -> Unit, asCode: Boolean = false) {
    val context = LocalContext.current
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(shown.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (shown.text.isNotEmpty()) Text(shown.text)
                if (asCode) {
                    val code = androidx.compose.runtime.remember(shown.value) { qrOf(shown.value) }
                    if (code != null) {
                        androidx.compose.foundation.Image(
                            bitmap = code,
                            contentDescription = null,
                            filterQuality = androidx.compose.ui.graphics.FilterQuality.None,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(androidx.compose.ui.graphics.Color.White).padding(8.dp),
                        )
                    }
                }
                SelectionContainer { Text(shown.value, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge) }
                if (shown.note.isNotEmpty()) Text(shown.note, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val clip = ClipData.newPlainText(shown.title, shown.value)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                }
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
            }) {
                Text(stringResource(R.string.copy))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } },
    )
}

private fun dateOf(seconds: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(seconds * 1000))
