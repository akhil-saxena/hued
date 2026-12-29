package app.hued.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class DevToolsSettings(
    val paletteDepth: Int = 5,
    val weightedBands: Boolean = false,
    val autoWallpaper: AutoWallpaper = AutoWallpaper.OFF,
)

/** Whether, and where, the device wallpaper follows the newest weekly palette. */
enum class AutoWallpaper { OFF, LOCK_SCREEN, LOCK_AND_HOME }

val Context.devToolsDataStore by preferencesDataStore(name = "dev_tools")
val PALETTE_DEPTH = intPreferencesKey("palette_depth")
val WEIGHTED_BANDS = booleanPreferencesKey("weighted_bands")
val AUTO_WALLPAPER = intPreferencesKey("auto_wallpaper")
// What the wallpaper was last set from, so the same palette is never applied twice.
val WALLPAPER_APPLIED = stringPreferencesKey("wallpaper_applied")

@Singleton
class DevToolsSettingsProvider @Inject constructor(
    private val context: Context,
) {
    val settingsFlow: Flow<DevToolsSettings> = context.devToolsDataStore.data.map { prefs ->
        DevToolsSettings(
            paletteDepth = prefs[PALETTE_DEPTH] ?: 5,
            weightedBands = prefs[WEIGHTED_BANDS] ?: false,
            autoWallpaper = AutoWallpaper.entries.getOrElse(prefs[AUTO_WALLPAPER] ?: 0) { AutoWallpaper.OFF },
        )
    }

    suspend fun getCurrent(): DevToolsSettings = settingsFlow.first()

    suspend fun setPaletteDepth(value: Int) {
        context.devToolsDataStore.edit { it[PALETTE_DEPTH] = value }
    }

    suspend fun setAutoWallpaper(value: AutoWallpaper) {
        context.devToolsDataStore.edit {
            it[AUTO_WALLPAPER] = value.ordinal
            // Forget what was applied when switching off: the wallpaper may be changed by hand
            // meanwhile, and switching back on should always put the palette up again.
            if (value == AutoWallpaper.OFF) it.remove(WALLPAPER_APPLIED)
        }
    }

    suspend fun lastAppliedWallpaper(): String? = context.devToolsDataStore.data.first()[WALLPAPER_APPLIED]

    suspend fun setLastAppliedWallpaper(key: String) {
        context.devToolsDataStore.edit { it[WALLPAPER_APPLIED] = key }
    }

    suspend fun setWeightedBands(value: Boolean) {
        context.devToolsDataStore.edit { it[WEIGHTED_BANDS] = value }
    }
}
