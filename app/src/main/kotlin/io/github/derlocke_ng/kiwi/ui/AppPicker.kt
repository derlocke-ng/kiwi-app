package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import io.github.derlocke_ng.kiwi.core.AppCatalogue

/**
 * The apps a machine runs, as Kiwi Server's and the control page's picker: a row per category with what is ticked
 * in it, opened to tick each app with what it is for. [on] starts as the preset's; [onOwn] gets the owner's own
 * ticks, the names with commas between. [startOpen]: the category that stands open at first.
 */
@Composable
internal fun AppPicker(label: String, help: String, wrong: String?, apps: AppCatalogue, on: List<String>, startOpen: String = "", onOwn: (String) -> Unit) {
    if (apps.groups.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(startOpen) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontWeight = FontWeight.SemiBold)
        (wrong ?: help.takeIf { it.isNotEmpty() })?.let {
            Text(it, color = if (wrong != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Card(Modifier.fillMaxWidth()) {
            apps.groups.forEachIndexed { i, g ->
                if (i > 0) HorizontalDivider()
                val ticked = g.apps.filter { it.value in on }
                Row(
                    Modifier.fillMaxWidth().clickable { open = if (open == g.category) "" else g.category }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(g.category)
                        Text(
                            ticked.joinToString(", ") { it.label }.ifEmpty { stringResource(R.string.first_apps_none) },
                            color = if (ticked.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Icon(if (open == g.category) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
                }
                if (open == g.category) {
                    g.apps.forEach { a ->
                        val turn = { onOwn((if (a.value in on) on - a.value else on + a.value).joinToString(",")) }
                        Row(Modifier.fillMaxWidth().clickable { turn() }.padding(start = 4.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = a.value in on, onCheckedChange = { turn() })
                            Column {
                                Text(a.label)
                                if (a.help.isNotEmpty()) Text(a.help, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
