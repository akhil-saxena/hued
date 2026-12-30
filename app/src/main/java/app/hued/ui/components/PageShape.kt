package app.hued.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How a page is laid out in the room it has. */
enum class PageShape {
    /** A phone: one column. */
    COLUMN,

    /** A tablet or an unfolded phone, upright: one column, with rows two abreast. */
    BROAD,

    /** Wider than tall: the palette on the left, everything else on the right. */
    SIDE_BY_SIDE,
    ;

    companion object {
        fun of(width: Dp, height: Dp): PageShape = when {
            width >= 720.dp && width > height -> SIDE_BY_SIDE
            width >= 600.dp -> BROAD
            else -> COLUMN
        }

        /** How many rows of palettes fit abreast in [width]. */
        fun rowsAbreast(width: Dp): Int = when {
            width >= 1000.dp -> 3
            width >= 600.dp -> 2
            else -> 1
        }
    }
}

/** Between two things that sit side by side. */
val PageGutter = 32.dp

/** [entries] in lines of [abreast], read across and then down. One abreast is a plain list. */
fun <T> LazyListScope.itemsAbreast(
    entries: List<T>,
    abreast: Int,
    key: (T) -> Any,
    content: @Composable (T) -> Unit,
) {
    if (abreast <= 1) {
        items(items = entries, key = key) { content(it) }
        return
    }
    items(items = entries.chunked(abreast), key = { line -> key(line.first()) }) { line ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PageGutter)) {
            line.forEach { entry -> Box(modifier = Modifier.weight(1f)) { content(entry) } }
            repeat(abreast - line.size) { Spacer(modifier = Modifier.weight(1f)) }
        }
    }
}
