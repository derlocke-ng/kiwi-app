package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.unit.dp

/** Drawings for the lock (29 Dec 2026, after the owner's answers; Molly is the model): nothing of it is in Kiwi, and this branch is never merged. */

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
            if (what.isNotEmpty()) DQuiet(what)
        }
        end()
    }
}

@Composable
private fun DBox(content: @Composable () -> Unit) =
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(20.dp)) { Column { content() } }

@Composable
private fun DWhich(own: Boolean) = DBox {
    DChoice("Kiwi's password", "Encrypts what Kiwi keeps on this phone", own)
    HorizontalDivider()
    DChoice("Android's protection", "Opens with the phone's screen lock", !own)
}

/** 1: while joining. The person chooses; nothing is chosen for them. */
@Composable
internal fun DesignSetUp() = Column(Modifier.padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text("Protect Kiwi", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.headlineLarge)
    DQuiet("Added to papaya.home. What opens Kiwi on this phone?", Modifier.padding(horizontal = 20.dp))
    DWhich(true)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField("••••••", {}, Modifier.fillMaxWidth(), label = { Text("Password or PIN") }, supportingText = { Text("At least 6 characters or digits") }, singleLine = true)
        OutlinedTextField("••••••", {}, Modifier.fillMaxWidth(), label = { Text("Type it again") }, singleLine = true)
    }
    DBox { DLine("Fingerprint or face", "After a restart: password or PIN") { Switch(false, {}) } }
    DQuiet("Forgotten? Log in once more. Nothing in your network is lost.", Modifier.padding(horizontal = 20.dp))
    Button({}, Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 52.dp)) { Text("Done") }
}

/** The head of the control page's own lock and login: its picture, its word, who is meant. */
@Composable
private fun DWho(icon: ImageVector, title: String, line: String, name: String) =
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, Modifier.size(44.dp))
        Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineMedium)
        Text(
            buildAnnotatedString {
                append(line)
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)) { append(name) }
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

@Composable
private fun DLocked(name: String, why: String, finger: Boolean, typed: String) = Column(Modifier.padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    DWho(Icons.Filled.Lock, "Locked", "papaya.home · Logged in as ", name)
    DBox {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (why.isNotEmpty()) DQuiet(why)
            OutlinedTextField(typed, {}, Modifier.fillMaxWidth(), label = { Text("Password or PIN") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({}, Modifier.weight(1f), enabled = typed.isNotEmpty()) { Text("Unlock") }
                if (finger) OutlinedButton({}, Modifier.weight(1f)) { Text("Fingerprint") }
            }
        }
    }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // what Kiwi keeps opens with its password alone: the account logs this phone in anew, then a new password or PIN is set
        OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Unlock with account") }
        OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Switch user") }
    }
    DBox { DLine("VPN", "On, through sorbet. Unlock for VPN settings.") { Switch(true, {}) } }
}

/** 2: locked: whose it is, the PIN or the fingerprint as the quick way, the account as on the page; the VPN on and off, no more of it. */
@Composable
internal fun DesignLocked() = DLocked("mira", "", true, "••••••")

/** 3: after a restart: what Kiwi keeps opens with its own password only, no fingerprint and no account can. */
@Composable
internal fun DesignRestarted() = DLocked("mira", "The phone was restarted: no fingerprint this time.", false, "")

@Composable
private fun DFold(title: String) = DBox { DLine(title, "") { Icon(Icons.Filled.KeyboardArrowDown, null) } }

@Composable
private fun DLogIn(under: String) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    DWho(Icons.Filled.Person, "Log in", "Kiwi · papaya.home", "")
    Button({}, Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 52.dp)) { Text("Log in with account") }
    DFold(under)
}

/** 7: after Switch user, the page's login: nobody is listed, and the network password only where it would be taken. */
@Composable
internal fun DesignLogIn() = Column(Modifier.padding(bottom = 20.dp)) {
    DHead("As usual")
    DLogIn("Network password")
    DHead("With Emergency only on")
    DLogIn("Trouble logging in?")
    DHead("At the foot, after Switch user")
    Column(Modifier.padding(horizontal = 16.dp)) { DWide("Back to mira") }
}

/** 8: an emergency login belongs to a person: asked after the password, confirmed later by that person. */
@Composable
internal fun DesignEmergency() = Column(Modifier.padding(bottom = 20.dp)) {
    DHead("After the network password")
    DBox {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Who are you?", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField("mira", {}, Modifier.fillMaxWidth(), label = { Text("Your name") }, singleLine = true)
            Button({}, Modifier.fillMaxWidth()) { Text("Log in") }
        }
    }
    DHead("Later, on mira's phone")
    DBox {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Emergency login", style = MaterialTheme.typography.headlineSmall)
            DQuiet("As mira, today at 00:40, from 10.9.3.4. The accounts were down.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({}, Modifier.weight(1f)) { Text("That was me") }
                OutlinedButton({}, Modifier.weight(1f)) { Text("That was not me") }
            }
        }
    }
}

@Composable
private fun DPage(title: String, line: String, content: @Composable () -> Unit) = Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(title, style = MaterialTheme.typography.headlineMedium)
    DQuiet(line)
    content()
}

@Composable
private fun DWide(text: String, main: Boolean = false) =
    if (main) Button({}, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(text) } else OutlinedButton({}, Modifier.fillMaxWidth()) { Text(text) }

/** 9: joining is logging in; the login itself is in a browser tab. */
@Composable
internal fun DesignJoinByLogin() = Column(Modifier.padding(bottom = 12.dp)) {
    DHead("First")
    DPage("Add this phone", "papaya.home answers. Log in, and this phone manages it with you.") {
        OutlinedTextField("mira's phone", {}, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
        // the page it opens has the account first and the network password folded under it, as every login
        DWide("Log in", true)
        DWide("Scan invite QR code")
    }
    DHead("While the login page is open")
    DPage("Finish logging in", "Check that the page shows this code. Kiwi goes on by itself.") {
        DBox { DLine("Z57F-NARR-GFIG-QW7R", "This phone's code") {} }
        DWide("Open again")
        DWide("Cancel")
    }
}

/** 10: after the login (the owner, 29 Dec 2026): with 2FA it is enough (picture 1 comes at once); without, another device or person says yes; the
 * network password counts as that yes only for an admin, and only where nobody else could give it. No other person is named
 * to somebody who is not in yet. */
@Composable
internal fun DesignAfterLogin() = Column(Modifier.padding(bottom = 12.dp)) {
    DHead("Without 2FA")
    DPage("Waits for a yes", "Compare the code on the device that says yes:") {
        DBox {
            DLine("Z57F-NARR-GFIG-QW7R", "This phone's code") {}
            HorizontalDivider()
            DLine("Who can say yes", "mira's laptop, or another admin") {}
        }
        DWide("Cancel")
    }
    DHead("Without 2FA, the only admin")
    DPage("One more proof", "No other device can say yes, so the network password does.") {
        OutlinedTextField("••••••••••••", {}, Modifier.fillMaxWidth(), label = { Text("Network password") }, singleLine = true)
        DWide("Add this phone", true)
    }
    DHead("Without 2FA, no admin, nobody can say yes")
    DPage("Ask an admin", "An admin has to add this phone, or say yes to it.") { DWide("Cancel") }
}

/** 11: what is asked before something that cannot be taken back, or that cuts the phone off. */
@Composable
internal fun DesignAsks() = Column(Modifier.padding(bottom = 20.dp)) {
    DHead("Unlock with account")
    DAsk("Log in again?", listOf("Then you set a new password or PIN. The VPN stays on."), "Log in")
    DHead("VPN off, where the phone blocks the rest")
    DAsk("Turn VPN off?", listOf("This phone allows no connection without a VPN. You will have no Internet."), "Turn off")
    DHead("That was not me")
    DAsk("Remove the new phone?", listOf("It can no longer open the network. If it was you, log in again there."), "Remove")
}

/** 13: a phone without a screen lock cannot protect anything for Kiwi. */
@Composable
internal fun DesignNoScreenLock() = Column(Modifier.padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text("Protect Kiwi", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.headlineLarge)
    DBox {
        DChoice("Kiwi's password", "Encrypts what Kiwi keeps on this phone", false)
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 10.dp, bottom = 14.dp), verticalAlignment = Alignment.Top) {
            RadioButton(false, {}, enabled = false)
            Column(Modifier.weight(1f).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Android's protection", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                DQuiet("This phone has no screen lock yet.")
                OutlinedButton({}) { Text("Set screen lock") }
            }
        }
    }
}

/** 14: the lock screen's other faces. */
@Composable
internal fun DesignLockedOther() = Column(Modifier.padding(bottom = 20.dp)) {
    DHead("With Android's protection")
    DBox { Column(Modifier.padding(16.dp)) { DWide("Unlock", true) } }
    DHead("Wrong password or PIN")
    DBox {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField("••••••", {}, Modifier.fillMaxWidth(), label = { Text("Password or PIN") }, supportingText = { Text("Wrong. 2 more tries, then a short wait.") }, isError = true, singleLine = true)
            DWide("Unlock", true)
        }
    }
    DHead("After five wrong ones")
    DBox {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField("", {}, Modifier.fillMaxWidth(), label = { Text("Password or PIN") }, supportingText = { Text("Try again in 30 seconds. Nothing is erased.") }, enabled = false, singleLine = true)
            Button({}, Modifier.fillMaxWidth(), enabled = false) { Text("Unlock") }
        }
    }
    DHead("After a new fingerprint on the phone")
    DBox { DLine("Fingerprints changed", "Type your password or PIN once, then they work again.") {} }
}

/** 12: what the person's other devices and the other admins see at once. */
@Composable
internal fun DesignTold() = Column(Modifier.padding(bottom = 12.dp)) {
    DHead("On every other device, at once")
    DBox {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("New phone for mira", style = MaterialTheme.typography.headlineSmall)
            DQuiet("Pixel, today at 00:52, from 10.9.3.4")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({}, Modifier.weight(1f)) { Text("That was me") }
                OutlinedButton({}, Modifier.weight(1f)) { Text("That was not me") }
            }
            DWide("Later")
        }
    }
    DHead("After it was removed")
    DBox {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Phone removed", style = MaterialTheme.typography.headlineSmall)
            DQuiet("It may have read secrets. Change mira's password, then rotate the keys.")
            Button({}, Modifier.fillMaxWidth()) { Text("Rotate keys") }
        }
    }
}

/** 4: App lock, in More. */
@Composable
internal fun DesignAppLock() = Column(Modifier.padding(bottom = 20.dp)) {
    DHead("What opens Kiwi")
    DWhich(true)
    DHead("With Kiwi's password")
    DBox {
        DLine("Fingerprint or face", "After a restart: password or PIN") { Switch(true, {}) }
        HorizontalDivider()
        DLine("Password or PIN", "Last changed on 29 December") { OutlinedButton({}) { Text("Change…") } }
    }
    DHead("Locking")
    DBox { DLine("Auto-lock", "5 minutes after leaving Kiwi") { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) } }
    OutlinedButton({}, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)) { Text("Lock now") }
}

@Composable
private fun DAsk(title: String, says: List<String>, yes: String) = Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(28.dp)) {
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        says.forEach { DQuiet(it) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            OutlinedButton({}) { Text("Cancel") }
            Button({}) { Text(yes) }
        }
    }
}

/** 5: what a change does with what Kiwi keeps: each way's question. */
@Composable
internal fun DesignChange() = Column(Modifier.padding(bottom = 20.dp)) {
    DHead("From Kiwi's password")
    DAsk("Use Android's protection?", listOf("Everything Kiwi keeps stays, encrypted with a key of the phone.", "Whoever unlocks the phone opens Kiwi. Without a screen lock, you log in again."), "Change")
    DHead("From Android's protection")
    DAsk("Use Kiwi's password?", listOf("Everything Kiwi keeps stays, encrypted with your password too.", "Forgotten? Log in once more. Nothing in your network is lost."), "Set password")
}

/** 6: when Kiwi locks by itself; "At once" says what it means. */
@Composable
internal fun DesignAutoLock() = Column(Modifier.padding(bottom = 20.dp)) {
    Text("Auto-lock", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
    DBox {
        val times = listOf("At once" to "The screen locks or Kiwi is closed", "1 minute" to "", "5 minutes" to "", "15 minutes" to "", "1 hour" to "", "Custom" to "45 minutes", "Never" to "Until Kiwi is closed or the phone restarts")
        for ((i, t) in times.withIndex()) {
            if (i > 0) HorizontalDivider()
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(t.first == "Custom", {})
                Column(Modifier.weight(1f)) {
                    Text(t.first, fontWeight = FontWeight.SemiBold)
                    if (t.second.isNotEmpty()) DQuiet(t.second)
                }
                if (t.first == "Custom") Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
        }
    }
    DQuiet("Counted from when you leave Kiwi", Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
}
