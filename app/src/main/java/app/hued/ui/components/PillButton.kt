package app.hued.ui.components

import app.hued.ui.theme.OUTLINE_ALPHA
import androidx.compose.material3.minimumInteractiveComponentSize
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.HuedRadius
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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.inkOn

/**
 * @param filled draws a solid pill in [color] for the one primary action on a screen; the default
 * is an outline.
 */
/**
 * Outfit's line box has far more room above the baseline than below it, so a label centred by its
 * line box sits visibly low in a pill. Dropping the font padding and trimming the line to the
 * glyphs centres on the letters themselves; the small lift then centres the lowercase body, which
 * is what the eye reads as the middle of an all-lowercase label.
 */
internal val CenteredLabel = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    ),
    baselineShift = BaselineShift(0.07f),
)

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
    filled: Boolean = false,
    // A button that cannot be used yet stays where it is, greyed, so it is clear there is one.
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(HuedRadius.pill)
    val color = if (enabled) color else LocalHuedTextFaint.current.copy(alpha = 0.4f)

    Box(
        modifier = modifier
            // The pill looks 36dp tall; what can be touched is never less than 48dp.
            .minimumInteractiveComponentSize()
            .clip(shape)
            .then(
                if (filled) Modifier.background(color)
                else Modifier.border(0.75.dp, color.copy(alpha = OUTLINE_ALPHA), shape),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = color),
                role = Role.Button,
                enabled = enabled,
            ) { onClick() }
            .defaultMinSize(minHeight = 36.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.merge(CenteredLabel),
            color = if (filled) inkOn(color) else color,
        )
    }
}
