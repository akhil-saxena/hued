package app.hued.ui.main

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hued.R
import app.hued.data.SettingsStore
import app.hued.data.model.ProcessingState
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import app.hued.processing.ColorNamer
import app.hued.processing.GalleryScanner
import app.hued.processing.GalleryProcessor
import app.hued.processing.PhotoAccessManager
import app.hued.processing.ProcessingMode
import app.hued.processing.ProcessingService
import app.hued.util.DateUtils
import app.hued.util.toComposeColor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.LocalDate
import javax.inject.Inject

private val Context.dataStore by preferencesDataStore(name = "hued_prefs")
private val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
private val NOTIFICATION_NUDGE_DONE = booleanPreferencesKey("notification_nudge_done")
private val RECAP_DISMISSED_YEAR = intPreferencesKey("recap_dismissed_year")

// How many matching photos the colour sheet shows at most.
private const val COLOR_SHEET_LIMIT = 60

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val paletteRepository: PaletteRepository,
    private val accessManager: PhotoAccessManager,
    private val galleryScanner: GalleryScanner,
    private val processor: GalleryProcessor,
    private val photoWatch: app.hued.processing.PhotoWatch,
    private val surfaces: app.hued.processing.PaletteSurfaces,
    private val colorNamer: ColorNamer,
    private val settingsStore: SettingsStore,
    private val notificationScheduler: app.hued.notification.NotificationScheduler,
    private val notificationPermissionHelper: app.hued.notification.NotificationPermissionHelper,
    private val colorAggregator: app.hued.processing.ColorAggregator,
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }
    private val _localState = MutableStateFlow(MainUiState())

    private val palettesFlow = _localState
        .map { it.activePeriod }
        .flatMapLatest { period -> paletteRepository.getAllPalettes(period) }

    // What has been done (the checkpoint) and what is being done right now (the progress).
    private val processingFlow = combine(paletteRepository.observeCheckpoint(), processor.progress) { checkpoint, progress ->
        checkpoint to progress
    }
    private val settingsFlow = settingsStore.settingsFlow

    // The settings row shows this. It used to be counted from the list the photo access screen
    // loads, so it read "0 folders" until that screen had been opened.
    private val accessFlow = combine(accessManager.state, accessManager.folderCount) { access, folders ->
        access to folders
    }

    val uiState: StateFlow<MainUiState> = combine(
        _localState,
        accessFlow,
        palettesFlow,
        processingFlow,
        settingsFlow,
    ) { local, (photoAccess, grantedFolderCount), palettes, (checkpoint, progress), settings ->
        val paletteUiList = palettes.map { entity ->
            val hexColors = json.decodeFromString<List<String>>(entity.colors)
            val composeColors = hexColors.map { it.toComposeColor() }
            val names = hexColors.map { colorNamer.getName(it) }
            val date = LocalDate.ofEpochDay(entity.startDate)
            val today = LocalDate.now()
            val label = DateUtils.formatPeriod(local.activePeriod, date)
            val isCurrentPeriod = entity.startDate == DateUtils.startOf(local.activePeriod, today).toEpochDay()
            val weights = entity.colorWeights?.let {
                try {
                    json.decodeFromString<List<Float>>(it)
                } catch (e: Exception) {
                    android.util.Log.w("MainViewModel", "Failed to decode colorWeights for palette ${entity.id}", e)
                    emptyList()
                }
            } ?: emptyList()

            PeriodPaletteUi(
                id = entity.id,
                periodLabel = label,
                colors = composeColors,
                colorNames = names,
                hexCodes = hexColors.map { it.uppercase() },
                colorWeights = weights,
                poeticDescription = entity.poeticDescription,
                photoCount = entity.photoCount,
                dominantColorName = colorNamer.getName(entity.dominantColor),
                favoriteColor = colorNamer.getName(entity.dominantColor),
                isCurrentPeriod = isCurrentPeriod,
                startEpochDay = entity.startDate,
                endEpochDay = entity.endDate,
            )
        }

        val processingState = resolveProcessingState(progress, checkpoint, requested = local.processingState)

        val current = paletteUiList.firstOrNull()
        val currentEntity = palettes.firstOrNull()
        val delight = if (current != null && currentEntity != null) {
            detectDelight(current.colors, LocalDate.ofEpochDay(currentEntity.startDate), local.activePeriod)
        } else {
            null
        }

        local.copy(
            photoAccess = photoAccess,
            grantedFolderCount = grantedFolderCount,
            processingState = processingState,
            useWeightedBands = settings.weightedBands,
            currentPalette = current,
            history = paletteUiList.drop(1),
            delightMessage = delight,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainUiState())

    init {
        viewModelScope.launch {
            val prefs = context.dataStore.data.first()
            val onboarded = prefs[ONBOARDING_COMPLETE] ?: false
            _localState.update {
                it.copy(
                    hasCompletedOnboarding = onboarded,
                    isInitialized = true,
                    showNotificationNudge = prefs[NOTIFICATION_NUDGE_DONE] != true &&
                        notificationPermissionHelper.shouldRequestPermission(),
                    recapYear = recapYearOnOffer(LocalDate.now())
                        ?.takeIf { year -> prefs[RECAP_DISMISSED_YEAR] != year },
                )
            }

            if (accessManager.state.value.canRead) backfillSeasons()
        }
        // Load favorite color + detect patterns
        viewModelScope.launch {
            val favHex = paletteRepository.getFavoriteColor()
            if (favHex != null) {
                val favName = colorNamer.getName(favHex)
                _localState.update { it.copy(favoriteColorName = favName) }
            }
        }
        // Recompute streak + on-this-day whenever a processing run completes (or on open).
        viewModelScope.launch {
            paletteRepository.observeCheckpoint()
                .map { it?.isComplete == true }
                .distinctUntilChanged()
                .collect { recomputeExtras() }
        }
        // A catch-up leaves the checkpoint finished throughout, so also recompute when a run ends.
        viewModelScope.launch {
            processor.progress
                .map { it == null }
                .distinctUntilChanged()
                .collect { idle -> if (idle) recomputeExtras() }
        }
    }

    fun onEvent(event: MainEvent) {
        when (event) {
            is MainEvent.SelectPeriod -> {
                _localState.update { it.copy(activePeriod = event.period, expandedPeriodId = null) }
            }
            is MainEvent.ToggleExpand -> {
                _localState.update { state ->
                    val newExpanded = if (state.expandedPeriodId == event.paletteId) null else event.paletteId
                    state.copy(expandedPeriodId = newExpanded)
                }
            }
            is MainEvent.SharePalette -> {
                sharePalette(event.paletteId)
            }
            is MainEvent.AppResumed -> {
                // Access can change while the app is away (system settings), so ask again; and
                // photos taken meanwhile should be in the palettes by the time anyone looks.
                accessManager.refresh()
                lookForNewPhotos()
            }
            is MainEvent.FolderPicked -> {
                if (accessManager.addFolder(android.net.Uri.parse(event.treeUri))) photoAccessChanged()
            }
            is MainEvent.PhotosPermissionAnswered -> {
                _localState.update { it.copy(photosPermissionRefused = !event.granted) }
                if (event.granted) {
                    // Choosing the photos permission replaces any folders picked before: the two
                    // are alternatives, and granted folders would otherwise still take precedence.
                    accessManager.removeAllFolders()
                    photoAccessChanged()
                }
            }
            is MainEvent.RemoveFolder -> {
                accessManager.removeFolder(event.treeUri)
                photoAccessChanged()
            }
            is MainEvent.OpenPhotoAccess -> {
                leftOutChanged = false
                viewModelScope.launch { loadPhotoAccess() }
            }
            is MainEvent.ClosePhotoAccess -> {
                // Folders left out or put back take effect on the way out, in one pass.
                if (leftOutChanged) {
                    leftOutChanged = false
                    ProcessingService.start(context, ProcessingMode.SYNC)
                }
            }
            is MainEvent.ToggleFolder -> {
                leftOutChanged = true
                viewModelScope.launch {
                    if (event.include) {
                        // Remove both the full path AND any default exclusion that matches
                        paletteRepository.removeExcludedFolder(event.path)
                        val excludedPaths = paletteRepository.getExcludedFolders()
                        excludedPaths.filter { event.path.contains(it, ignoreCase = true) }
                            .forEach { paletteRepository.removeExcludedFolder(it) }
                    } else {
                        paletteRepository.addExcludedFolder(event.path)
                    }
                    loadPhotoAccess()
                }
            }
            is MainEvent.ReprocessGallery -> {
                // The service owns the clearing as well as the re-read, in that order and after
                // stopping any run in flight. Clearing here and then merely asking the service to
                // "start" let a run that was already going carry on and overwrite the cleared data.
                _localState.update { it.copy(processingState = ProcessingState.InitialProcessing(0, 0)) }
                ProcessingService.start(context, ProcessingMode.FRESH)
            }
            is MainEvent.OpenColor -> openColor(event.paletteId, event.colorIndex)
            is MainEvent.CloseColor -> _localState.update { it.copy(colorSheet = null) }
            is MainEvent.NotificationNudgeAnswered -> {
                // Asked once. Whatever the answer, the card does not come back.
                _localState.update { it.copy(showNotificationNudge = false) }
                viewModelScope.launch { context.dataStore.edit { it[NOTIFICATION_NUDGE_DONE] = true } }
            }
            is MainEvent.DismissRecapCard -> {
                val year = _localState.value.recapYear ?: return
                _localState.update { it.copy(recapYear = null) }
                viewModelScope.launch { context.dataStore.edit { it[RECAP_DISMISSED_YEAR] = year } }
            }
        }
    }

    // Whether a folder was left out or put back since the photo access screen opened.
    private var leftOutChanged = false

    /**
     * What may be read has just changed, through one of Android's own pickers. Bring the palettes
     * in line with it: read what is new in scope, drop what no longer is.
     */
    private fun photoAccessChanged() {
        val access = accessManager.refresh()
        if (access.canRead) {
            viewModelScope.launch {
                context.dataStore.edit { it[ONBOARDING_COMPLETE] = true }
                _localState.update {
                    it.copy(
                        hasCompletedOnboarding = true,
                        // Until the first run reports in, say that one has been asked for.
                        processingState = ProcessingState.InitialProcessing(0, 0),
                    )
                }
                ProcessingService.start(context, ProcessingMode.SYNC)
                notificationScheduler.scheduleWeeklyRefresh()
                photoWatch.arm()
                loadPhotoAccess()
            }
        } else {
            viewModelScope.launch { loadPhotoAccess() }
        }
    }

    /** Everything the photo access screen lists: granted folders, and the folders inside the access. */
    private suspend fun loadPhotoAccess() {
        val excludedPaths = paletteRepository.getExcludedFolders()
        val images = withContext(Dispatchers.IO) { galleryScanner.scan() }
        val granted = accessManager.folders().map { folder ->
            GrantedFolderUi(
                treeUri = folder.treeUri,
                name = folder.name,
                // Photos found under a granted folder carry its tree in their own address.
                photoCount = images.count { it.uri.startsWith(folder.treeUri) },
            )
        }
        val folderStates = galleryScanner.folders(images).map { folder ->
            app.hued.ui.folders.FolderUiState(
                path = folder.path,
                displayName = folder.path.substringAfterLast("/").ifEmpty { folder.path },
                photoCount = folder.imageCount,
                isIncluded = excludedPaths.none { folder.path.contains(it, ignoreCase = true) },
            )
        }
        _localState.update { it.copy(grantedFolders = granted, folders = folderStates) }
    }

    private fun sharePalette(paletteId: Long) {
        val state = uiState.value
        val palette = if (state.currentPalette?.id == paletteId) state.currentPalette
            else state.history.find { it.id == paletteId }
            ?: return

        viewModelScope.launch {
            _localState.update {
                it.copy(shareTarget = palette, shareTargetPeriod = state.activePeriod)
            }
        }
    }

    fun clearShareTarget() {
        _localState.update { it.copy(shareTarget = null, shareTargetPeriod = null) }
    }

    private var lookingForPhotos: kotlinx.coroutines.Job? = null

    /**
     * Called every time the app comes to the front. Usually costs one number: Android keeps a
     * counter that moves whenever the photo library changes, and if it has not moved since the
     * last look there is nothing to do. Otherwise the library is compared with what has been read
     * and a run is started only if something is new — it reads just those photos, rebuilds the
     * palettes they belong to and re-applies the widgets and the wallpaper.
     */
    private fun lookForNewPhotos() {
        if (lookingForPhotos?.isActive == true) return
        lookingForPhotos = viewModelScope.launch {
            if (!accessManager.state.value.canRead || processor.progress.value != null) return@launch
            val generation = photoWatch.libraryGeneration()
            val checkpoint = withContext(Dispatchers.IO) { paletteRepository.getCheckpoint() }
            when {
                // An unfinished checkpoint is a first read that was interrupted: carry on with it.
                checkpoint?.isComplete != true -> ProcessingService.start(context)
                photoWatch.unchangedSince(generation) -> {
                    // Nothing new to read. Still make sure the widgets and the wallpaper show the
                    // newest palette — a no-op unless an earlier attempt to set them failed, or a
                    // new week began.
                    surfaces.refresh()
                    return@launch
                }
                processor.unreadPhotos().isNotEmpty() -> ProcessingService.start(context)
                else -> surfaces.refresh()
            }
            photoWatch.remember(generation)
        }
    }

    /**
     * Installs from before the season view have photos read but no season palettes. Build them
     * once from what is already stored, so the season tab is not empty until the next full re-read.
     */
    private suspend fun backfillSeasons() = withContext(Dispatchers.Default) {
        try {
            if (paletteRepository.getAllPalettes(TimePeriod.SEASON).first().isNotEmpty()) return@withContext
            val oldestMonth = paletteRepository.getAllPalettes(TimePeriod.MONTH).first()
                .minOfOrNull { it.startDate } ?: return@withContext
            val depth = settingsStore.getCurrent().paletteDepth
            val zone = java.time.ZoneId.systemDefault()
            val last = DateUtils.startOfSeason(LocalDate.now())
            var start = DateUtils.startOfSeason(LocalDate.ofEpochDay(oldestMonth))
            while (!start.isAfter(last)) {
                val end = start.plusMonths(3)
                val results = paletteRepository.getResultsForPeriod(
                    start.atStartOfDay(zone).toInstant().toEpochMilli(),
                    end.atStartOfDay(zone).toInstant().toEpochMilli(),
                )
                if (results.isNotEmpty()) {
                    paletteRepository.savePalette(colorAggregator.aggregate(results, TimePeriod.SEASON, start, end, depth))
                }
                start = end
            }
        } catch (e: Exception) {
            android.util.Log.w("MainViewModel", "Season backfill failed", e)
        }
    }

    /** Recompute the streak count and the "a year ago" palettes for the week and the month. */
    private suspend fun recomputeExtras() {
        val today = LocalDate.now()
        val weekStarts = withContext(Dispatchers.IO) { paletteRepository.getWeekStartDates() }.toHashSet()
        val streak = computeStreak(weekStarts, today)

        val yearAgo = buildMap {
            yearAgoPalette(TimePeriod.WEEK, DateUtils.startOfWeek(today).minusWeeks(52))?.let { put(TimePeriod.WEEK, it) }
            yearAgoPalette(TimePeriod.MONTH, DateUtils.startOfMonth(today).minusYears(1))?.let { put(TimePeriod.MONTH, it) }
            yearAgoPalette(TimePeriod.SEASON, DateUtils.startOfSeason(today).minusYears(1))?.let { put(TimePeriod.SEASON, it) }
        }

        _localState.update { it.copy(streakWeeks = streak, yearAgo = yearAgo) }
    }

    private suspend fun yearAgoPalette(period: TimePeriod, start: LocalDate): PeriodPaletteUi? {
        val entity = withContext(Dispatchers.IO) {
            paletteRepository.getPaletteByStart(period, start.toEpochDay())
        } ?: return null
        val hex = try {
            json.decodeFromString<List<String>>(entity.colors)
        } catch (e: Exception) {
            emptyList()
        }
        return PeriodPaletteUi(
            id = entity.id,
            periodLabel = DateUtils.formatPeriod(period, start),
            colors = hex.map { it.toComposeColor() },
            colorNames = hex.map { colorNamer.getName(it) },
            hexCodes = hex.map { it.uppercase() },
            poeticDescription = entity.poeticDescription,
            photoCount = entity.photoCount,
            dominantColorName = colorNamer.getName(entity.dominantColor),
            startEpochDay = entity.startDate,
            endEpochDay = entity.endDate,
        )
    }

    /**
     * The recap is offered from mid-December (for the year ending) through January (for the year
     * just ended). Outside that window it lives only on the insights screen.
     */
    private fun recapYearOnOffer(today: LocalDate): Int? = when {
        today.monthValue == 12 && today.dayOfMonth >= 15 -> today.year
        today.monthValue == 1 -> today.year - 1
        else -> null
    }

    /** Opens the colour sheet for one band, then finds the photos of that period that contain it. */
    private fun openColor(paletteId: Long, colorIndex: Int) {
        val state = uiState.value
        val palette = listOfNotNull(state.currentPalette)
            .plus(state.yearAgo.values)
            .plus(state.history)
            .firstOrNull { it.id == paletteId } ?: return
        val color = palette.colors.getOrNull(colorIndex) ?: return

        _localState.update {
            it.copy(
                colorSheet = ColorSheetUi(
                    name = palette.colorNames.getOrElse(colorIndex) { "" },
                    hex = palette.hexCodes.getOrElse(colorIndex) { "" },
                    color = color,
                    periodLabel = palette.periodLabel,
                ),
            )
        }

        viewModelScope.launch {
            val uris = withContext(Dispatchers.Default) {
                val zone = java.time.ZoneId.systemDefault()
                val start = LocalDate.ofEpochDay(palette.startEpochDay).atStartOfDay(zone).toInstant().toEpochMilli()
                val end = LocalDate.ofEpochDay(palette.endEpochDay).atStartOfDay(zone).toInstant().toEpochMilli()
                paletteRepository.getResultsForPeriod(start, end)
                    .asSequence()
                    .filter { result ->
                        val photoColors = try {
                            json.decodeFromString<List<String>>(result.colors).map { it.toComposeColor() }
                        } catch (e: Exception) {
                            emptyList()
                        }
                        PaletteMath.containsColor(photoColors, color)
                    }
                    .take(COLOR_SHEET_LIMIT)
                    .map { it.imageUri }
                    .toList()
            }
            // Only fill in the sheet that asked: the user may have closed it or opened another.
            _localState.update { current ->
                val sheet = current.colorSheet
                if (sheet != null && sheet.color == color && sheet.periodLabel == palette.periodLabel) {
                    current.copy(colorSheet = sheet.copy(photoUris = uris))
                } else {
                    current
                }
            }
        }
    }

    /** Consecutive ISO weeks (ending at the current week, with a one-week grace) that captured color. */
    private fun computeStreak(weekStartDays: Set<Long>, today: LocalDate): Int {
        if (weekStartDays.isEmpty()) return 0
        var cursor = DateUtils.startOfWeek(today)
        // Grace: the current week may not have photos yet — start from last week if so.
        if (cursor.toEpochDay() !in weekStartDays) {
            cursor = cursor.minusWeeks(1)
        }
        var streak = 0
        while (cursor.toEpochDay() in weekStartDays) {
            streak++
            cursor = cursor.minusWeeks(1)
        }
        return streak
    }

    /** A gentle, optional observation about the current palette. Returns null when nothing stands out. */
    private fun detectDelight(colors: List<Color>, startDate: LocalDate, period: TimePeriod): String? {
        if (period == TimePeriod.WEEK && startDate.monthValue == 1 && startDate.dayOfMonth <= 7) {
            return context.getString(R.string.delight_new_year)
        }
        if (colors.size < 3) return null
        val word = periodWord(period)
        return try {
            val hsls = colors.map { c ->
                FloatArray(3).also { ColorUtils.colorToHSL(c.toArgb(), it) }
            }
            val saturated = hsls.filter { it[1] >= 0.15f && it[2] in 0.12f..0.90f }
            when {
                saturated.size <= 1 -> context.getString(R.string.delight_neutral, word)
                saturated.size >= 3 -> {
                    val hues = saturated.map { it[0] }.sorted()
                    var maxGap = 360f - (hues.last() - hues.first())
                    for (i in 1 until hues.size) {
                        maxGap = maxOf(maxGap, hues[i] - hues[i - 1])
                    }
                    val arc = 360f - maxGap // angular span the hues occupy
                    when {
                        arc <= 45f -> context.getString(R.string.delight_monochrome, word)
                        arc >= 300f -> context.getString(R.string.delight_rainbow, word)
                        else -> null
                    }
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun periodWord(period: TimePeriod): String = when (period) {
        TimePeriod.WEEK -> context.getString(R.string.period_week)
        TimePeriod.MONTH -> context.getString(R.string.period_month)
        TimePeriod.SEASON -> context.getString(R.string.period_season)
        TimePeriod.YEAR -> context.getString(R.string.period_year)
    }
}
