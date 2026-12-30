package app.hued.data

import app.hued.notification.NotePreferences
import app.hued.notification.Noted
import app.hued.notification.RecapNotes
import java.time.LocalDate
import app.hued.wallpaper.WallpaperStyle
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.hued.processing.ProcessingNotes
import app.hued.ui.share.ShareOptions
import app.hued.wallpaper.WallpaperTarget
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class AppSettings(
    val paletteDepth: Int = 5,
    val weightedBands: Boolean = false,
    // Whether the device wallpaper follows the newest weekly palette…
    val wallpaperFollowsWeek: Boolean = false,
    // …and which screen a wallpaper goes on, for that and for "use as wallpaper".
    val wallpaperTarget: WallpaperTarget = WallpaperTarget.BOTH,
    // How the palette is laid out as a wallpaper.
    val wallpaperStyle: WallpaperStyle = WallpaperStyle.STRIPES,
    // This phone refused to set one screen on its own, so wallpapers go on both.
    val singleScreenWallpaperUnsupported: Boolean = false,
)

// The file keeps its first name, from when these were developer options: renaming it would
// lose everyone's settings.
val Context.settingsDataStore by preferencesDataStore(name = "dev_tools")
val PALETTE_DEPTH = intPreferencesKey("palette_depth")
val WEIGHTED_BANDS = booleanPreferencesKey("weighted_bands")
// The old three-way wallpaper setting (0 off, 1 lock screen, 2 both). Still read, so people who
// set it keep what they chose until they change one of the two settings that replaced it.
val LEGACY_AUTO_WALLPAPER = intPreferencesKey("auto_wallpaper")
val WALLPAPER_FOLLOWS_WEEK = booleanPreferencesKey("wallpaper_follows_week")
val WALLPAPER_TARGET = stringPreferencesKey("wallpaper_target")
val WALLPAPER_STYLE = stringPreferencesKey("wallpaper_style")
val WALLPAPER_SINGLE_SCREEN_UNSUPPORTED = booleanPreferencesKey("wallpaper_single_screen_unsupported")
// What the wallpaper was last set from, so the same palette is never applied twice.
val WALLPAPER_APPLIED = stringPreferencesKey("wallpaper_applied")

// Photos that could not be read. They are not tried again on every launch.
val UNREADABLE_PHOTOS = stringSetPreferencesKey("unreadable_photos")
// The storage volumes photos have been read from.
val KNOWN_VOLUMES = stringSetPreferencesKey("known_volumes")
// Set while photos have been read or removed but their palettes not yet rebuilt.
val PALETTES_STALE = booleanPreferencesKey("palettes_stale")
// Which notes to send, and the last month and year one was sent for.
val NOTES_WEEKLY = booleanPreferencesKey("notes_weekly")
val NOTES_MONTHLY = booleanPreferencesKey("notes_monthly")
val NOTES_YEARLY = booleanPreferencesKey("notes_yearly")
val LAST_WEEK_NOTED = longPreferencesKey("last_week_noted")
val LAST_MONTH_NOTED = stringPreferencesKey("last_month_noted")
val LAST_YEAR_NOTED = intPreferencesKey("last_year_noted")
// What a share card carries, remembered from one share to the next.
val SHARE_SHOW_DATE = booleanPreferencesKey("share_show_date")
val SHARE_SHOW_LINE = booleanPreferencesKey("share_show_line")
val SHARE_SHOW_NAMES = booleanPreferencesKey("share_show_names")
val SHARE_SHOW_WORDMARK = booleanPreferencesKey("share_show_wordmark")
// No longer kept: a line of one's own belongs to one card. Named so that old ones are cleared.
val SHARE_NOTE = stringPreferencesKey("share_note")
// How far back palettes were last built (see PeriodPlanner.everything). Raised when that reaches
// further, so that palettes made by an earlier version are filled in, once.
val PALETTES_REACH = intPreferencesKey("palettes_reach")
private const val CURRENT_PALETTES_REACH = 1
// The photo library's change counter when it was last looked through.
val LIBRARY_GENERATION = longPreferencesKey("library_generation")
// The junk-folder defaults are added once, not every time the list happens to be empty.
val DEFAULT_EXCLUSIONS_ADDED = booleanPreferencesKey("default_exclusions_added")

@Singleton
class SettingsStore @Inject constructor(
    private val context: Context,
) : ProcessingNotes {
    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            paletteDepth = prefs[PALETTE_DEPTH] ?: 5,
            weightedBands = prefs[WEIGHTED_BANDS] ?: false,
            wallpaperFollowsWeek = prefs[WALLPAPER_FOLLOWS_WEEK] ?: ((prefs[LEGACY_AUTO_WALLPAPER] ?: 0) != 0),
            wallpaperTarget = WallpaperTarget.entries.firstOrNull { it.name == prefs[WALLPAPER_TARGET] }
                ?: WallpaperTarget.defaultFor(prefs[LEGACY_AUTO_WALLPAPER]),
            wallpaperStyle = WallpaperStyle.entries.firstOrNull { it.name == prefs[WALLPAPER_STYLE] }
                ?: WallpaperStyle.STRIPES,
            singleScreenWallpaperUnsupported = prefs[WALLPAPER_SINGLE_SCREEN_UNSUPPORTED] ?: false,
        )
    }

    suspend fun getCurrent(): AppSettings = settingsFlow.first()

    suspend fun setPaletteDepth(value: Int) {
        context.settingsDataStore.edit { it[PALETTE_DEPTH] = value }
    }

    suspend fun setWallpaperFollowsWeek(follows: Boolean) {
        context.settingsDataStore.edit {
            it[WALLPAPER_FOLLOWS_WEEK] = follows
            // Forget what was applied when switching off: the wallpaper may be changed by hand
            // meanwhile, and switching back on should always put the palette up again.
            if (!follows) it.remove(WALLPAPER_APPLIED)
        }
    }

    suspend fun setWallpaperTarget(target: WallpaperTarget) {
        context.settingsDataStore.edit { it[WALLPAPER_TARGET] = target.name }
    }

    suspend fun setWallpaperStyle(style: WallpaperStyle) {
        context.settingsDataStore.edit { it[WALLPAPER_STYLE] = style.name }
    }

    suspend fun setSingleScreenWallpaperUnsupported(unsupported: Boolean) {
        context.settingsDataStore.edit { it[WALLPAPER_SINGLE_SCREEN_UNSUPPORTED] = unsupported }
    }

    suspend fun lastAppliedWallpaper(): String? = context.settingsDataStore.data.first()[WALLPAPER_APPLIED]

    suspend fun setLastAppliedWallpaper(key: String) {
        context.settingsDataStore.edit { it[WALLPAPER_APPLIED] = key }
    }

    suspend fun setWeightedBands(value: Boolean) {
        context.settingsDataStore.edit { it[WEIGHTED_BANDS] = value }
    }

    override suspend fun paletteDepth(): Int = getCurrent().paletteDepth

    override suspend fun unreadablePhotos(): Set<String> =
        context.settingsDataStore.data.first()[UNREADABLE_PHOTOS].orEmpty()

    override suspend fun addUnreadablePhotos(uris: Set<String>) {
        if (uris.isEmpty()) return
        context.settingsDataStore.edit { it[UNREADABLE_PHOTOS] = it[UNREADABLE_PHOTOS].orEmpty() + uris }
    }

    override suspend fun clearUnreadablePhotos() {
        context.settingsDataStore.edit { it.remove(UNREADABLE_PHOTOS) }
    }

    override suspend fun palettesStale(): Boolean =
        context.settingsDataStore.data.first().let { prefs ->
            prefs[PALETTES_STALE] ?: false || (prefs[PALETTES_REACH] ?: 0) < CURRENT_PALETTES_REACH
        }

    override suspend fun setPalettesStale(stale: Boolean) {
        context.settingsDataStore.edit {
            it[PALETTES_STALE] = stale
            if (!stale) it[PALETTES_REACH] = CURRENT_PALETTES_REACH
        }
    }

    override suspend fun knownVolumes(): Set<String> =
        context.settingsDataStore.data.first()[KNOWN_VOLUMES].orEmpty()

    override suspend fun setKnownVolumes(volumes: Set<String>) {
        context.settingsDataStore.edit { it[KNOWN_VOLUMES] = volumes }
    }

    override suspend fun defaultExclusionsAdded(): Boolean =
        context.settingsDataStore.data.first()[DEFAULT_EXCLUSIONS_ADDED] ?: false

    override suspend fun setDefaultExclusionsAdded() {
        context.settingsDataStore.edit { it[DEFAULT_EXCLUSIONS_ADDED] = true }
    }

    suspend fun lastLibraryGeneration(): Long? = context.settingsDataStore.data.first()[LIBRARY_GENERATION]

    suspend fun setLastLibraryGeneration(generation: Long) {
        context.settingsDataStore.edit { it[LIBRARY_GENERATION] = generation }
    }

    val shareOptionsFlow: Flow<ShareOptions> = context.settingsDataStore.data.map { prefs ->
        ShareOptions(
            showDate = prefs[SHARE_SHOW_DATE] ?: true,
            showLine = prefs[SHARE_SHOW_LINE] ?: true,
            showNames = prefs[SHARE_SHOW_NAMES] ?: true,
            showWordmark = prefs[SHARE_SHOW_WORDMARK] ?: true,
        )
    }

    suspend fun setShareOptions(options: ShareOptions) {
        context.settingsDataStore.edit {
            it[SHARE_SHOW_DATE] = options.showDate
            it[SHARE_SHOW_LINE] = options.showLine
            it[SHARE_SHOW_NAMES] = options.showNames
            it[SHARE_SHOW_WORDMARK] = options.showWordmark
            it.remove(SHARE_NOTE)
        }
    }

    val notePreferencesFlow: Flow<NotePreferences> = context.settingsDataStore.data.map { prefs ->
        NotePreferences(
            weekly = prefs[NOTES_WEEKLY] ?: true,
            monthly = prefs[NOTES_MONTHLY] ?: false,
            yearly = prefs[NOTES_YEARLY] ?: false,
        )
    }

    suspend fun notePreferences(): NotePreferences = notePreferencesFlow.first()

    suspend fun setNotePreferences(preferences: NotePreferences) {
        context.settingsDataStore.edit {
            it[NOTES_WEEKLY] = preferences.weekly
            it[NOTES_MONTHLY] = preferences.monthly
            it[NOTES_YEARLY] = preferences.yearly
        }
    }

    suspend fun noted(): Noted {
        val prefs = context.settingsDataStore.data.first()
        return Noted(prefs[LAST_WEEK_NOTED], prefs[LAST_MONTH_NOTED], prefs[LAST_YEAR_NOTED])
    }

    suspend fun setNoted(noted: Noted) {
        context.settingsDataStore.edit { prefs ->
            noted.week?.let { prefs[LAST_WEEK_NOTED] = it }
            noted.month?.let { prefs[LAST_MONTH_NOTED] = it }
            noted.year?.let { prefs[LAST_YEAR_NOTED] = it }
        }
    }

    /** Photos given for the first time: the week before is not news, so the first note is the next one. */
    suspend fun skipClosedWeek(today: LocalDate = LocalDate.now()) {
        context.settingsDataStore.edit { prefs ->
            if (prefs[LAST_WEEK_NOTED] == null) prefs[LAST_WEEK_NOTED] = RecapNotes.closedWeek(today).toEpochDay()
        }
    }
}
