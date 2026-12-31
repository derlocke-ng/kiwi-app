package io.github.derlocke_ng.kiwi.ui

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/**
 * A row that is its switch: a tap anywhere on it turns it, as in the phone's own settings, and a screen reader says its words with
 * it. The [androidx.compose.material3.Switch] in it gets no onCheckedChange. Until 31 Dec 2026 a tap on the words did nothing.
 */
internal fun Modifier.turns(on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit): Modifier =
    toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
