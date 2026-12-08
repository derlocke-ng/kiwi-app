package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.SetupCard
import io.github.derlocke_ng.kiwi.core.StepAction

/** A machine that is lost or was replaced: its first install's steps again, as the control page's Rebuild. */
@Composable
fun RebuildScreen(
    name: String,
    cards: Shown<List<SetupCard>>?,
    onRead: () -> Unit,
    onStep: (StepAction, String) -> Unit,
    onPage: (String) -> Unit,
) {
    LaunchedEffect(name) { onRead() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Title(stringResource(R.string.rebuild) + " " + name)
            Text(stringResource(R.string.rebuild_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Trouble(cards?.problem, cards?.detail, Modifier.padding(16.dp))
        if (cards == null || (cards.loading && cards.value == null)) {
            BigLoading(Modifier.height(320.dp))
            return@Column
        }
        cards.value?.takeIf { it.isNotEmpty() }?.let { SetupSteps(it, onStep, onPage) }
    }
}
