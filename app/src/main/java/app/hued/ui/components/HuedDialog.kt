package app.hued.ui.components

import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.LocalHuedRaised
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.hued.ui.theme.LocalHuedTextMuted

/**
 * The app's one dialog: a short question, optionally one sentence under it, a filled pill to go
 * ahead and an outline pill to back out. Used only to confirm something before it happens.
 */
@Composable
fun HuedDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    body: String? = null,
    onDismissRequest: () -> Unit = onDismiss,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = LocalHuedRaised.current,
        // A hairline edge, so the dialog is set apart on the dark canvas too.
        modifier = Modifier.border(0.75.dp, LocalHuedTextMuted.current.copy(alpha = 0.3f), MaterialTheme.shapes.extraLarge),
        title = {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        },
        text = body?.let {
            { Text(it, style = MaterialTheme.typography.bodySmall, color = LocalHuedTextMuted.current) }
        },
        confirmButton = { PillButton(text = confirmLabel, onClick = onConfirm, filled = true) },
        dismissButton = {
            PillButton(text = dismissLabel, onClick = onDismiss, color = LocalHuedTextMuted.current)
        },
    )
}
