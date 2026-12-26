package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R

/** What Kiwi Server does on a computer and Kiwi does not (the network's copy on that computer): said, never hidden. */
internal val ON_A_COMPUTER = listOf(
    R.string.pc_delete to R.string.pc_delete_what,
    R.string.pc_control_setup to R.string.pc_control_setup_what,
    R.string.pc_folder to R.string.pc_folder_what,
    R.string.pc_compare to R.string.pc_compare_what,
    R.string.pc_restore to R.string.pc_restore_what,
    R.string.pc_render to R.string.pc_render_what,
    R.string.pc_media to R.string.pc_media_what,
)

internal const val KIWI_SERVER_SOURCE = "https://github.com/${io.github.derlocke_ng.kiwi.BuildConfig.KIWI_ORG}/kiwi-server"

@Composable
internal fun OnAComputerScreen(onLink: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Title(stringResource(R.string.on_a_computer))
            Text(stringResource(R.string.on_a_computer_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ON_A_COMPUTER.forEach { (name, what) ->
            ListItem(headlineContent = { Text(stringResource(name)) }, supportingContent = { Text(stringResource(what)) })
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.kiwi_server)) },
            supportingContent = { Text(stringResource(R.string.kiwi_server_get)) },
            trailingContent = { Icon(AreaIcons["out"], contentDescription = null) },
            modifier = Modifier.clickable { onLink(KIWI_SERVER_SOURCE) },
        )
    }
}
