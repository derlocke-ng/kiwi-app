package io.github.derlocke_ng.kiwi.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R

/** Where the starter stick is published, and the app that writes it to a stick from a phone. */
const val STARTER_URL = "https://github.com/derlocke-ng/kiwi-server/releases/latest/download/kiwi-starter.iso"
const val ETCHDROID_URL = "https://f-droid.org/packages/eu.depau.etchdroid/"

/**
 * Start a network from the phone, as kiwi-server's starter does it (its docs/design/starter.md):
 * the stick, the first machine, its questions on its page, then this phone as controller.
 * The network runs on the machines; the phone leads.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartNetworkScreen(onOpen: (url: String) -> Unit, onJoin: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.new_title), style = MaterialTheme.typography.headlineLarge)
        Text(stringResource(R.string.new_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Step(R.string.new_stick, R.string.new_stick_what) {
            Button(onClick = { onOpen(STARTER_URL) }) { Text(stringResource(R.string.new_download)) }
            OutlinedButton(onClick = { onOpen(ETCHDROID_URL) }) { Text(stringResource(R.string.new_etchdroid)) }
        }
        Step(R.string.new_boot, R.string.new_boot_what)
        Step(R.string.new_page, R.string.new_page_what) {
            Button(onClick = { onOpen("https://kiwi.local/") }) { Text(stringResource(R.string.new_open)) }
        }
        Step(R.string.new_join, R.string.new_join_what) {
            Button(onClick = onJoin) { Text(stringResource(R.string.start_run)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Step(@StringRes title: Int, @StringRes what: Int, buttons: (@Composable () -> Unit)? = null) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(what))
            if (buttons != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
        }
    }
}
