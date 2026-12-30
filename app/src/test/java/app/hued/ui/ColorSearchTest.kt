package app.hued.ui

import androidx.compose.ui.graphics.Color
import app.hued.ui.browse.ColorSearch
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ColorSearchTest {

    private val terracotta = Color(0xFFCB6D51)
    private val nearTerracotta = Color(0xFFC76A55)
    private val rust = Color(0xFFB85C3E)
    private val navy = Color(0xFF27455A)
    private val fern = Color(0xFF4A7C59)

    private data class Week(val label: String, val colors: List<Color>)

    @Test
    fun `a colour is at no distance from itself, and far from its opposite`() {
        assertEquals(0f, ColorSearch.distance(listOf(navy, terracotta), terracotta))
        assertTrue(ColorSearch.distance(listOf(navy), terracotta) > ColorSearch.CLOSE)
    }

    @Test
    fun `near shades count as the colour, different colours do not`() {
        assertTrue(ColorSearch.distance(listOf(nearTerracotta), terracotta) < 5f)
        assertTrue(ColorSearch.distance(listOf(rust), terracotta) < ColorSearch.CLOSE)
        assertTrue(ColorSearch.distance(listOf(fern), terracotta) > ColorSearch.CLOSE)
    }

    @Test
    fun `weeks holding the colour come back nearest first, and the rest are left out`() {
        val weeks = listOf(
            Week("rust", listOf(navy, rust)),
            Week("none", listOf(navy, fern)),
            Week("exact", listOf(fern, terracotta)),
            Week("near", listOf(nearTerracotta)),
            Week("empty", emptyList()),
        )
        val found = ColorSearch.nearest(weeks, terracotta) { it.colors }
        assertEquals(listOf("exact", "near", "rust"), found.map { it.label })
    }

    @Test
    fun `the picker offers a full grid of distinct colours`() {
        // Six across: on a 360dp phone each swatch is 52dp wide, a full touch target.
        assertEquals(12, ColorSearch.swatches.size)
        assertTrue(ColorSearch.swatches.all { it.size == ColorSearch.SWATCH_COLUMNS })
        assertTrue((360 - 48) / ColorSearch.SWATCH_COLUMNS >= 48)
        assertEquals(72, ColorSearch.swatches.flatten().toSet().size)
    }
}
