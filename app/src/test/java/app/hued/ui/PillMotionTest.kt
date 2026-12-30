package app.hued.ui

import app.hued.ui.components.PillMotion
import app.hued.ui.components.PillSlot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PillMotionTest {

    private val slots = listOf(PillSlot(0f, 60f), PillSlot(60f, 80f), PillSlot(140f, 100f))

    @Test
    fun `at rest the filled part is exactly on its tab`() {
        slots.forEachIndexed { index, slot -> assertEquals(slot, PillMotion.slotAt(index.toFloat(), slots)) }
    }

    @Test
    fun `halfway through a swipe it is halfway between, in place and in width`() {
        assertEquals(PillSlot(30f, 70f), PillMotion.slotAt(0.5f, slots))
        assertEquals(PillSlot(100f, 90f), PillMotion.slotAt(1.5f, slots))
    }

    @Test
    fun `it stays on the pill past either end, and is nowhere before the tabs are laid out`() {
        assertEquals(slots.first(), PillMotion.slotAt(-0.4f, slots))
        assertEquals(slots.last(), PillMotion.slotAt(7f, slots))
        assertNull(PillMotion.slotAt(0f, emptyList()))
    }
}
