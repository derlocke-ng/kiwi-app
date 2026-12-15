package io.github.derlocke_ng.kiwi.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.derlocke_ng.kiwi.R
import io.github.derlocke_ng.kiwi.core.ClockOff
import io.github.derlocke_ng.kiwi.core.Computer
import io.github.derlocke_ng.kiwi.core.PhoneClock
import io.github.derlocke_ng.kiwi.core.Problem

/** "23 minutes", "3 hours", "10 days". */
@Composable
private fun ClockOff.span(): String = pluralStringResource(
    when (unit) {
        ClockOff.Span.Minutes -> R.plurals.minutes
        ClockOff.Span.Hours -> R.plurals.hours
        ClockOff.Span.Days -> R.plurals.days
    },
    many, many,
)

/** What a desktop's row and page say of its clock, in the control page's words; null where it is right. */
@Composable
fun Computer.clockWords(): String? {
    val off = clock
    return when {
        off != null -> stringResource(if (off.ahead) R.string.clock_ahead else R.string.clock_behind, off.span())
        unsynced -> stringResource(R.string.clock_unsynced)
        else -> null
    }
}

/** The problems a wrong clock on the phone can be behind: no VPN, so no name and no answer, or a certificate not valid "today". */
fun Problem.mayBeTheClock(): Boolean =
    this in setOf(Problem.NoAnswer, Problem.NoName, Problem.BlankAddress, Problem.NotTrusted, Problem.VpnOnly, Problem.VpnFailed)

/** Where the VPN or the control node does not answer: this phone's clock, if it is off, with the way to set it. */
@Composable
fun PhoneClockNote(modifier: Modifier = Modifier, align: Alignment.Horizontal = Alignment.Start) {
    val off = PhoneClock.off() ?: return
    val context = LocalContext.current
    Column(modifier, horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(if (off.ahead) R.string.phone_clock_ahead else R.string.phone_clock_behind, off.span()), color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_DATE_SETTINGS)) } }) {
            Text(stringResource(R.string.phone_clock_set))
        }
    }
}
