package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import io.github.derlocke_ng.kiwi.Shown
import io.github.derlocke_ng.kiwi.core.MoveChoice
import io.github.derlocke_ng.kiwi.core.MovePlan
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone

/**
 * Move a part to another machine of its kind, as the control page's Move: the part, where to,
 * whether this machine is dead; then what would happen, and Move it or Keep it ready instead.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoveScreen(
    name: String,
    choice: MoveChoice?,
    plan: Shown<MovePlan>,
    busy: Boolean,
    onRead: () -> Unit,
    onPlan: (part: String, to: String, gone: Boolean) -> Unit,
    onForget: () -> Unit,
    onMove: (part: String, to: String, gone: Boolean) -> Unit,
    onKeepReady: (part: String, to: String) -> Unit,
    startPart: String = "",
    startTo: String = "",
    startGone: Boolean = false,
    choiceFailed: Boolean = false,
) {
    LaunchedEffect(name) { onRead() }
    DisposableEffect(name) { onDispose { onForget() } }
    var part by rememberSaveable { mutableStateOf(startPart) }
    var to by rememberSaveable { mutableStateOf(startTo) }
    var gone by rememberSaveable { mutableStateOf(startGone) }
    // chosen where one comes from (Preview move on the machine's page): what it would do, at once
    LaunchedEffect(Unit) { if (part.isNotEmpty() && to.isNotEmpty()) onPlan(part, to, gone) }
    var asking by rememberSaveable { mutableStateOf(false) }
    // a plan is for the choice it was made for
    fun choose(p: String = part, t: String = to, g: Boolean = gone) {
        part = p
        to = t
        gone = g
        onForget()
    }
    if (asking) {
        ConfirmAction(R.string.move_ask, part, name, to, onYes = { asking = false; onMove(part, to, gone) }, onNo = { asking = false })
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Title(stringResource(R.string.move_title, name))
        Text(stringResource(R.string.move_what), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (choice == null) {
            if (choiceFailed) {
                Text(stringResource(R.string.move_unread), color = MaterialTheme.colorScheme.error)
                androidx.compose.material3.OutlinedButton(onClick = onRead) { Text(stringResource(R.string.try_again)) }
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            return@Column
        }
        if (choice.targets.isEmpty()) {
            Text(stringResource(R.string.move_nowhere))
            return@Column
        }
        Text(stringResource(R.string.move_part), fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choice.parts.forEach { p -> FilterChip(selected = p == part, onClick = { choose(p = p) }, label = { Text(p) }) }
        }
        Text(stringResource(R.string.move_to), fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choice.targets.forEach { t -> FilterChip(selected = t == to, onClick = { choose(t = t) }, label = { Text(t) }) }
        }
        Row(Modifier.clickable { choose(g = !gone) }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = gone, onCheckedChange = { choose(g = it) })
            Column {
                Text(stringResource(R.string.move_gone, name))
                Text(stringResource(R.string.move_gone_what), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedButton(onClick = { onPlan(part, to, gone) }, enabled = part in choice.parts && to in choice.targets && !plan.loading) {
            Text(stringResource(R.string.move_see))
        }
        if (plan.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        Trouble(plan.problem, plan.detail)
        val p = plan.value?.takeIf { part.isNotEmpty() && to.isNotEmpty() } ?: return@Column
        if (p.stops.isNotEmpty()) {
            val warn = State.Warn.tone()
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = warn.container, contentColor = warn.onContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.move_cannot), fontWeight = FontWeight.SemiBold)
                    p.stops.forEach { Text("• $it") }
                }
            }
            return@Column
        }
        if (p.name.isNotEmpty()) Text(stringResource(R.string.move_stays, p.name))
        Text(stringResource(R.string.move_happens), fontWeight = FontWeight.SemiBold)
        p.steps.forEachIndexed { i, step -> Text("${i + 1}. $step") }
        p.notes.forEach { Text(it.replaceFirstChar { c -> c.uppercase() } + ".", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { asking = true }, enabled = !busy) { Text(stringResource(R.string.move_it)) }
            // kept ready: it stays here, the other machine fetches its data every minute and can take it over
            if (!gone) OutlinedButton(onClick = { onKeepReady(part, to) }, enabled = !busy) { Text(stringResource(R.string.keep_ready_on, to)) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
