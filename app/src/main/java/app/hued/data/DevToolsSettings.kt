package app.hued.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.hued.processing.ProcessingNotes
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

// Photos that could not be read. They are not tried again on every launch.
val UNREADABLE_PHOTOS = stringSetPreferencesKey("unreadable_photos")
// Set while photos have been read or removed but their palettes not yet rebuilt.
val PALETTES_STALE = booleanPreferencesKey("palettes_stale")
// The photo library's change counter when it was last looked through.
val LIBRARY_GENERATION = longPreferencesKey("library_generation")
// The junk-folder defaults are added once, not every time the list happens to be empty.
val DEFAULT_EXCLUSIONS_ADDED = booleanPreferencesKey("default_exclusions_added")

@Singleton
class DevToolsSettingsProvider @Inject constructor(
    private val context: Context,
) : ProcessingNotes {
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

    override suspend fun paletteDepth(): Int = getCurrent().paletteDepth

    override suspend fun unreadablePhotos(): Set<String> =
        context.devToolsDataStore.data.first()[UNREADABLE_PHOTOS].orEmpty()

    override suspend fun addUnreadablePhotos(uris: Set<String>) {
        if (uris.isEmpty()) return
        context.devToolsDataStore.edit { it[UNREADABLE_PHOTOS] = it[UNREADABLE_PHOTOS].orEmpty() + uris }
    }

    override suspend fun clearUnreadablePhotos() {
        context.devToolsDataStore.edit { it.remove(UNREADABLE_PHOTOS) }
    }

    override suspend fun palettesStale(): Boolean =
        context.devToolsDataStore.data.first()[PALETTES_STALE] ?: false

    override suspend fun setPalettesStale(stale: Boolean) {
        context.devToolsDataStore.edit { it[PALETTES_STALE] = stale }
    }

    override suspend fun defaultExclusionsAdded(): Boolean =
        context.devToolsDataStore.data.first()[DEFAULT_EXCLUSIONS_ADDED] ?: false

    override suspend fun setDefaultExclusionsAdded() {
        context.devToolsDataStore.edit { it[DEFAULT_EXCLUSIONS_ADDED] = true }
    }

    suspend fun lastLibraryGeneration(): Long? = context.devToolsDataStore.data.first()[LIBRARY_GENERATION]

    suspend fun setLastLibraryGeneration(generation: Long) {
        context.devToolsDataStore.edit { it[LIBRARY_GENERATION] = generation }
    }
}
