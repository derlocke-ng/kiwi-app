package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Drawings (27 Dec 2026): a lost network back from a machine or an offsite server, and the recovery key without typing it.
 * Nothing of it is in Kiwi, and this branch is never merged. The keys and addresses are made up. */

@Composable
private fun RQuiet(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun RTitle(text: String, line: String, more: String = "") = Column {
    Text(text, style = MaterialTheme.typography.headlineMedium)
    Row(verticalAlignment = Alignment.CenterVertically) { RQuiet(line); InfoMark(more) }
}

@Composable
private fun RPage(content: @Composable () -> Unit) = Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }

@Composable
private fun RWay(title: String, what: String) = Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); RQuiet(what) }
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
}

@Composable
private fun RField(value: String, label: String, under: String = "", secret: Boolean = false) = OutlinedTextField(
    value, {}, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
    supportingText = if (under.isEmpty()) null else ({ Text(under) }),
    visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
)

/** The recovery key's field: scanned, or typed. */
@Composable
private fun RKey(have: Boolean) = Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
    Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Recovery key", fontWeight = FontWeight.SemiBold)
            RQuiet(if (have) "Scanned · ends with 7QF2" else "Its printed code, or typed")
        }
        if (have) OutlinedButton({}) { Text("Change") } else { OutlinedButton({}) { Text("Type") }; Button({}) { Text("Scan") } }
    }
}

@Composable
internal fun RestoreWhere() = RPage {
    RTitle("Restore network", "Where is its network backup?", "This machine becomes the control node of your lost network. Its other machines stay as they are.")
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        RWay("Another machine", "One of its machines still runs")
        HorizontalDivider()
        RWay("Offsite server", "Every machine is gone")
        HorizontalDivider()
        RWay("A file", "On this phone or a USB drive")
    }
    RQuiet("Each way needs the recovery key.")
}

@Composable
internal fun RestoreMachine() = RPage {
    LinearProgressIndicator(progress = { 0.5f }, modifier = Modifier.fillMaxWidth())
    RTitle("Another machine", "It keeps the newest network backup", "The first machine fetches the backup from it over SSH. Nothing goes through this phone but what you type here.")
    RField("K7QM-2XRD", "Setup code", "On the first machine's screen")
    RField("203.0.113.40", "Machine's address", "A rented server, for example")
    RKey(true)
    RField("password-as-dots", "Network password", "As it was last; it stays", secret = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton({}) { Text("Back") }; Button({}) { Text("Next") } }
}

@Composable
internal fun RestoreOffsite() = RPage {
    LinearProgressIndicator(progress = { 0.5f }, modifier = Modifier.fillMaxWidth())
    RTitle("Offsite server", "Its login and the recovery key", "One alone opens nothing. The password goes to that server only.")
    RField("K7QM-2XRD", "Setup code")
    RField("sftp://backup.example.org/kiwi", "Offsite URL", "As in the backup server's settings")
    RField("papaya", "User name")
    RField("password-as-dots", "Password", secret = true)
    RKey(false)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton({}) { Text("Back") }; Button({}, enabled = false) { Text("Next") } }
}

@Composable
internal fun RestoreHostKey() = RPage {
    RTitle("Same server?", "Compare with your provider's page", "Its password is sent only after your yes.")
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("backup.example.org", fontWeight = FontWeight.SemiBold)
            RQuiet("ED25519 host key")
            Text("SHA256:q3Zb 9mXe T1vL 0aRk Yc7N uW5d Hs2P f8Gj", fontFamily = FontFamily.Monospace)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton({}) { Text("No") }; Button({}) { Text("It is") } }
}

/** A made-up code: it holds nothing. */
@Composable
private fun RCode(side: Int) = Canvas(Modifier.size(side.dp).background(Color.White).padding(10.dp)) {
    val n = 33; val c = size.width / n; val r = java.util.Random(7)
    fun eye(x: Int, y: Int) { drawRect(Color.Black, Offset(x * c, y * c), Size(7 * c, 7 * c)); drawRect(Color.White, Offset((x + 1) * c, (y + 1) * c), Size(5 * c, 5 * c)); drawRect(Color.Black, Offset((x + 2) * c, (y + 2) * c), Size(3 * c, 3 * c)) }
    for (x in 0 until n) for (y in 0 until n) if (r.nextBoolean() && !(x < 8 && y < 8 || x > n - 9 && y < 8 || x < 8 && y > n - 9)) drawRect(Color.Black, Offset(x * c, y * c), Size(c + 0.5f, c + 0.5f))
    eye(0, 0); eye(n - 7, 0); eye(0, n - 7)
}

@Composable
internal fun KeyPrinted() = RPage {
    RTitle("Recovery key", "Shown once: keep it on paper", "Whoever has it can open your network's secrets, by the code as well as by the letters. Keep the paper as you would a passport.")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Box(Modifier.clip(RoundedCornerShape(12.dp))) { RCode(210) } }
    Text("AGE-SECRET-KEY-PQ-1 QX4M 7R2D 9KTA … 2SGF 7QF2", Modifier.fillMaxWidth(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
    Button({}, Modifier.fillMaxWidth()) { Text("Print…") }
    RField("2SGF7QF2", "Last 8 characters", "From your paper, as a check")
    OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Next") }
}

@Composable
internal fun KeyScan() = RPage {
    RTitle("Recovery key", "Hold its printed code into the frame")
    Box(Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF1E1E1E)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(230.dp).border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { RCode(170) }
    }
    OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Type it") }
}

@Composable
internal fun KeyTyped() = RPage {
    RTitle("Recovery key", "Letters and digits, no spaces needed", "Kiwi groups what you type by four and knows at the end whether every character is right.")
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("AGE-SECRET-KEY-PQ-1", fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("QX4M  7R2D  9KTA  L0VE\nZ8WP  3HNC  U6JY  2SGF\nT5▏", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleLarge)
            LinearProgressIndicator(progress = { 0.58f }, modifier = Modifier.fillMaxWidth())
            RQuiet("34 of 58")
        }
    }
    OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Scan instead") }
}
