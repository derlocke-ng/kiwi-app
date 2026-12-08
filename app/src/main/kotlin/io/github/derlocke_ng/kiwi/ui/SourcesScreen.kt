package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.SourcesView

/** What a module source's button asks for. */
sealed interface SourceOp {
    data class Add(val url: String, val name: String, val ref: String) : SourceOp
    data class Update(val name: String, val ref: String) : SourceOp
    data class Remove(val name: String) : SourceOp
}

/** Where the fleet's modules come from: each source at its version, with Update and Remove; a new one added. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SourcesScreen(sources: Shown<SourcesView>, busy: Boolean, said: String?, onRead: (check: Boolean) -> Unit, onDo: (SourceOp) -> Unit) {
    LaunchedEffect(Unit) { onRead(false) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    removing?.let { name -> ConfirmAction(R.string.confirm_remove_source, name, onYes = { removing = null; onDo(SourceOp.Remove(name)) }, onNo = { removing = null }) }
    PullToRefreshBox(isRefreshing = sources.loading, onRefresh = { onRead(false) }, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Title(stringResource(R.string.sources))
                Text(stringResource(R.string.sources_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (busy || sources.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
            Trouble(sources.problem, sources.detail, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            said?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            val seen = sources.value ?: return@Column
            seen.sources.forEach { s ->
                val news = seen.news[s.name]
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(s.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                        Text(s.url, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.source_at, s.tag.ifEmpty { s.ref.ifEmpty { s.commit.take(7) } }))
                        if (s.modules.isNotEmpty()) {
                            Text(s.modules.joinToString(", "), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        when {
                            news?.error != null -> Text(stringResource(R.string.source_no_answer, news.error.orEmpty()), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            news != null && news.tag.isNotEmpty() && news.tag != s.tag -> Text(stringResource(R.string.source_newer, news.tag), color = MaterialTheme.colorScheme.primary)
                            news != null -> Text(stringResource(R.string.source_newest), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val newer = news?.tag?.takeIf { it.isNotEmpty() && it != s.tag }
                            if (newer != null) {
                                Button(onClick = { onDo(SourceOp.Update(s.name, newer)) }, enabled = !busy) { Text(stringResource(R.string.source_update_to, newer)) }
                            } else {
                                OutlinedButton(onClick = { onDo(SourceOp.Update(s.name, "")) }, enabled = !busy) { Text(stringResource(R.string.source_update)) }
                            }
                            OutlinedButton(onClick = { removing = s.name }, enabled = !busy) { Text(stringResource(R.string.remove)) }
                        }
                    }
                }
            }
            OutlinedButton(onClick = { onRead(true) }, enabled = !busy && !sources.loading, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(R.string.source_check))
            }

            Heading(R.string.source_add)
            var url by rememberSaveable { mutableStateOf("") }
            var ref by rememberSaveable { mutableStateOf("") }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    url, { url = it.trim() }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.source_url)) }, enabled = !busy, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(ref, { ref = it.trim() }, Modifier.weight(1f), label = { Text(stringResource(R.string.source_ref)) }, enabled = !busy, singleLine = true)
                }
                Button(onClick = { onDo(SourceOp.Add(url, "", ref)); url = ""; ref = "" }, enabled = !busy && url.startsWith("https://") && url.length > 12) {
                    Text(stringResource(R.string.source_add_it))
                }
            }
        }
    }
}
