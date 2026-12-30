package app.hued.ui

import app.hued.ui.share.ShareOptions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ShareOptionsTest {

    @Test
    fun `by default the card carries the poetic line, in quotation marks`() {
        assertEquals("\u201cWarmth with pockets of shade.\u201d", ShareOptions().lineFor("Warmth with pockets of shade."))
    }

    @Test
    fun `switching the line off leaves nothing under the strip`() {
        assertNull(ShareOptions(showLine = false).lineFor("Warmth with pockets of shade."))
        assertNull(ShareOptions().lineFor("  "))
    }

    @Test
    fun `the user's own line takes the poetic line's place, as written`() {
        assertEquals("Lisbon, first week", ShareOptions(note = "  Lisbon, first week ").lineFor("Warmth."))
        // Even with the poetic line switched off: the user asked for their own words.
        assertEquals("Lisbon", ShareOptions(showLine = false, note = "Lisbon").lineFor("Warmth."))
    }

    @Test
    fun `a typed line is kept to one line of sixty characters`() {
        assertEquals("one two", ShareOptions.cleanNote("one\ntwo"))
        assertEquals(60, ShareOptions.cleanNote("x".repeat(200)).length)
    }
}
