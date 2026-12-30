package app.hued.widget

import app.hued.data.model.TimePeriod
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WidgetOptionsTest {

    @Test
    fun `a widget that was never set up is the widget as it always was`() {
        assertEquals(WidgetOptions(), WidgetOptions.from(null, null, null, null))
        assertEquals(WidgetOptions(period = null, showCaption = true, showWordmark = true, theme = WidgetTheme.AUTO), WidgetOptions())
    }

    @Test
    fun `stored choices are read back`() {
        assertEquals(
            WidgetOptions(TimePeriod.YEAR, showCaption = false, showWordmark = false, theme = WidgetTheme.DARK),
            WidgetOptions.from("YEAR", false, false, "DARK"),
        )
    }

    @Test
    fun `values this version does not know fall back to the defaults`() {
        assertEquals(WidgetOptions(), WidgetOptions.from("SEASON", null, null, "SEPIA"))
    }

    @Test
    fun `auto follows the system, light and dark do not`() {
        assertTrue(WidgetOptions(theme = WidgetTheme.AUTO).isDark(systemDark = true))
        assertFalse(WidgetOptions(theme = WidgetTheme.AUTO).isDark(systemDark = false))
        assertFalse(WidgetOptions(theme = WidgetTheme.LIGHT).isDark(systemDark = true))
        assertTrue(WidgetOptions(theme = WidgetTheme.DARK).isDark(systemDark = false))
    }
}
