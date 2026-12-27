package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone

/** Drawings for the lock's design (27 Dec 2026): nothing of it is in Kiwi, and this branch is never merged. */

@Composable
private fun DHead(text: String) = Text(
    text, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall,
)

@Composable
private fun DQuiet(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun DChoice(title: String, what: String, on: Boolean, mark: String = "") {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = on, onClick = {})
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            DQuiet(what)
        }
        if (mark.isNotEmpty()) Text(mark, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun DLine(title: String, what: String, end: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            DQuiet(what)
        }
        end()
    }
}

@Composable
private fun DBox(content: @Composable () -> Unit) =
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(20.dp)) { Column { content() } }

/** 1: joining. Kiwi's own first; the phone's lock is one tap away. */
@Composable
internal fun DesignJoin() = Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text("Lock Kiwi", style = MaterialTheme.typography.headlineLarge)
    DQuiet("This phone will manage the network. Choose a password or PIN only for Kiwi, not the phone's.")
    OutlinedTextField("••••••••••", {}, Modifier.fillMaxWidth(), label = { Text("Kiwi's password or PIN") }, supportingText = { Text("8 characters, or 6 digits") }, singleLine = true)
    OutlinedTextField("••••••••••", {}, Modifier.fillMaxWidth(), label = { Text("Type it again") }, singleLine = true)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) { DLine("Open with fingerprint or face too", "Your password is asked for now and then") { Switch(true, {}) } }
    Button({}, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Join") }
    OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Use the phone's screen lock") }
}

/** 2: App lock, in More. One way to open Kiwi, not three switches of which any opens it. */
@Composable
internal fun DesignSettings() = Column(Modifier.padding(bottom = 20.dp)) {
    DHead("What opens Kiwi")
    DBox {
        DChoice("Kiwi's password or PIN", "Only for Kiwi. The phone's PIN does not open it.", true, "Advised")
        HorizontalDivider()
        DChoice("The phone's screen lock", "Whoever can unlock the phone can open Kiwi.", false)
        HorizontalDivider()
        DChoice("Both", "The phone's lock first, then Kiwi's.", false)
    }
    DHead("With Kiwi's password")
    DBox {
        DLine("Fingerprint or face", "Password after a restart, and once a week") { Switch(true, {}) }
        HorizontalDivider()
        DLine("Password", "Last changed on 27 December") { OutlinedButton({}) { Text("Change…") } }
    }
    DHead("Lock by itself")
    DBox {
        DLine("When Kiwi is out of sight", "After 5 minutes") { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
        HorizontalDivider()
        DLine("When the screen goes off", "At once") { Switch(false, {}) }
    }
}

/** 3: the time, off among its choices. */
@Composable
internal fun DesignTime() = Column(Modifier.padding(bottom = 20.dp)) {
    Text("Lock when out of sight", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
    DBox {
        for ((i, t) in listOf("At once", "After 1 minute", "After 5 minutes", "After 15 minutes", "After 1 hour", "Never by itself").withIndex()) {
            if (i > 0) HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(i == 2, {})
                Text(t)
            }
        }
    }
    DQuiet("Never: Kiwi locks only with Lock now, or when Android ends it. Its key is encrypted on the phone either way.", Modifier.padding(16.dp))
}

/** 4: the lock screen after wrong tries: a wait that is said, nothing erased, a way on. */
@Composable
internal fun DesignWait() = Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Text("Kiwi", style = MaterialTheme.typography.headlineLarge)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("control.papaya.home", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge)
            Text("Wrong 6 times. Try again in 48 seconds.", color = MaterialTheme.colorScheme.error)
            OutlinedTextField("", {}, Modifier.fillMaxWidth(), label = { Text("Kiwi's password or PIN") }, supportingText = { Text("Nothing is erased, however often it is wrong.") }, enabled = false, visualTransformation = PasswordVisualTransformation())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({}, enabled = false) { Text("Unlock Kiwi") }
                OutlinedButton({}) { Text("Fingerprint") }
            }
        }
    }
    OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Forgot it?") }
}

/** 5: forgotten: three ways back, the easiest first. */
@Composable
internal fun DesignForgot() = Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text("Forgot Kiwi's password", style = MaterialTheme.typography.headlineMedium)
    DQuiet("Your network is not touched. Only this phone has to join it again.")
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        DWay("1", "Another phone or PC manages it too", "Controllers, Add controller…, and scan its code")
        HorizontalDivider()
        DWay("2", "You know the network password", "Log in on the control page, then Add controller…")
        HorizontalDivider()
        DWay("3", "You have the recovery key", "Set a new network password with it first")
    }
    DQuiet("The phone's VPN stays on, so the control page opens from here.")
    Button({}, Modifier.fillMaxWidth()) { Text("Open control page") }
    OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Join as controller again") }
}

@Composable
private fun DWay(n: String, title: String, what: String) =
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Letter(n, State.Ok.tone(), 32.dp)
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            DQuiet(what)
        }
    }

/** 6: both locks: which comes now is said. */
@Composable
internal fun DesignBoth() = Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Text("Kiwi", style = MaterialTheme.typography.headlineLarge)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("control.papaya.home", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Lock, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Text("1 of 2: the phone's lock is open")
            }
            OutlinedTextField("••••••", {}, Modifier.fillMaxWidth(), label = { Text("2 of 2: Kiwi's password or PIN") }, singleLine = true)
            Button({}) { Text("Unlock Kiwi") }
        }
    }
}
