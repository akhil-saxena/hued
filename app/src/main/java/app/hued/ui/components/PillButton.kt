package app.hued.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.inkOn

/**
 * @param filled draws a solid pill in [color] for the one primary action on a screen; the default
 * is an outline.
 */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.onBackground,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (filled) Modifier.background(color)
                else Modifier.border(0.75.dp, color.copy(alpha = 0.35f), shape),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = color),
                role = Role.Button,
            ) { onClick() }
            .defaultMinSize(minHeight = 36.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (filled) inkOn(color) else color,
        )
    }
}
