package app.hued.ui.components

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * For what can be tapped but does not look like a button: nothing under a finger, as before, but an
 * outline when a keyboard is on it and a fainter one under a mouse, in two tones so that it is seen
 * on any colour.
 *
 * [around] is how far to the sides the outline stands off, for a row whose words start at its very
 * edge. Zero draws it just inside, for a band of a palette or a tab.
 */
data class QuietFocus(private val around: Dp) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Outline(interactionSource, around)

    companion object {
        val Row = QuietFocus(around = 10.dp)
        val Inside = QuietFocus(around = 0.dp)
    }

    private class Outline(private val interactions: InteractionSource, private val around: Dp) : Modifier.Node(), DrawModifierNode {
        private var focused = 0
        private var hovered = 0

        override fun onAttach() {
            coroutineScope.launch {
                interactions.interactions.collect { interaction ->
                    when (interaction) {
                        is FocusInteraction.Focus -> focused++
                        is FocusInteraction.Unfocus -> focused--
                        is HoverInteraction.Enter -> hovered++
                        is HoverInteraction.Exit -> hovered--
                        else -> return@collect
                    }
                    invalidateDraw()
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            val strength = if (focused > 0) 1f else if (hovered > 0) 0.35f else return
            ring(Color.White.copy(alpha = strength), 4.dp.toPx())
            ring(Color(0xFF6B6B6B).copy(alpha = strength), 2.dp.toPx())
        }

        private fun ContentDrawScope.ring(color: Color, width: Float) {
            val inset = 2.dp.toPx()
            val side = inset - around.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(side, inset),
                size = Size(size.width - side * 2, size.height - inset * 2),
                cornerRadius = CornerRadius(6.dp.toPx()),
                style = Stroke(width),
            )
        }
    }
}
