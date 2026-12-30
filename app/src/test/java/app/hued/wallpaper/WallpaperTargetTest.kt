package app.hued.wallpaper

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WallpaperTargetTest {

    @Test
    fun `each target maps to the system's flags`() {
        // WallpaperManager.FLAG_SYSTEM is 1 and FLAG_LOCK is 2.
        assertEquals(1, WallpaperTarget.HOME.flags)
        assertEquals(2, WallpaperTarget.LOCK.flags)
        assertEquals(3, WallpaperTarget.BOTH.flags)
    }

    @Test
    fun `people who never chose keep what the app did before`() {
        assertEquals(WallpaperTarget.BOTH, WallpaperTarget.defaultFor(null)) // new install
        assertEquals(WallpaperTarget.BOTH, WallpaperTarget.defaultFor(0)) // weekly wallpaper off
        assertEquals(WallpaperTarget.LOCK, WallpaperTarget.defaultFor(1)) // weekly, lock screen
        assertEquals(WallpaperTarget.BOTH, WallpaperTarget.defaultFor(2)) // weekly, both
    }

    @Test
    fun `the chosen screen is set and nothing else`() {
        val calls = mutableListOf<Int>()
        val outcome = applyWallpaper(WallpaperTarget.LOCK) { flags -> calls += flags; 7 }

        assertEquals(WallpaperOutcome.APPLIED, outcome)
        assertEquals(listOf(2), calls)
    }

    @Test
    fun `a phone that throws for one screen gets both, and that is reported`() {
        val calls = mutableListOf<Int>()
        val outcome = applyWallpaper(WallpaperTarget.LOCK) { flags ->
            calls += flags
            if (flags == 3) 7 else throw IllegalArgumentException("lock screen wallpaper not supported")
        }

        assertEquals(WallpaperOutcome.APPLIED_TO_BOTH, outcome)
        assertEquals(listOf(2, 3), calls)
    }

    @Test
    fun `a phone that reports failure for one screen gets both too`() {
        val outcome = applyWallpaper(WallpaperTarget.HOME) { flags -> if (flags == 3) 7 else 0 }
        assertEquals(WallpaperOutcome.APPLIED_TO_BOTH, outcome)
    }

    @Test
    fun `when nothing works it fails once, without trying both twice`() {
        val calls = mutableListOf<Int>()
        val outcome = applyWallpaper(WallpaperTarget.BOTH) { flags -> calls += flags; 0 }

        assertEquals(WallpaperOutcome.FAILED, outcome)
        assertEquals(listOf(3), calls)
    }
}
