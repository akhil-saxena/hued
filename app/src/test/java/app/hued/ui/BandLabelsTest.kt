package app.hued.ui

import app.hued.ui.components.BandLabels
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BandLabelsTest {

    private val five = listOf("Terracotta", "Harbour Blue", "Fern", "Dusk Violet", "Amber")

    private fun equal(count: Int, width: Float = 312f) = BandLabels.bandWidths(count, emptyList(), width)

    @Test
    fun `five even bands on a phone carry their names`() {
        assertTrue(BandLabels.fitOnBands(five, equal(5), stripHeight = 248f, fontScale = 1f))
    }

    @Test
    fun `fifteen bands are too narrow, so the names go in a legend`() {
        val names = List(15) { "Color $it" }
        assertFalse(BandLabels.fitOnBands(names, equal(15), stripHeight = 248f, fontScale = 1f))
    }

    @Test
    fun `one thin weighted band is enough to move every name to the legend`() {
        val widths = BandLabels.bandWidths(5, listOf(0.6f, 0.2f, 0.1f, 0.07f, 0.03f), 312f)
        assertEquals(9.36f, widths.last(), 0.01f)
        assertFalse(BandLabels.fitOnBands(five, widths, stripHeight = 248f, fontScale = 1f))
    }

    @Test
    fun `a larger font needs wider bands and a taller strip`() {
        val seven = five + listOf("Sea Glass", "Plum")
        assertTrue(BandLabels.fitOnBands(seven, equal(7), stripHeight = 248f, fontScale = 1f))
        assertFalse(BandLabels.fitOnBands(seven, equal(7), stripHeight = 248f, fontScale = 2f))
    }

    @Test
    fun `a name longer than the strip is tall goes in the legend`() {
        val names = listOf("Butter-Yellow First Thing In The Morning", "Fern")
        assertFalse(BandLabels.fitOnBands(names, equal(2), stripHeight = 168f, fontScale = 1f))
        assertTrue(BandLabels.fitOnBands(names, equal(2), stripHeight = 320f, fontScale = 1f))
    }

    @Test
    fun `no names, or the wrong number of them, never go on bands`() {
        assertFalse(BandLabels.fitOnBands(emptyList(), emptyList(), 248f, 1f))
        assertFalse(BandLabels.fitOnBands(five, equal(4), 248f, 1f))
    }

    @Test
    fun `band widths follow valid weights and are equal otherwise`() {
        assertEquals(listOf(150f, 50f), BandLabels.bandWidths(2, listOf(3f, 1f), 200f))
        assertEquals(listOf(100f, 100f), BandLabels.bandWidths(2, listOf(1f), 200f))
        assertEquals(listOf(100f, 100f), BandLabels.bandWidths(2, listOf(1f, 0f), 200f))
    }
}
