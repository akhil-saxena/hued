package app.hued.widget

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FooterFitTest {
    private fun fit(caption: Float, mark: Float, room: Float) = FooterFit.of(caption, mark, gap = 10f, room = room)

    @Test
    fun `both show when they fit side by side`() {
        val fit = fit(caption = 100f, mark = 40f, room = 150f)
        assertTrue(fit.showMark)
        assertEquals(100f, fit.captionRoom)
    }

    @Test
    fun `the mark gives way to a caption that needs the room`() {
        val fit = fit(caption = 101f, mark = 40f, room = 150f)
        assertFalse(fit.showMark)
        assertEquals(150f, fit.captionRoom)
    }

    @Test
    fun `the mark alone always shows, and is never shown when switched off`() {
        assertTrue(fit(caption = 0f, mark = 40f, room = 30f).showMark)
        assertFalse(fit(caption = 50f, mark = 0f, room = 500f).showMark)
    }

    @Test
    fun `a caption too long for one line breaks at the most even space`() {
        val lines = { caption: String, room: Float -> FooterFit.lines(caption, room) { it.length.toFloat() } }
        assertEquals(listOf("boysenberry"), lines("boysenberry", 20f))
        assertEquals(listOf("chocolate", "fantasies"), lines("chocolate fantasies", 10f))
        assertEquals(listOf("a very", "long name"), lines("a very long name", 9f))
        assertEquals(listOf("boysenberry"), lines("boysenberry", 5f))
    }
}
