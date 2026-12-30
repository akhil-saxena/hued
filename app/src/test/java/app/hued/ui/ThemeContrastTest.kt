package app.hued.ui

import androidx.compose.ui.graphics.Color
import app.hued.ui.theme.ContrastValidator
import app.hued.ui.theme.HuedCanvasDark
import app.hued.ui.theme.HuedCanvasResting
import app.hued.ui.theme.HuedTextFaint
import app.hued.ui.theme.HuedTextFaintDark
import app.hued.ui.theme.HuedTextMutedCool
import app.hued.ui.theme.HuedTextMutedDark
import app.hued.ui.theme.HuedTextMutedResting
import app.hued.ui.theme.HuedTextMutedWarm
import app.hued.ui.theme.HuedTextPrimary
import app.hued.ui.theme.HuedTextPrimaryDark
import app.hued.ui.theme.deriveCanvasTint
import app.hued.ui.theme.inkOn
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Every text tier has to stay readable on every canvas the theme can produce. */
class ThemeContrastTest {

    // The strongest warm and cool colours a palette can lean the canvas toward.
    private val extremes = listOf(Color(0xFFFF0000), Color(0xFF0000FF), Color(0xFFFFA000), Color(0xFF808080))

    private fun canvases(resting: Color, text: Color, strength: Float) =
        listOf(resting) + extremes.map { deriveCanvasTint(it, resting, text, strength) }

    @Test
    fun `light text tiers clear AA with margin on every tinted canvas`() {
        val tiers = listOf(HuedTextPrimary, HuedTextMutedResting, HuedTextMutedWarm, HuedTextMutedCool, HuedTextFaint)
        for (canvas in canvases(HuedCanvasResting, HuedTextPrimary, 0.05f)) {
            for (tier in tiers) {
                val ratio = ContrastValidator.contrastRatio(tier, canvas)
                assertTrue(ratio >= 6f, "$tier on $canvas is $ratio")
            }
        }
    }

    @Test
    fun `dark text tiers clear AA with margin on every tinted canvas`() {
        val tiers = listOf(HuedTextPrimaryDark, HuedTextMutedDark, HuedTextFaintDark)
        for (canvas in canvases(HuedCanvasDark, HuedTextPrimaryDark, 0.03f)) {
            for (tier in tiers) {
                val ratio = ContrastValidator.contrastRatio(tier, canvas)
                assertTrue(ratio >= 6f, "$tier on $canvas is $ratio")
            }
        }
    }

    @Test
    fun `ink on any colour meets body text contrast`() {
        for (r in 0..255 step 17) for (g in 0..255 step 17) for (b in 0..255 step 17) {
            val background = Color(r, g, b)
            val ratio = ContrastValidator.contrastRatio(inkOn(background), background)
            assertTrue(ratio >= 4.5f, "ink on $background is $ratio")
        }
    }

    @Test
    fun `dark inks stay readable on dialogs, menus and sheets`() {
        for (tier in listOf(HuedTextPrimaryDark, HuedTextMutedDark, HuedTextFaintDark)) {
            val ratio = ContrastValidator.contrastRatio(tier, app.hued.ui.theme.HuedRaisedDark)
            assertTrue(ratio >= 6f, "$tier on a raised surface is $ratio")
        }
    }

    @Test
    fun `a selected range holds primary ink at body contrast in both themes`() {
        assertTrue(ContrastValidator.contrastRatio(HuedTextPrimary, app.hued.ui.theme.HuedSelectionLight) >= 7f)
        assertTrue(ContrastValidator.contrastRatio(HuedTextPrimaryDark, app.hued.ui.theme.HuedSelectionDark) >= 7f)
    }

    @Test
    fun `a control's outline is at least three to one on the canvas in both themes`() {
        fun over(ink: Color, canvas: Color, alpha: Float) = Color(
            red = ink.red * alpha + canvas.red * (1 - alpha),
            green = ink.green * alpha + canvas.green * (1 - alpha),
            blue = ink.blue * alpha + canvas.blue * (1 - alpha),
        )
        val alpha = app.hued.ui.theme.OUTLINE_ALPHA
        assertTrue(ContrastValidator.contrastRatio(over(HuedTextPrimary, HuedCanvasResting, alpha), HuedCanvasResting) >= 3f)
        assertTrue(ContrastValidator.contrastRatio(over(HuedTextPrimaryDark, HuedCanvasDark, alpha), HuedCanvasDark) >= 3f)
    }
}
