package app.hued.ui

import app.hued.data.model.TimePeriod
import app.hued.ui.main.CollectionsTabChoice
import app.hued.ui.main.HomeTab
import app.hued.ui.main.HomeTabs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HomeTabsTest {

    private val periods = listOf(HomeTab.WEEK, HomeTab.MONTH, HomeTab.YEAR)

    @Test
    fun `collections is a tab only once there is a collection, and comes after year`() {
        assertEquals(periods, HomeTabs.shown(collectionCount = 0))
        assertEquals(periods + HomeTab.COLLECTIONS, HomeTabs.shown(collectionCount = 1))
        assertEquals(periods + HomeTab.COLLECTIONS, HomeTabs.shown(collectionCount = 7))
    }

    @Test
    fun `the tab on show is the period's, unless collections was chosen`() {
        assertEquals(HomeTab.MONTH, HomeTabs.current(onCollections = false, TimePeriod.MONTH, collectionCount = 3))
        assertEquals(HomeTab.COLLECTIONS, HomeTabs.current(onCollections = true, TimePeriod.MONTH, collectionCount = 3))
        // Chosen, but there are none: the period's tab shows.
        assertEquals(HomeTab.YEAR, HomeTabs.current(onCollections = true, TimePeriod.YEAR, collectionCount = 0))
    }

    @Test
    fun `saving the first collection lands on its tab, not on year`() {
        // The list has been read and is empty; a collection is saved; the insert shows a moment later.
        var choice = CollectionsTabChoice().given(loaded = true, collectionCount = 0)
        choice = choice.saved()
        val stillEmpty = choice.given(loaded = true, collectionCount = 0)
        assertFalse(choice.fellBack(stillEmpty))
        assertFalse(stillEmpty.chosen)
        val appeared = stillEmpty.given(loaded = true, collectionCount = 1)
        assertEquals(CollectionsTabChoice(chosen = true), appeared)
        assertEquals(HomeTab.COLLECTIONS, HomeTabs.current(appeared.chosen, TimePeriod.WEEK, collectionCount = 1))
    }

    @Test
    fun `saving another collection goes to the tab straight away`() {
        assertEquals(
            CollectionsTabChoice(chosen = true),
            CollectionsTabChoice().saved().given(loaded = true, collectionCount = 3),
        )
    }

    @Test
    fun `deleting the last collection while on its tab falls back`() {
        val onTab = CollectionsTabChoice().select(collections = true).given(loaded = true, collectionCount = 1)
        assertTrue(onTab.chosen)
        val after = onTab.given(loaded = true, collectionCount = 0)
        assertTrue(onTab.fellBack(after))
        assertEquals(CollectionsTabChoice(), after)
    }

    @Test
    fun `deleting one of several stays on the tab`() {
        val onTab = CollectionsTabChoice(chosen = true)
        assertEquals(onTab, onTab.given(loaded = true, collectionCount = 1))
    }

    @Test
    fun `nothing is decided before the collections have been read`() {
        // Restored after the app was killed: the tab was showing, the list is not loaded yet.
        val restored = CollectionsTabChoice(chosen = true)
        assertEquals(restored, restored.given(loaded = false, collectionCount = 0))
        // Once read: still there, stay; all gone meanwhile, fall back.
        assertEquals(restored, restored.given(loaded = true, collectionCount = 2))
        assertTrue(restored.fellBack(restored.given(loaded = true, collectionCount = 0)))
    }

    @Test
    fun `tapping a period tab leaves collections`() {
        assertEquals(CollectionsTabChoice(), CollectionsTabChoice(chosen = true).select(collections = false))
    }

    @Test
    fun `a swipe moves one tab, includes collections when present, and stops at the ends`() {
        val withCollections = HomeTabs.shown(collectionCount = 2)
        assertEquals(HomeTab.COLLECTIONS, HomeTabs.neighbour(withCollections, HomeTab.YEAR, +1))
        assertEquals(HomeTab.YEAR, HomeTabs.neighbour(withCollections, HomeTab.COLLECTIONS, -1))
        assertNull(HomeTabs.neighbour(withCollections, HomeTab.COLLECTIONS, +1))
        assertNull(HomeTabs.neighbour(withCollections, HomeTab.WEEK, -1))
        assertNull(HomeTabs.neighbour(periods, HomeTab.YEAR, +1))
        assertEquals(HomeTab.MONTH, HomeTabs.neighbour(periods, HomeTab.WEEK, +1))
    }
}
