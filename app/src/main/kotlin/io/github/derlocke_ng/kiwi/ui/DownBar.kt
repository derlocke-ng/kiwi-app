package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.Down
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone

/**
 * Under the header bar of every screen while a machine restarts as planned, or the control node says nothing:
 * what happens, and small who and when. Only here, for who has Kiwi open: a planned restart is no notification (the
 * owner, 19 Dec 2026). [seenAt]: what the screens show is from then.
 */
@Composable
internal fun DownBar(down: Down?, seenAt: String, open: Boolean = false, onUnlock: (() -> Unit)? = null) {
    var more by rememberSaveable(down?.name) { mutableStateOf(open) }
    // planned is fine: no colour that asks for a look (the owner, 19 Dec 2026); silence nobody planned has it
    val warn = State.Warn.tone().takeIf { down == null }
    val ink = warn?.onContainer ?: MaterialTheme.colorScheme.onSurface
    Surface(color = warn?.container ?: MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = ink) {
        Column(Modifier.fillMaxWidth().clickable { more = !more }.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = ink)
                Column(Modifier.weight(1f)) {
                    Text(
                        down?.let { stringResource(if (it.why == "poweroff") R.string.down_off else R.string.down_restarting, it.name) } ?: stringResource(R.string.away_title),
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (down != null) Text(stringResource(R.string.down_planned, down.by, down.time), style = MaterialTheme.typography.bodySmall)
                }
                Icon(if (more) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
            }
            if (more) {
                if (down?.unlock == true) Text(stringResource(R.string.down_will_wait), style = MaterialTheme.typography.bodyMedium)
                if (seenAt.isNotEmpty()) Text(stringResource(R.string.down_seen_at, seenAt), style = MaterialTheme.typography.bodyMedium)
                if (onUnlock != null) Button(onClick = onUnlock) { Text(stringResource(R.string.away_machines)) }
            }
        }
    }
}
