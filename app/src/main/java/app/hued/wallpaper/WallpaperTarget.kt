package app.hued.wallpaper

/** Which screen a wallpaper is put on. */
enum class WallpaperTarget {
    HOME,
    LOCK,
    BOTH;

    /** The `which` argument for WallpaperManager.setBitmap. */
    val flags: Int
        get() = when (this) {
            HOME -> FLAG_HOME
            LOCK -> FLAG_LOCK
            BOTH -> FLAG_HOME or FLAG_LOCK
        }

    companion object {
        // WallpaperManager.FLAG_SYSTEM and FLAG_LOCK. Repeated here as plain numbers so the
        // mapping can be unit tested without the Android framework; a test pins them together.
        const val FLAG_HOME = 1
        const val FLAG_LOCK = 2

        /**
         * Where the wallpaper goes for someone who has never chosen. Before this was a setting of
         * its own, the weekly wallpaper went to the lock screen or to both, and "use as wallpaper"
         * always went to both — so that is what each of those people keeps.
         *
         * @param legacyAutoWallpaper the old three-way setting: 0 off, 1 lock screen, 2 both.
         */
        fun defaultFor(legacyAutoWallpaper: Int?): WallpaperTarget =
            if (legacyAutoWallpaper == 1) LOCK else BOTH
    }
}

enum class WallpaperOutcome {
    /** Set on the screen that was asked for. */
    APPLIED,

    /** This phone cannot set one screen on its own, so it was set on both. */
    APPLIED_TO_BOTH,

    FAILED,
}

/**
 * Puts a wallpaper on [target], and if the phone refuses to set that one screen alone — some do,
 * by throwing or by reporting failure — sets both instead and says so, rather than failing quietly.
 *
 * @param set sets the wallpaper for the given flags and returns the system's id for it, or zero on
 * failure (the contract of WallpaperManager.setBitmap).
 */
fun applyWallpaper(target: WallpaperTarget, set: (flags: Int) -> Int): WallpaperOutcome {
    fun attempt(flags: Int): Boolean = try {
        set(flags) != 0
    } catch (e: Exception) {
        false
    }
    return when {
        attempt(target.flags) -> WallpaperOutcome.APPLIED
        target != WallpaperTarget.BOTH && attempt(WallpaperTarget.BOTH.flags) -> WallpaperOutcome.APPLIED_TO_BOTH
        else -> WallpaperOutcome.FAILED
    }
}
