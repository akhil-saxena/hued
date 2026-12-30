package app.hued.ui

import androidx.compose.ui.unit.dp
import app.hued.ui.components.PageShape
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PageShapeTest {

    @Test
    fun `a phone is one column, and on its side the palette has a half`() {
        assertEquals(PageShape.COLUMN, PageShape.of(411.dp, 800.dp))
        assertEquals(PageShape.SIDE_BY_SIDE, PageShape.of(860.dp, 330.dp))
    }

    @Test
    fun `an unfolded phone and a tablet follow the way they are held`() {
        assertEquals(PageShape.BROAD, PageShape.of(701.dp, 750.dp))
        assertEquals(PageShape.SIDE_BY_SIDE, PageShape.of(841.dp, 610.dp))
        assertEquals(PageShape.BROAD, PageShape.of(800.dp, 1180.dp))
        assertEquals(PageShape.SIDE_BY_SIDE, PageShape.of(1200.dp, 700.dp))
    }

    @Test
    fun `rows go abreast as the page widens`() {
        assertEquals(listOf(1, 2, 3), listOf(411.dp, 800.dp, 1200.dp).map(PageShape::rowsAbreast))
    }
}
