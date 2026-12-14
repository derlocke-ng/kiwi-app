package io.github.derlocke_ng.kiwi.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.Linked
import io.github.derlocke_ng.kiwi.core.Problem
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone

/**
 * Link another network (kiwi-server 583): this network's link file shared with its owner, and
 * theirs taken here (a file, or the text pasted). A link file is too long for a QR code.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkNetworkScreen(
    busy: Boolean,
    linked: Linked?,
    already: String?,
    problem: Pair<Problem, String?>?,
    shared: String? = null,
    onShared: () -> Unit = {},
    onShare: () -> Unit,
    onTake: (card: String, again: Boolean) -> Unit,
    /** What this network signed for the other's machines, sent back to its admin by the share sheet. */
    onShareSigned: (file: String, text: String) -> Unit = { _, _ -> },
    /** Apply the masters that wait for it after the link: the job followed. */
    onApply: (hosts: List<String>) -> Unit = {},
) {
    var card by rememberSaveable { mutableStateOf("") }
    // the link file the "linked already" answer was about: "again" is offered for that one only
    var refused by rememberSaveable { mutableStateOf<String?>(null) }
    // a link file shared into Kiwi: filled in
    androidx.compose.runtime.LaunchedEffect(shared) {
        if (shared != null) {
            card = shared
            onShared()
        }
    }
    val context = LocalContext.current
    val open = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            // a link file is a few KB of text: more is no link file
            card = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readNBytesCompat(64 * 1024).decodeToString() } }.getOrNull().orEmpty()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title(stringResource(R.string.link_title))
        Text(stringResource(R.string.link_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.link_mine), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
        Text(stringResource(R.string.link_mine_what))
        OutlinedButton(onClick = onShare, enabled = !busy) { Text(stringResource(R.string.link_share)) }
        Text(stringResource(R.string.link_theirs), style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
        Text(stringResource(R.string.link_theirs_what))
        OutlinedButton(onClick = { open.launch("*/*") }, enabled = !busy) { Text(stringResource(R.string.link_open_file)) }
        OutlinedTextField(
            value = card,
            onValueChange = { card = it },
            modifier = Modifier.fillMaxWidth().height(160.dp),
            label = { Text(stringResource(R.string.link_file)) },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        problem?.let { (p, d) -> Trouble(p, d) }
        linked?.let { l ->
            Text(stringResource(if (l.again) R.string.link_done_again else R.string.link_done, l.network), color = State.Ok.tone().color)
            // its CA, as the page says it: its mark to compare with the other network's, or why it is not taken
            when {
                l.caMark.isNotEmpty() -> Text(stringResource(R.string.linked_ca, l.caMark, l.caWhy), style = MaterialTheme.typography.bodySmall)
                l.caWhy.isNotEmpty() -> Text(stringResource(R.string.linked_ca_not, l.caWhy), style = MaterialTheme.typography.bodySmall)
            }
            l.said.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            // the link comes in with an Apply of these masters
            if (l.apply.isNotEmpty()) {
                Button(onClick = { onApply(l.apply) }) { Text(stringResource(R.string.link_apply, l.apply.joinToString(", "))) }
            }
            // both networks share a domain: the certificates signed here go back to the other's admin
            l.signed?.let { b ->
                Text(stringResource(R.string.link_signed, b.file), fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Button(onClick = { onShareSigned(b.file, b.text) }) { Text(stringResource(R.string.link_signed_share)) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { refused = card; onTake(card, false) }, enabled = !busy && card.isNotBlank()) { Text(stringResource(R.string.link_take)) }
            // linked already: its new address, link key or CA taken only when asked, and only for the file that was refused
            if (already != null && card == refused) OutlinedButton(onClick = { onTake(card, true) }, enabled = !busy) { Text(stringResource(R.string.link_again, already)) }
        }
    }
}

/** Up to [max] bytes of a stream (InputStream.readNBytes is Android 13+). */
private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < max) {
        val n = read(buf, 0, minOf(buf.size, max - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
