package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.Notice
import io.github.derlocke_ng.kiwi.R
import java.text.DateFormat
import java.util.Date

/** Every word that went by at the foot since Kiwi was opened, newest first, as Kiwi Server's App log; a job's leads to it. */
@Composable
internal fun AppLogScreen(told: List<Pair<Long, Notice>>, onJob: (String) -> Unit, onClear: () -> Unit) {
    val time = DateFormat.getTimeInstance(DateFormat.SHORT)
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Title(stringResource(R.string.app_log))
                Text(stringResource(if (told.isEmpty()) R.string.app_log_empty else R.string.app_log_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (told.isNotEmpty()) OutlinedButton(onClick = onClear, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.app_log_clear)) }
            }
        }
        items(told) { (at, n) ->
            // a job's word leads to it: its end, or the control node's sentence about it
            val jobId = if (n.what == Notice.What.JobEnded) n.id else n.job?.id.orEmpty()
            val job = jobId.isNotEmpty()
            ListItem(
                headlineContent = { Text(noticeText(n)) },
                supportingContent = { Text(time.format(Date(at))) },
                trailingContent = if (job) ({ Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }) else null,
                modifier = if (job) Modifier.clickable { onJob(jobId) } else Modifier,
            )
        }
    }
}
