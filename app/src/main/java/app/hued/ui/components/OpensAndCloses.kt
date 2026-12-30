package app.hued.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics

/** Has a screen reader say whether a row is open or closed, which is otherwise only seen. */
fun Modifier.opensAndCloses(isOpen: Boolean, onToggle: () -> Unit): Modifier = semantics {
    if (isOpen) collapse { onToggle(); true } else expand { onToggle(); true }
}
