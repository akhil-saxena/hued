package app.hued.ui

import app.hued.ui.components.gapScale
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GapTest {
    @Test
    fun `gaps are as designed at normal and small text, and open up with large text`() {
        assertEquals(1f, gapScale(0.85f))
        assertEquals(1f, gapScale(1f))
        assertEquals(1.3f, gapScale(1.5f), 0.001f)
        assertEquals(1.6f, gapScale(2f), 0.001f)
        assertEquals(1.6f, gapScale(3f), 0.001f)
    }
}
