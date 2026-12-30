package app.hued.ui.main

/** The screens of the app. Home is the bottom of every stack. */
enum class Screen { HOME, BROWSE, NEW_COLLECTION, INSIGHTS, RECAP, SETTINGS, PHOTO_ACCESS, DEV_TOOLS }

/**
 * Where the user is, as the path that led there: home first, the screen on show last. "Back"
 * always takes off the last step and nothing else, so it returns to exactly where the user came
 * from — settings from photo access when it was opened from settings, home when it was opened
 * from home — and leaves the app only from home.
 *
 * Pure functions on a list, so the rules can be unit tested and the list can be saved.
 */
object NavStack {

    val start: List<Screen> = listOf(Screen.HOME)

    /** The screen on show. */
    fun current(stack: List<Screen>): Screen = stack.lastOrNull() ?: Screen.HOME

    /**
     * Goes to [screen]. If it is already somewhere on the path, the path is cut back to it
     * rather than grown: settings > photo access > settings is settings again, not three deep.
     */
    fun open(stack: List<Screen>, screen: Screen): List<Screen> {
        val clean = restore(stack)
        val at = clean.indexOf(screen)
        return if (at >= 0) clean.subList(0, at + 1) else clean + screen
    }

    /** One step up, or null when already at home: the app is left. */
    fun back(stack: List<Screen>): List<Screen>? {
        val clean = restore(stack)
        return if (clean.size <= 1) null else clean.dropLast(1)
    }

    /** Straight back to home, dropping everything above it. */
    fun home(): List<Screen> = start

    /**
     * Makes a saved path safe to use: it starts at home, holds each screen once, and is never
     * empty. Anything else (a path saved by another version, or damaged) is repaired, not trusted.
     */
    fun restore(saved: List<Screen>): List<Screen> {
        val path = mutableListOf(Screen.HOME)
        saved.forEach { if (it !in path) path += it }
        return path
    }

    /** The same, from the names a path is saved as. Names this version does not know are dropped. */
    fun restoreNames(names: List<String>): List<Screen> =
        restore(names.mapNotNull { name -> Screen.entries.firstOrNull { it.name == name } })
}

/**
 * The period to show when the app comes back, from the name it was saved under. Anything this
 * version does not know (nothing saved, or a period that no longer exists) is the week.
 */
fun savedPeriod(name: String?): app.hued.data.model.TimePeriod =
    app.hued.data.model.TimePeriod.entries.firstOrNull { it.name == name } ?: app.hued.data.model.TimePeriod.WEEK
