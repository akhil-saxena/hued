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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * For what can be tapped but does not look like a button: nothing under a finger, as before, but an
 * outline when a keyboard is on it and a fainter one under a mouse. The outline is drawn just
 * inside, in two tones, so that it is seen on any colour.
 */
object QuietFocus : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Outline(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = System.identityHashCode(this)

    private class Outline(private val interactions: InteractionSource) : Modifier.Node(), DrawModifierNode {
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
            drawRoundRect(
                color = color,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2, size.height - inset * 2),
                cornerRadius = CornerRadius(6.dp.toPx()),
                style = Stroke(width),
            )
        }
    }
}
