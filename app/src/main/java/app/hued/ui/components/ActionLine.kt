package app.hued.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.dp

/** Marks an action drawn as bare words, whose own side padding is not to show at the margin. */
fun Modifier.quietAction(): Modifier = layoutId(Quiet)

private object Quiet

/** The padding a bare-words action has on either side, there to make it easier to hit. */
val QuietActionPadding = 12.dp

/**
 * A line of actions from the left margin, going on to the next line when they do not fit. Every
 * line starts on the margin: words that begin a line are drawn from it, not from their padding.
 */
@Composable
fun ActionLine(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val hang = QuietActionPadding.roundToPx()
        val lines = mutableListOf<MutableList<Pair<Placeable, Int>>>()
        var x = 0
        measurables.forEach { measurable ->
            val quiet = measurable.layoutId == Quiet
            val start = if (quiet) -hang else 0
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = constraints.maxWidth - start))
            if (lines.isEmpty() || x + placeable.width - (if (quiet) hang else 0) > constraints.maxWidth) {
                lines += mutableListOf(placeable to start)
                x = start + placeable.width
            } else {
                lines.last() += placeable to x
                x += placeable.width
            }
        }
        val heights = lines.map { line -> line.maxOf { it.first.height } }
        layout(constraints.maxWidth, heights.sum()) {
            var y = 0
            lines.forEachIndexed { index, line ->
                line.forEach { (placeable, left) -> placeable.place(left, y + (heights[index] - placeable.height) / 2) }
                y += heights[index]
            }
        }
    }
}
