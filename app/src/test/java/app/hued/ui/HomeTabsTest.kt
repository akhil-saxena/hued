package app.hued.ui

import app.hued.data.model.TimePeriod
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
    fun `deleting the last collection while on its tab falls back, once loading is done`() {
        assertTrue(HomeTabs.lostCollections(onCollections = true, loaded = true, collectionCount = 0))
        assertFalse(HomeTabs.lostCollections(onCollections = true, loaded = true, collectionCount = 1))
        assertFalse(HomeTabs.lostCollections(onCollections = false, loaded = true, collectionCount = 0))
        // Still reading them from storage: an empty list is not yet "none".
        assertFalse(HomeTabs.lostCollections(onCollections = true, loaded = false, collectionCount = 0))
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
