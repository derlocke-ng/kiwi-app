package io.github.derlocke_ng.kiwi.ui

import androidx.compose.animation.core.FastOutLinearInEasing
import io.github.derlocke_ng.kiwi.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.derlocke_ng.kiwi.core.State
import io.github.derlocke_ng.kiwi.ui.theme.tone

// The look of F-Droid's Discover, in Kiwi's own code: rows of tiles with a title and a round
// arrow to all of it, skeletons that shimmer while nothing is read yet, a big loading indicator.

/** A light that passes over what is still being read. */
@Composable
fun Modifier.shimmer(): Modifier {
    // held still where nothing plays it (the pictures): an endless animation never lets a picture be taken
    val x = if (androidx.compose.ui.platform.LocalInspectionMode.current) {
        400f
    } else {
        rememberInfiniteTransition(label = "shimmer").animateFloat(
            initialValue = -400f,
            targetValue = 1200f,
            animationSpec = infiniteRepeatable(tween(2000, easing = FastOutLinearInEasing)),
            label = "shimmer",
        ).value
    }
    val light = MaterialTheme.colorScheme.background.copy(alpha = 0.6f)
    return drawWithCache {
        val brush = Brush.linearGradient(listOf(Color.Transparent, light, Color.Transparent), Offset(x, 0f), Offset(x + size.width / 1.5f, size.height))
        onDrawWithContent {
            drawContent()
            drawRect(brush)
        }
    }
}

/** A block that stands for something being read. */
@Composable
fun SkeletonBlock(width: Int, height: Int, modifier: Modifier = Modifier, round: Int = 8) {
    Box(
        modifier
            .size(width.dp, height.dp)
            .clip(RoundedCornerShape(round.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .shimmer(),
    )
}

/** A row's title, the whole of it a way to all of it, with the round arrow. */
@Composable
fun RowTitle(title: String, onAll: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().let { if (onAll != null) it.clickable(onClick = onAll) else it }.padding(start = 16.dp, end = 8.dp, top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, style = MaterialTheme.typography.titleMedium)
        if (onAll != null) {
            IconButton(onClick = onAll, colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
        }
    }
}

/** A row of tiles, as F-Droid's carousels: the title, then the tiles side by side. */
@Composable
fun Carousel(title: String, onAll: (() -> Unit)?, content: LazyListScope.() -> Unit) {
    Column(Modifier.padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RowTitle(title, onAll)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), content = content)
    }
}

/** One tile: a big letter in the color of its state, its name in two lines under it; a dot where it needs a look. */
@Composable
fun Tile(name: String, state: State, onClick: () -> Unit, label: String = name) {
    Column(
        Modifier.width(80.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            Letter(name, state.tone(), 76.dp)
            if (state == State.Warn || state == State.Bad || state == State.Down) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface).padding(3.dp).clip(CircleShape).background(state.tone().color),
                )
            }
        }
        Text(label, style = MaterialTheme.typography.bodySmall, lineHeight = 14.sp, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A row of tiles while nothing is read yet: its title, and five that shimmer. */
@Composable
fun CarouselSkeleton(title: String) {
    Column(Modifier.padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RowTitle(title, null)
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(5) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBlock(76, 76, round = 16)
                    SkeletonBlock(75, 10)
                    SkeletonBlock(54, 10)
                }
            }
        }
    }
}

/** A screen that is being read and has nothing to show yet. */
@Composable
fun BigLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(64.dp), strokeWidth = 6.dp)
    }
}

/** A row's ⋮: its rarer actions, in the control page's order. */
@Composable
fun RowMenu(entries: List<Pair<String, () -> Unit>>, enabled: Boolean = true) {
    if (entries.isEmpty()) return
    Box {
        var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        IconButton(onClick = { open = true }, enabled = enabled) {
            Icon(androidx.compose.material.icons.Icons.Filled.MoreVert, contentDescription = androidx.compose.ui.res.stringResource(io.github.derlocke_ng.kiwi.R.string.more_actions))
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            entries.forEach { (label, go) ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(label) }, onClick = { open = false; go() })
            }
        }
    }
}

/**
 * Nothing read, because the control node did not answer (or another problem): said in the middle
 * of the screen instead of a blank page, with Try again, and the VPN where it would lead there.
 */
@Composable
internal fun CannotReach(problem: io.github.derlocke_ng.kiwi.core.Problem, detail: String?, onRetry: () -> Unit, onVpn: (() -> Unit)?, modifier: Modifier = Modifier) {
    val away = problem in setOf(
        io.github.derlocke_ng.kiwi.core.Problem.NoAnswer,
        io.github.derlocke_ng.kiwi.core.Problem.NoName,
        io.github.derlocke_ng.kiwi.core.Problem.BlankAddress,
    )
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.material3.Icon(
            AreaIcons[if (away) "server" else "help"],
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(problem.text()),
            style = MaterialTheme.typography.titleMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (!detail.isNullOrEmpty()) {
            Text(
                detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        if (problem.mayBeTheClock()) PhoneClockNote(align = Alignment.CenterHorizontally)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.Button(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
            if (away && onVpn != null) androidx.compose.material3.OutlinedButton(onClick = onVpn) { Text(stringResource(R.string.vpn)) }
        }
    }
}
