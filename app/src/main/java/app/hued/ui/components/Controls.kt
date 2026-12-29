package app.hued.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.LocalHuedTextFaint

/**
 * hued's own switch: a hairline pill with a dot that slides and fills in. Purely visual — the row
 * that hosts it owns the toggle semantics and the click.
 */
@Composable
fun HuedSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onBackground
    val faint = LocalHuedTextFaint.current
    val offset by animateDpAsState(if (checked) 20.dp else 0.dp, tween(180), label = "thumb")
    val track by animateColorAsState(if (checked) ink else ink.copy(alpha = 0f), tween(180), label = "track")
    val thumb by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.background else faint,
        tween(180),
        label = "thumbColor",
    )
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .clearAndSetSemantics { }
            .size(width = 44.dp, height = 24.dp)
            .clip(shape)
            .background(track)
            .border(1.dp, if (checked) ink else faint.copy(alpha = 0.6f), shape)
            .padding(4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(offset.roundToPx(), 0) }
                .size(16.dp)
                .clip(CircleShape)
                .background(thumb),
        )
    }
}

/** A minus / value / plus control for a small whole-number range. */
@Composable
fun HuedStepper(
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    decreaseLabel: String,
    increaseLabel: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        StepButton("\u2212", decreaseLabel, enabled = value > range.first) { onChange(value - 1) }
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(36.dp),
        )
        StepButton("+", increaseLabel, enabled = value < range.last) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    val color = if (enabled) ink else LocalHuedTextFaint.current.copy(alpha = 0.4f)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .border(0.75.dp, color.copy(alpha = 0.35f), CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = ink),
                role = Role.Button,
            ) { onClick() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

/** A row of pills where exactly one is chosen: the chosen one is filled, the rest are outlines. */
@Composable
fun HuedSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    Row(modifier = modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val shape = RoundedCornerShape(20.dp)
            Box(
                modifier = Modifier
                    .clip(shape)
                    .then(
                        if (selected) Modifier.background(ink)
                        else Modifier.border(0.75.dp, ink.copy(alpha = 0.35f), shape),
                    )
                    .selectable(selected = selected, role = Role.RadioButton) { onSelect(index) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.merge(CenteredLabel),
                    color = if (selected) MaterialTheme.colorScheme.background else ink,
                )
            }
        }
    }
}
