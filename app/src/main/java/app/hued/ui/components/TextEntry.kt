package app.hued.ui.components

import app.hued.ui.theme.LocalHuedRaised
import app.hued.ui.theme.OUTLINE_ALPHA
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.HuedRadius
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

/** The app's one-line text field: an outlined pill, with a faint placeholder while it is empty. */
@Composable
fun HuedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    maxLength: Int = 40,
    // Put the cursor in the field as soon as it appears, so typing works straight away.
    focusOnOpen: Boolean = false,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusOnOpen) { if (focusOnOpen) focus.requestFocus() }
    BasicTextField(
        value = value,
        onValueChange = { onValueChange(it.replace('\n', ' ').take(maxLength)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = ink),
        cursorBrush = SolidColor(ink),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .border(0.75.dp, ink.copy(alpha = OUTLINE_ALPHA), RoundedCornerShape(HuedRadius.pill))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = LocalHuedTextFaint.current)
                }
                field()
            }
        },
    )
}

/**
 * Asks for one short line of text. Saving it empty hands back null, which callers treat as
 * "take the name away".
 */
@Composable
fun TextEntryDialog(
    title: String,
    initial: String,
    placeholder: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalHuedRaised.current,
        modifier = Modifier.border(0.75.dp, LocalHuedTextMuted.current.copy(alpha = 0.3f), MaterialTheme.shapes.extraLarge),
        title = {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        },
        text = { HuedTextField(value = text, onValueChange = { text = it }, placeholder = placeholder, focusOnOpen = true) },
        confirmButton = {
            PillButton(text = confirmLabel, onClick = { onConfirm(text.trim().ifEmpty { null }) }, filled = true)
        },
        dismissButton = {
            PillButton(text = dismissLabel, onClick = onDismiss, color = LocalHuedTextMuted.current)
        },
    )
}
