package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.Login

/**
 * The logins on a machine's Services, where the page has them (its slot `logins`). Logins… leads here (`#logins`) and is the asking already:
 * they are fetched at once, each password still behind its Show. Gone when the page is left.
 */
@Composable
internal fun LoginsPart(machine: String, logins: Shown<List<Login>>?, onLogins: (show: Boolean) -> Unit) {
    val anchor = LocalAnchor.current
    LaunchedEffect(machine, anchor) { if (anchor?.name == "logins") onLogins(true) }
    DisposableEffect(machine) { onDispose { onLogins(false) } }
    Column(Modifier.anchored("logins", anchor)) {
        PageSection(stringResource(R.string.logins)) {
            if (logins?.value != null) OutlinedButton(onClick = { onLogins(false) }, Modifier.padding(end = 12.dp)) { Text(stringResource(R.string.logins_hide)) }
        }
        if (logins == null) {
            BoxedList {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.logins_what), Modifier.weight(1f).padding(end = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    )
                    FilledTonalButton(onClick = { onLogins(true) }) { Text(stringResource(R.string.show)) }
                }
            }
            return@Column
        }
        if (logins.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Trouble(logins.problem, logins.detail, Modifier.padding(horizontal = 16.dp))
        val found = logins.value ?: return@Column
        // a password may be on the screen: out of screenshots and the list of recent apps meanwhile
        KeepOutOfScreenshots()
        BoxedList {
            if (found.isEmpty()) Text(stringResource(R.string.nothing_yet), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            found.forEachIndexed { i, login ->
                if (i > 0) RowLine()
                LoginLines(login, side = 12.dp)
            }
        }
    }
}
