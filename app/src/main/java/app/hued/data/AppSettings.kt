package app.hued.data

import app.hued.data.backup.BackupSettings
import app.hued.notification.NotePreferences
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
// Set while photos have been read or removed but their palettes not yet rebuilt.
val PALETTES_STALE = booleanPreferencesKey("palettes_stale")
// Which notes to send, and the last month and year one was sent for.
val NOTES_WEEKLY = booleanPreferencesKey("notes_weekly")
val NOTES_MONTHLY = booleanPreferencesKey("notes_monthly")
val NOTES_YEARLY = booleanPreferencesKey("notes_yearly")
val LAST_MONTH_NOTED = stringPreferencesKey("last_month_noted")
val LAST_YEAR_NOTED = intPreferencesKey("last_year_noted")
// What a share card carries, remembered from one share to the next.
val SHARE_SHOW_DATE = booleanPreferencesKey("share_show_date")
val SHARE_SHOW_LINE = booleanPreferencesKey("share_show_line")
val SHARE_SHOW_NAMES = booleanPreferencesKey("share_show_names")
val SHARE_SHOW_WORDMARK = booleanPreferencesKey("share_show_wordmark")
val SHARE_NOTE = stringPreferencesKey("share_note")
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
        context.settingsDataStore.data.first()[PALETTES_STALE] ?: false

    override suspend fun setPalettesStale(stale: Boolean) {
        context.settingsDataStore.edit { it[PALETTES_STALE] = stale }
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
            note = prefs[SHARE_NOTE].orEmpty(),
        )
    }

    suspend fun setShareOptions(options: ShareOptions) {
        context.settingsDataStore.edit {
            it[SHARE_SHOW_DATE] = options.showDate
            it[SHARE_SHOW_LINE] = options.showLine
            it[SHARE_SHOW_NAMES] = options.showNames
            it[SHARE_SHOW_WORDMARK] = options.showWordmark
            it[SHARE_NOTE] = options.note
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

    suspend fun lastMonthNoted(): String? = context.settingsDataStore.data.first()[LAST_MONTH_NOTED]

    suspend fun setLastMonthNoted(month: String) {
        context.settingsDataStore.edit { it[LAST_MONTH_NOTED] = month }
    }

    suspend fun lastYearNoted(): Int? = context.settingsDataStore.data.first()[LAST_YEAR_NOTED]

    suspend fun setLastYearNoted(year: Int) {
        context.settingsDataStore.edit { it[LAST_YEAR_NOTED] = year }
    }

    /** The settings that go into a backup file. */
    suspend fun backup(): BackupSettings {
        val current = getCurrent()
        val notes = notePreferences()
        return BackupSettings(
            paletteDepth = current.paletteDepth,
            weightedBands = current.weightedBands,
            wallpaperFollowsWeek = current.wallpaperFollowsWeek,
            wallpaperTarget = current.wallpaperTarget.name,
            wallpaperStyle = current.wallpaperStyle.name,
            notesWeekly = notes.weekly,
            notesMonthly = notes.monthly,
            notesYearly = notes.yearly,
        )
    }

    /** Takes settings from a backup file. Anything it does not recognise falls back to the default. */
    suspend fun restore(saved: BackupSettings) {
        context.settingsDataStore.edit {
            it[PALETTE_DEPTH] = saved.paletteDepth.coerceIn(3, 15)
            it[WEIGHTED_BANDS] = saved.weightedBands
            it[WALLPAPER_FOLLOWS_WEEK] = saved.wallpaperFollowsWeek
            it[WALLPAPER_TARGET] = (WallpaperTarget.entries.firstOrNull { t -> t.name == saved.wallpaperTarget } ?: WallpaperTarget.BOTH).name
            it[WALLPAPER_STYLE] = (WallpaperStyle.entries.firstOrNull { s -> s.name == saved.wallpaperStyle } ?: WallpaperStyle.STRIPES).name
            it[NOTES_WEEKLY] = saved.notesWeekly
            it[NOTES_MONTHLY] = saved.notesMonthly
            it[NOTES_YEARLY] = saved.notesYearly
            // The wallpaper is applied afresh for the restored palettes.
            it.remove(WALLPAPER_APPLIED)
        }
    }
}
