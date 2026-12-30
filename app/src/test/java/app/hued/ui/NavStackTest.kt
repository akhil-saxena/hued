package app.hued.ui

import app.hued.ui.main.NavStack
import app.hued.ui.main.Screen
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NavStackTest {

    private fun path(vararg screens: Screen) = screens.toList()
    private fun opened(vararg screens: Screen) = screens.fold(NavStack.start, NavStack::open)

    @Test
    fun `back from home leaves the app, and only from home`() {
        assertNull(NavStack.back(NavStack.start))
        Screen.entries.filter { it != Screen.HOME }.forEach { screen ->
            assertEquals(NavStack.start, NavStack.back(opened(screen)), "back from $screen")
        }
    }

    @Test
    fun `back goes exactly one step up, however deep`() {
        val deep = opened(Screen.SETTINGS, Screen.PHOTO_ACCESS)
        assertEquals(path(Screen.HOME, Screen.SETTINGS), NavStack.back(deep))
        assertEquals(NavStack.start, NavStack.back(NavStack.back(deep)!!))
        assertEquals(path(Screen.HOME, Screen.SETTINGS), NavStack.back(opened(Screen.SETTINGS, Screen.DEV_TOOLS)))
    }

    @Test
    fun `photo access goes back to wherever it was opened from`() {
        assertEquals(Screen.SETTINGS, NavStack.current(NavStack.back(opened(Screen.SETTINGS, Screen.PHOTO_ACCESS))!!))
        assertEquals(Screen.HOME, NavStack.current(NavStack.back(opened(Screen.PHOTO_ACCESS))!!))
    }

    @Test
    fun `browse, collections and a colour found from a collection unwind in order`() {
        val collections = opened(Screen.BROWSE, Screen.COLLECTIONS)
        assertEquals(Screen.BROWSE, NavStack.current(NavStack.back(collections)!!))
        // "find weeks" from a collection goes to browse, which is already on the path.
        assertEquals(path(Screen.HOME, Screen.BROWSE), NavStack.open(collections, Screen.BROWSE))
        // The recap opened from insights returns to insights.
        assertEquals(Screen.INSIGHTS, NavStack.current(NavStack.back(opened(Screen.INSIGHTS, Screen.RECAP))!!))
    }

    @Test
    fun `opening the screen already on show changes nothing`() {
        assertEquals(opened(Screen.BROWSE), NavStack.open(opened(Screen.BROWSE), Screen.BROWSE))
    }

    @Test
    fun `a saved path is repaired rather than trusted`() {
        assertEquals(NavStack.start, NavStack.restore(emptyList()))
        assertEquals(path(Screen.HOME, Screen.SETTINGS), NavStack.restore(path(Screen.SETTINGS)))
        assertEquals(
            path(Screen.HOME, Screen.BROWSE, Screen.COLLECTIONS),
            NavStack.restore(path(Screen.HOME, Screen.BROWSE, Screen.HOME, Screen.BROWSE, Screen.COLLECTIONS)),
        )
        assertEquals(
            path(Screen.HOME, Screen.SETTINGS),
            NavStack.restoreNames(listOf("HOME", "A_SCREEN_FROM_ANOTHER_VERSION", "SETTINGS")),
        )
    }

    @Test
    fun `the saved period comes back, and anything unknown is the week`() {
        assertEquals(app.hued.data.model.TimePeriod.YEAR, app.hued.ui.main.savedPeriod("YEAR"))
        assertEquals(app.hued.data.model.TimePeriod.WEEK, app.hued.ui.main.savedPeriod(null))
        // Saved by a version that still had seasons.
        assertEquals(app.hued.data.model.TimePeriod.WEEK, app.hued.ui.main.savedPeriod("SEASON"))
    }
}
