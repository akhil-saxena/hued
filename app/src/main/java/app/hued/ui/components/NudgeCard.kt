package app.hued.ui.components

import app.hued.ui.theme.HuedRadius
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.LocalHuedTextMuted

/** A quiet, outlined invitation on the home screen: a line, a sentence, and two answers. */
@Composable
fun NudgeCard(
    title: String,
    body: String,
    acceptLabel: String,
    onAccept: () -> Unit,
    declineLabel: String,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(HuedRadius.medium)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(0.75.dp, LocalHuedTextMuted.current.copy(alpha = 0.3f), shape)
            .padding(16.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = LocalHuedTextMuted.current,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(
                text = acceptLabel,
                onClick = onAccept,
                color = MaterialTheme.colorScheme.onBackground,
                filled = true,
            )
            PillButton(
                text = declineLabel,
                onClick = onDecline,
                color = LocalHuedTextMuted.current,
            )
        }
    }
}
