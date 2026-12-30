package app.hued.widget

import app.hued.data.model.TimePeriod

/** Whether a widget follows the system's light or dark setting, or is fixed to one. */
enum class WidgetTheme { AUTO, LIGHT, DARK }

/**
 * How one placed widget is set up. Every field has a default, and the defaults are the widget as
 * it was before it could be set up — so widgets placed earlier look the same until changed.
 */
data class WidgetOptions(
    /** Which palette to show. Null: the one this kind of widget was made for. */
    val period: TimePeriod? = null,
    val showCaption: Boolean = true,
    val showWordmark: Boolean = true,
    val theme: WidgetTheme = WidgetTheme.AUTO,
) {
    fun isDark(systemDark: Boolean): Boolean = when (theme) {
        WidgetTheme.AUTO -> systemDark
        WidgetTheme.LIGHT -> false
        WidgetTheme.DARK -> true
    }

    companion object {
        const val KEY_PERIOD = "period"
        const val KEY_CAPTION = "caption"
        const val KEY_WORDMARK = "wordmark"
        const val KEY_THEME = "theme"

        /** Reads stored values. Anything missing or unrecognised falls back to its default. */
        fun from(period: String?, caption: Boolean?, wordmark: Boolean?, theme: String?): WidgetOptions =
            WidgetOptions(
                period = TimePeriod.entries.firstOrNull { it.name == period },
                showCaption = caption ?: true,
                showWordmark = wordmark ?: true,
                theme = WidgetTheme.entries.firstOrNull { it.name == theme } ?: WidgetTheme.AUTO,
            )
    }
}
