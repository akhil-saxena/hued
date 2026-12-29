package app.hued.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.util.Log
import app.hued.data.AutoWallpaper
import app.hued.data.DevToolsSettingsProvider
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
 * Keeps the device wallpaper on the newest weekly palette, when the user has asked for that in
 * settings. Called whenever palettes may have changed; it does nothing unless the palette, the
 * target or the band style differs from what was last applied.
 */
@Singleton
class WallpaperUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val paletteRepository: PaletteRepository,
    private val settingsProvider: DevToolsSettingsProvider,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** @return true when a wallpaper was set by this call. */
    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        try {
            val settings = settingsProvider.getCurrent()
            val target = settings.autoWallpaper
            if (target == AutoWallpaper.OFF) return@withContext false

            val palette = paletteRepository.getLatestPalette(TimePeriod.WEEK).first()
                ?: return@withContext false
            val key = "${target.name}|${palette.startDate}|${palette.colors}|${settings.weightedBands}"
            if (key == settingsProvider.lastAppliedWallpaper()) return@withContext false

            val colors = json.decodeFromString<List<String>>(palette.colors).map { it.toComposeColor() }
            if (colors.isEmpty()) return@withContext false
            val weights = if (settings.weightedBands) {
                palette.colorWeights?.let { runCatching { json.decodeFromString<List<Float>>(it) }.getOrNull() }.orEmpty()
            } else {
                emptyList()
            }

            val manager = WallpaperManager.getInstance(context)
            val bitmap = ShareCardRenderer.renderWallpaper(context, colors, weights)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val where = when (target) {
                    AutoWallpaper.LOCK_AND_HOME -> WallpaperManager.FLAG_LOCK or WallpaperManager.FLAG_SYSTEM
                    else -> WallpaperManager.FLAG_LOCK
                }
                // Name the whole image as the part to show. Left to itself the system picks its own
                // crop, which can zoom in and push the outer colours off screen.
                manager.setBitmap(bitmap, Rect(0, 0, bitmap.width, bitmap.height), true, where)
            } else {
                // Android 6 has one wallpaper for both screens, so "lock screen only" can't be
                // honoured there; leave the wallpaper alone rather than change the home screen.
                if (target != AutoWallpaper.LOCK_AND_HOME) return@withContext false
                manager.setBitmap(bitmap)
            }
            bitmap.recycle()
            settingsProvider.setLastAppliedWallpaper(key)
            true
        } catch (e: Exception) {
            Log.w("WallpaperUpdater", "Could not update the wallpaper", e)
            false
        }
    }
}
