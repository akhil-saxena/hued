package app.hued.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.HuedTheme
import app.hued.ui.theme.inkOn

/**
 * @param bandLabels when given (one per colour), each band carries its label written up the band,
 * so a tall strip names its own colours and needs no separate legend.
 * @param onBandClick when given, each band is a button for its own colour.
 * @param onLongClick when given, a long press anywhere on the strip.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PaletteStrip(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    height: Dp = 80.dp,
    cornerRadius: Dp = 4.dp,
    colorNames: List<String> = emptyList(),
    colorWeights: List<Float> = emptyList(),
    useWeightedBands: Boolean = false,
    bandLabels: List<String> = emptyList(),
    onBandClick: ((index: Int) -> Unit)? = null,
    onBandClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    val description = if (colorNames.isNotEmpty()) {
        "Palette: ${colorNames.joinToString(", ")}"
    } else {
        "Palette: ${colors.size} colors"
    }

    if (colors.isEmpty()) return

    val hasValidWeights = useWeightedBands &&
        colorWeights.size == colors.size &&
        colorWeights.all { it > 0f }
    val showLabels = bandLabels.size == colors.size

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .semantics { contentDescription = description },
    ) {
        colors.forEachIndexed { index, color ->
            val weight = if (hasValidWeights) colorWeights[index] else 1f
            BoxWithConstraints(
                modifier = Modifier
                    .weight(weight)
                    .fillMaxHeight()
                    .background(color)
                    .then(
                        if (onBandClick != null || onLongClick != null) {
                            Modifier.combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClickLabel = onBandClickLabel,
                                onLongClickLabel = onLongClickLabel,
                                onLongClick = onLongClick,
                                onClick = { onBandClick?.invoke(index) },
                            ).semantics {
                                colorNames.getOrNull(index)?.let { contentDescription = it }
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.BottomCenter,
            ) {
                // A band narrower than a line of text can't carry a label.
                if (showLabels && maxWidth >= 20.dp) {
                    val available = maxHeight - 24.dp
                    Text(
                        text = bandLabels[index],
                        style = MaterialTheme.typography.labelSmall,
                        color = inkOn(color).copy(alpha = 0.86f),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clearAndSetSemantics { }
                            .padding(bottom = 12.dp)
                            // Measure the text against the band's height, then swap its
                            // dimensions so it occupies a column and reads bottom-to-top.
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(
                                    constraints.copy(
                                        minWidth = 0,
                                        maxWidth = available.roundToPx().coerceAtLeast(0),
                                        minHeight = 0,
                                    ),
                                )
                                layout(placeable.height, placeable.width) {
                                    placeable.place(
                                        x = -(placeable.width - placeable.height) / 2,
                                        y = -(placeable.height - placeable.width) / 2,
                                    )
                                }
                            }
                            .rotate(-90f),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF8F7F5)
@Composable
private fun PaletteStripPreview() {
    HuedTheme {
        PaletteStrip(
            colors = listOf(
                Color(0xFFD4764E), Color(0xFFC4956A), Color(0xFF8B6F4E),
                Color(0xFFE8A87C), Color(0xFFD4A574),
            ),
            height = 80.dp,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF8F7F5)
@Composable
private fun PaletteStripLabelledPreview() {
    HuedTheme {
        PaletteStrip(
            colors = listOf(
                Color(0xFF3E6B52), Color(0xFF27455A), Color(0xFFC6BAA6),
                Color(0xFFCB712D), Color(0xFFB94367),
            ),
            bandLabels = listOf("Toad King", "Reef Resort", "Forgotten Tusk", "October", "Mauve It"),
            colorWeights = listOf(0.4f, 0.25f, 0.15f, 0.12f, 0.08f),
            useWeightedBands = true,
            height = 220.dp,
        )
    }
}
