package app.hued.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import app.hued.data.SettingsStore
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import app.hued.ui.share.ShareCardRenderer
import app.hued.util.toComposeColor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one place the device wallpaper is set, so every route to it — "use as wallpaper" on a share
 * card, and the weekly wallpaper kept up to date in the background — puts it on the screen chosen
 * in settings.
 */
@Singleton
class WallpaperUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val paletteRepository: PaletteRepository,
    private val settingsProvider: SettingsStore,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Keeps the wallpaper on the newest weekly palette, when the user has asked for that. Called
     * whenever palettes may have changed — after every processing run that changed something,
     * each time the app comes to the front, and by the Monday worker. It does nothing unless the
     * palette, the target or the band style differs from what was last applied.
     *
     * @return true when a wallpaper was set by this call.
     */
    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        try {
            val settings = settingsProvider.getCurrent()
            if (!settings.wallpaperFollowsWeek) return@withContext false

            val palette = paletteRepository.getLatestPalette(TimePeriod.WEEK).first()
                ?: return@withContext false
            // Everything the picture is drawn from. If any of it differs from what was last
            // applied — new photos shifted a colour or how much of the week it took up, a new
            // week began, a setting changed — the wallpaper is set again.
            val shares = if (settings.weightedBands) palette.colorWeights.orEmpty() else ""
            val key = "${settings.wallpaperTarget.name}|${settings.wallpaperStyle.name}|${palette.startDate}|${palette.colors}|$shares"
            if (key == settingsProvider.lastAppliedWallpaper()) return@withContext false

            val colors = json.decodeFromString<List<String>>(palette.colors).map { it.toComposeColor() }
            if (colors.isEmpty()) return@withContext false
            val weights = if (settings.weightedBands) {
                palette.colorWeights?.let { runCatching { json.decodeFromString<List<Float>>(it) }.getOrNull() }.orEmpty()
            } else {
                emptyList()
            }

            val bitmap = ShareCardRenderer.renderWallpaper(context, colors, weights, settings.wallpaperStyle)
            val outcome = set(bitmap, settings.wallpaperTarget)
            bitmap.recycle()
            if (outcome == WallpaperOutcome.FAILED) return@withContext false
            // Remembered even when it had to go on both screens: trying the single screen again
            // on every refresh would only fail again.
            settingsProvider.setLastAppliedWallpaper(key)
            true
        } catch (e: Exception) {
            Log.w("WallpaperUpdater", "Could not update the wallpaper", e)
            false
        }
    }

    /** Sets [bitmap] as the wallpaper on the screen chosen in settings, now. */
    suspend fun apply(bitmap: Bitmap): WallpaperOutcome = withContext(Dispatchers.IO) {
        try {
            set(bitmap, settingsProvider.getCurrent().wallpaperTarget)
        } catch (e: Exception) {
            Log.w("WallpaperUpdater", "Could not set the wallpaper", e)
            WallpaperOutcome.FAILED
        }
    }

    private suspend fun set(bitmap: Bitmap, target: WallpaperTarget): WallpaperOutcome {
        val manager = WallpaperManager.getInstance(context)
        if (!manager.isWallpaperSupported || !manager.isSetWallpaperAllowed) return WallpaperOutcome.FAILED
        // Name the whole image as the part to show. Left to itself the system picks its own
        // crop, which can zoom in and push the outer colours off screen.
        val whole = Rect(0, 0, bitmap.width, bitmap.height)
        val outcome = applyWallpaper(target) { flags -> manager.setBitmap(bitmap, whole, true, flags) }
        // Settings says so when this phone turned out not to set one screen on its own.
        when (outcome) {
            WallpaperOutcome.APPLIED_TO_BOTH -> settingsProvider.setSingleScreenWallpaperUnsupported(true)
            WallpaperOutcome.APPLIED -> if (target != WallpaperTarget.BOTH) {
                settingsProvider.setSingleScreenWallpaperUnsupported(false)
            }
            WallpaperOutcome.FAILED -> Unit
        }
        return outcome
    }
}
