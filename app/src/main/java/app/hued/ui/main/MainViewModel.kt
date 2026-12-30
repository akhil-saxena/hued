package app.hued.ui.main

import androidx.core.net.toUri
import app.hued.data.repository.LibraryRepository
import app.hued.data.repository.PeriodKey
import app.hued.ui.insights.InsightsMath
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.hued.data.SettingsStore
import app.hued.data.model.ProcessingState
import app.hued.data.local.entity.PeriodPaletteEntity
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
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.LocalDate
import javax.inject.Inject

private val Context.dataStore by preferencesDataStore(name = "hued_prefs")
private val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
private val NOTIFICATION_NUDGE_DONE = booleanPreferencesKey("notification_nudge_done")
private val RECAP_DISMISSED_YEAR = intPreferencesKey("recap_dismissed_year")


@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    private val savedState: androidx.lifecycle.SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val paletteRepository: PaletteRepository,
    private val accessManager: PhotoAccessManager,
    private val galleryScanner: GalleryScanner,
    private val processor: GalleryProcessor,
    private val library: LibraryRepository,
    private val photoWatch: app.hued.processing.PhotoWatch,
    private val surfaces: app.hued.processing.PaletteSurfaces,
    private val colorNamer: ColorNamer,
    private val mapper: PaletteUiMapper,
    private val delights: DelightDetector,
    private val photoFinder: ColorPhotoFinder,
    private val settingsStore: SettingsStore,
    private val notificationScheduler: app.hued.notification.NotificationScheduler,
    private val notificationPermissionHelper: app.hued.notification.NotificationPermissionHelper,
    private val colorAggregator: app.hued.processing.ColorAggregator,
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }
    // The period on show is saved with the screen's state, so the app comes back to the month
    // it was on after being turned or closed in the background.
    private val _localState = MutableStateFlow(MainUiState(activePeriod = savedPeriod(savedState[KEY_PERIOD])))

    // The palettes of the period on show, with whatever names the user has given them.
    private val palettesFlow = _localState
        .map { it.activePeriod }
        .distinctUntilChanged()
        .flatMapLatest { period ->
            combine(paletteRepository.getAllPalettes(period), library.periodNames) { palettes, names -> palettes to names }
        }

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

    // The periods whose palettes have been named once. Only touched by the flow below.
    private val namedPeriods = mutableSetOf<TimePeriod>()

    val uiState: StateFlow<MainUiState> = combine(
        _localState,
        accessFlow,
        palettesFlow,
        processingFlow,
        settingsFlow,
    ) { local, (photoAccess, grantedFolderCount), (palettes, periodNames), (checkpoint, progress), settings ->
        // Built from however many of the palettes it is given, newest first.
        val build = { shown: List<PeriodPaletteEntity> ->
            val today = LocalDate.now()
            val paletteUiList = shown.map { entity ->
                mapper.toUi(entity, local.activePeriod, periodNames[PeriodKey(local.activePeriod, entity.startDate)], today)
            }

            val processingState = resolveProcessingState(progress, checkpoint, requested = local.processingState)

            val current = paletteUiList.firstOrNull()
            val currentEntity = palettes.firstOrNull()
            val delight = if (current != null && currentEntity != null) {
                delights.detect(current.colors, LocalDate.ofEpochDay(currentEntity.startDate), local.activePeriod)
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
        }
        Triple(local, palettes, build)
    }.transform { (local, palettes, build) ->
        // Every colour of every palette has to be given its name, which for years of weeks takes
        // long enough to see. The first time a period is shown, the ones that fit on screen come
        // first and the rest follow; after that the names are remembered and all come at once.
        if (palettes.size > FIRST_SCREEN && local.activePeriod !in namedPeriods) {
            emit(build(palettes.take(FIRST_SCREEN)))
        }
        // Until the first settings are in, nothing is on screen and the rest can wait.
        if (local.isInitialized) {
            emit(build(palettes))
            namedPeriods += local.activePeriod
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainUiState())

    init {
        viewModelScope.launch {
            val prefs = context.dataStore.data.first()
            val onboarded = prefs[ONBOARDING_COMPLETE] ?: false
            val recapYear = recapYearOnOffer(LocalDate.now())
                ?.takeIf { year -> prefs[RECAP_DISMISSED_YEAR] != year }
                ?.takeIf { year ->
                    enoughForRecap(year, paletteRepository.getAllPalettes(TimePeriod.WEEK).first().map { it.startDate })
                }
            _localState.update {
                it.copy(
                    hasCompletedOnboarding = onboarded,
                    isInitialized = true,
                    showNotificationNudge = prefs[NOTIFICATION_NUDGE_DONE] != true &&
                        notificationPermissionHelper.shouldRequestPermission(),
                    recapYear = recapYear,
                )
            }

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
                savedState[KEY_PERIOD] = event.period.name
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
                if (accessManager.addFolder(event.treeUri.toUri())) photoAccessChanged()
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
                // Sent whenever the screen appears, including when it is restored, so it must
                // not forget folders left out since it was first opened.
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
            is MainEvent.NamePeriod -> {
                val state = uiState.value
                val palette = listOfNotNull(state.currentPalette).plus(state.history)
                    .firstOrNull { it.id == event.paletteId } ?: return
                viewModelScope.launch {
                    library.namePeriod(PeriodKey(state.activePeriod, palette.startEpochDay), event.name)
                }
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
        val images = withContext(Dispatchers.IO) { galleryScanner.scan().images }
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
    private var lastFullLookAt = 0L

    /**
     * Called every time the app comes to the front. Usually costs one number: Android keeps a
     * counter that moves whenever the photo library changes, and if it has not moved since the
     * last look there is nothing to do. Otherwise the library is compared with what has been read
     * and a run is started only if something is new or gone — it reads just the new photos, rebuilds the
     * palettes they belong to and re-applies the widgets and the wallpaper.
     */
    private fun lookForNewPhotos() {
        if (lookingForPhotos?.isActive == true) return
        lookingForPhotos = viewModelScope.launch {
            if (!accessManager.state.value.canRead || processor.progress.value != null) return@launch
            val generation = photoWatch.libraryGeneration()
            // Where Android cannot say whether the library changed (before Android 11, or a
            // folder on storage it does not index), the only way to know is to look through it
            // all. That is not worth doing every time the app comes forward, so it is done at
            // most once every few minutes; the background watch covers the time between.
            val now = android.os.SystemClock.elapsedRealtime()
            if (generation == null && lastFullLookAt != 0L && now - lastFullLookAt < FULL_LOOK_EVERY_MILLIS) {
                surfaces.refresh()
                return@launch
            }
            if (generation == null) lastFullLookAt = now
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
                processor.needsRun() -> ProcessingService.start(context)
                else -> surfaces.refresh()
            }
            photoWatch.remember(generation)
        }
    }

    /** Recompute the streak count and the "a year ago" palettes for the week and the month. */
    private suspend fun recomputeExtras() {
        val today = LocalDate.now()
        val weeks = withContext(Dispatchers.IO) { paletteRepository.getAllPalettes(TimePeriod.WEEK).first() }
        val thisWeek = DateUtils.startOfWeek(today)
        val streak = InsightsMath.currentStreak(weeks.mapTo(HashSet()) { it.startDate }, thisWeek)
        // The year so far, one stripe a week, for the band on the home screen.
        val firstWeek = DateUtils.startOfWeek(LocalDate.of(today.year, 1, 1))
        val yearStripes = InsightsMath.stripes(
            weeks.associate { it.startDate to it.dominantColor.toComposeColor() },
            firstWeek,
            thisWeek,
        )

        val yearAgo = buildMap {
            yearAgoPalette(TimePeriod.WEEK, DateUtils.startOfWeek(today).minusWeeks(52))?.let { put(TimePeriod.WEEK, it) }
            yearAgoPalette(TimePeriod.MONTH, DateUtils.startOfMonth(today).minusYears(1))?.let { put(TimePeriod.MONTH, it) }
        }

        _localState.update { it.copy(streakWeeks = streak, yearAgo = yearAgo, yearStripes = yearStripes) }
    }

    private suspend fun yearAgoPalette(period: TimePeriod, start: LocalDate): PeriodPaletteUi? {
        val entity = withContext(Dispatchers.IO) {
            paletteRepository.getPaletteByStart(period, start.toEpochDay())
        } ?: return null
        return mapper.toUi(entity, period, name = null, today = LocalDate.now())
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
            val zone = java.time.ZoneId.systemDefault()
            val uris = photoFinder.photosWith(
                color = color,
                startMillis = LocalDate.ofEpochDay(palette.startEpochDay).atStartOfDay(zone).toInstant().toEpochMilli(),
                endMillis = LocalDate.ofEpochDay(palette.endEpochDay).atStartOfDay(zone).toInstant().toEpochMilli(),
            )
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

    private companion object {
        const val KEY_PERIOD = "period"

        // The newest palette and the few rows under it that can be seen without scrolling.
        const val FIRST_SCREEN = 6
        const val FULL_LOOK_EVERY_MILLIS = 5 * 60 * 1000L
    }
}
