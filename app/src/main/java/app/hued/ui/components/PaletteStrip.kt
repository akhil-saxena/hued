package app.hued.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import app.hued.R
import app.hued.ui.theme.LocalHuedTextMuted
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.hued.ui.theme.HuedTheme
import app.hued.ui.theme.inkOn

/**
 * @param bandLabels when given (one per colour), the strip names its colours: written up each
 * band when every band has room for its name, otherwise in a legend under the strip.
 * @param labelHeight the height to judge that room by, when [height] is being animated toward it.
 * @param onBandClick when given, each band is a button for its own colour.
 * @param onLongClick when given, a long press anywhere on the strip.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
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
    labelHeight: Dp = height,
    onBandClick: ((index: Int) -> Unit)? = null,
    onBandClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    if (colors.isEmpty()) return

    val description = if (colorNames.isNotEmpty()) {
        stringResource(R.string.cd_palette_named, colorNames.joinToString(", "))
    } else {
        pluralStringResource(R.plurals.cd_palette_count, colors.size, colors.size)
    }
    val hasValidWeights = useWeightedBands &&
        colorWeights.size == colors.size &&
        colorWeights.all { it > 0f }
    val named = bandLabels.size == colors.size
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Names go on the bands only if every band can hold its own; otherwise all of them move
        // to a legend underneath, so no name is ever squeezed or cut off.
        val onBands = named && BandLabels.fitOnBands(
            names = bandLabels,
            bandWidths = BandLabels.bandWidths(colors.size, if (hasValidWeights) colorWeights else emptyList(), maxWidth.value),
            stripHeight = labelHeight.value,
            fontScale = fontScale,
        )
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .clip(RoundedCornerShape(cornerRadius))
                    // When each band is a button it says its own name. A name on the whole strip as well
                    // is a stop outside the reading order, from which TalkBack skips the page.
                    .then(if (onBandClick == null) Modifier.clearAndSetSemantics { contentDescription = description } else Modifier),
            ) {
                colors.forEachIndexed { index, color ->
                    val weight = if (hasValidWeights) colorWeights[index] else 1f
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .background(color)
                            .then(
                                if (onBandClick != null || onLongClick != null) {
                                    Modifier.combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = QuietFocus.Inside,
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
                        if (onBands) {
                            Text(
                                text = bandLabels[index],
                                style = MaterialTheme.typography.labelSmall,
                                color = inkOn(color),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clearAndSetSemantics { }
                                    .padding(bottom = 12.dp)
                                    // Measured free of the band's width, then turned: the name
                                    // runs up the band and reads bottom to top.
                                    .layout { measurable, constraints ->
                                        val placeable = measurable.measure(
                                            constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0),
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
            if (named && !onBands) {
                FlowRow(
                    modifier = Modifier
                        .padding(top = 10.dp.withText())
                        .clearAndSetSemantics { },
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    // In large text a line has room for one name, or sometimes two, which reads
                    // as a mistake: there, every name has its own line.
                    maxItemsInEachRow = if (fontScale >= LARGE_TEXT) 1 else Int.MAX_VALUE,
                ) {
                    bandLabels.forEachIndexed { index, name ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp * fontScale.coerceAtLeast(1f))
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(colors[index]),
                            )
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalHuedTextMuted.current,
                                modifier = Modifier.padding(start = 6.dp.withText()),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The font size setting from which text counts as large. */
private const val LARGE_TEXT = 1.5f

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
