package app.hued.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.hued.ui.main.HomeTab
import app.hued.ui.theme.LocalHuedTextMuted
import kotlin.math.roundToInt

/**
 * The tabs of home, in a pill that floats at the foot of the screen, under the thumb.
 *
 * [position] is where the pages are, and may be between two: 0.5 is halfway from the first to the
 * second. The filled part is drawn there, so it moves with a swipe instead of jumping after it.
 * The pill can be dragged too: [onDrag] is told how far, in tabs, and [onDragEnd] when it is let go.
 * When the tabs do not fit, at a very large font size, the pill scrolls sideways instead.
 */
@Composable
fun PeriodPill(
    tabs: List<HomeTab>,
    selected: HomeTab,
    position: () -> Float,
    onSelect: (HomeTab) -> Unit,
    onDrag: (tabs: Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val canvas = MaterialTheme.colorScheme.background
    val muted = LocalHuedTextMuted.current
    val shape = CircleShape
    val scroll = rememberScrollState()
    // Where each tab sits in the row, in pixels: its left edge and its width.
    val slots = remember { mutableStateMapOf<HomeTab, PillSlot>() }
    val drag by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)

    // A chosen tab that is partly off the side slides into the middle.
    LaunchedEffect(selected, tabs.size, scroll.maxValue) {
        val slot = slots[selected] ?: return@LaunchedEffect
        val middle = slot.left + slot.width / 2 - scroll.viewportSize / 2
        scroll.animateScrollTo(middle.roundToInt().coerceIn(0, scroll.maxValue), tween(260))
    }

    // The words stop growing where all of them still fit side by side on most phones. They are large
    // by then, and a tab that can be seen is easier to use than a bigger one off the side.
    val density = LocalDensity.current
    val capped = if (density.fontScale > MAX_PILL_TEXT) Density(density.density, MAX_PILL_TEXT) else density
    CompositionLocalProvider(LocalDensity provides capped) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(canvas)
                .border(0.75.dp, ink.copy(alpha = 0.25f), shape)
                .padding(horizontal = 4.dp),
        ) {
            Box(
                modifier = Modifier
                    .horizontalScroll(scroll, enabled = scroll.maxValue > 0)
                    .pointerInput(tabs, scroll.maxValue) {
                        if (scroll.maxValue > 0) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragEnd = { dragEnd() },
                            onDragCancel = { dragEnd() },
                        ) { change, amount ->
                            change.consume()
                            drag(amount * tabs.size / size.width)
                        }
                    },
            ) {
                Row(modifier = Modifier.selectableGroup()) {
                    tabs.forEach { tab ->
                        PillWord(
                            tab = tab,
                            color = muted,
                            modifier = Modifier
                                .onPlaced { slots[tab] = PillSlot(it.positionInParent().x, it.size.width.toFloat()) }
                                .selectable(
                                    selected = tab == selected,
                                    role = Role.Tab,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = QuietFocus.Inside,
                                ) { onSelect(tab) },
                        )
                    }
                }
                // The same words once more in the canvas colour, seen only through the filled part. A
                // word it is halfway across is then sharp on both sides of its edge, never faint.
                Row(
                    modifier = Modifier
                        .clearAndSetSemantics {}
                        .drawWithContent {
                            val slot = PillMotion.slotAt(position(), tabs.mapNotNull { slots[it] }) ?: return@drawWithContent
                            val inset = 4.dp.toPx()
                            val filled = Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        left = slot.left,
                                        top = inset,
                                        right = slot.left + slot.width,
                                        bottom = size.height - inset,
                                        cornerRadius = CornerRadius(size.height / 2 - inset),
                                    ),
                                )
                            }
                            drawPath(filled, ink)
                            clipPath(filled) { this@drawWithContent.drawContent() }
                        },
                ) {
                    tabs.forEach { tab -> PillWord(tab = tab, color = canvas) }
                }
            }
        }
    }
}

private const val MAX_PILL_TEXT = 1.4f

@Composable
private fun PillWord(tab: HomeTab, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(tab.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Where one tab sits in the pill. */
data class PillSlot(val left: Float, val width: Float)

/** Where the filled part of the pill is. Pure, so it can be unit tested. */
object PillMotion {

    /** The place between tabs at [position]: it slides, and takes on the next tab's width as it goes. */
    fun slotAt(position: Float, slots: List<PillSlot>): PillSlot? {
        if (slots.isEmpty()) return null
        val at = position.coerceIn(0f, slots.lastIndex.toFloat())
        val from = slots[at.toInt()]
        val to = slots[(at.toInt() + 1).coerceAtMost(slots.lastIndex)]
        val part = at - at.toInt()
        return PillSlot(from.left + (to.left - from.left) * part, from.width + (to.width - from.width) * part)
    }
}
