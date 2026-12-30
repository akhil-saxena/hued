package app.hued.ui.main

import app.hued.data.local.entity.ProcessingCheckpointEntity
import app.hued.data.model.PhotoAccess
import app.hued.data.model.ProcessingState
import app.hued.data.model.TimePeriod
import app.hued.processing.ProcessingProgress
import app.hued.ui.folders.FolderUiState
import androidx.compose.ui.graphics.Color

data class PeriodPaletteUi(
    val id: Long,
    val periodLabel: String,
    // What the user called this period, if anything ("lisbon").
    val name: String? = null,
    val colors: List<Color>,
    val colorNames: List<String>,
    // "#RRGGBB" for each colour, same order as colors.
    val hexCodes: List<String> = emptyList(),
    val colorWeights: List<Float> = emptyList(),
    val poeticDescription: String,
    val photoCount: Int,
    val dominantColorName: String?,
    val favoriteColor: String? = null,
    // True only when this palette actually covers the live period (this calendar week/month/year).
    // Drives whether the hero shows "this week" vs "most recent".
    val isCurrentPeriod: Boolean = false,
    // The period this palette covers, as epoch days: [startEpochDay, endEpochDay).
    val startEpochDay: Long = 0,
    val endEpochDay: Long = 0,
) {
    /** The colour that took up the most of the period, or the first one when weights are missing. */
    /** What to call it in a list: the name when there is one, otherwise the dates. */
    val title: String get() = name ?: periodLabel

    val heaviestColor: Color?
        get() = if (colorWeights.size == colors.size && colors.isNotEmpty()) {
            colors[colorWeights.indices.maxBy { colorWeights[it] }]
        } else {
            colors.firstOrNull()
        }
}

/** What home shows for one period: the newest palette, and the ones before it. */
data class PeriodPage(
    val current: PeriodPaletteUi? = null,
    val history: List<PeriodPaletteUi> = emptyList(),
    // A gentle "delight moment" for the newest palette (monochrome week, new year, …). Null = none.
    val delightMessage: String? = null,
)

data class MainUiState(
    // Every period's page, so the next one is there while it is being swiped to. A period that
    // has not been read from storage yet is missing.
    val pages: Map<TimePeriod, PeriodPage> = emptyMap(),
    val activePeriod: TimePeriod = TimePeriod.WEEK,
    val useWeightedBands: Boolean = false,
    val expandedPeriodId: Long? = null,
    val processingState: ProcessingState = ProcessingState.Ready,
    val photoAccess: PhotoAccess = PhotoAccess.NONE,
    // How many folders are granted, from the system's own list of grants.
    val grantedFolderCount: Int = 0,
    val isInitialized: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val favoriteColorName: String? = null,
    val shareTarget: PeriodPaletteUi? = null,
    val shareTargetPeriod: TimePeriod? = null,
    // Photo access screen: the folders granted through the system folder picker…
    val grantedFolders: List<GrantedFolderUi> = emptyList(),
    // …every folder found within the current access, each included or left out…
    val folders: List<FolderUiState> = emptyList(),
    // …and whether the system refused the photos permission without showing its dialog.
    val photosPermissionRefused: Boolean = false,
    // Streak: consecutive weeks (ending now) that captured color. 0 = no streak to show.
    val streakWeeks: Int = 0,
    // The same week and month one year back, where a palette exists for it.
    val yearAgo: Map<TimePeriod, PeriodPaletteUi> = emptyMap(),
    // This year so far, one entry per week, oldest first. Null marks a week with no photos.
    val yearStripes: List<Color?> = emptyList(),
    // The colour sheet: one colour of one palette, and the photos it came from. Null = closed.
    val colorSheet: ColorSheetUi? = null,
    // Offer the Monday notification, once, after the first palette exists.
    val showNotificationNudge: Boolean = false,
    // The year whose recap is on offer on the home screen (around the turn of the year). Null = none.
    val recapYear: Int? = null,
) {
    /** The newest palette of the period on show. */
    val currentPalette: PeriodPaletteUi? get() = pages[activePeriod]?.current

    /** A palette on any of the pages, with the period it is of. */
    fun find(paletteId: Long): Pair<TimePeriod, PeriodPaletteUi>? = pages.firstNotNullOfOrNull { (period, page) ->
        (listOfNotNull(page.current) + page.history).firstOrNull { it.id == paletteId }?.let { period to it }
    }
}

data class ColorSheetUi(
    val name: String,
    val hex: String,
    val color: Color,
    val periodLabel: String,
    // Content URIs of the photos in the period that contain this colour. Null while loading.
    val photoUris: List<String>? = null,
)

/** A folder granted through the system folder picker, as the photo access screen lists it. */
data class GrantedFolderUi(
    val treeUri: String,
    val name: String,
    val photoCount: Int,
)

sealed interface MainEvent {
    data class SelectPeriod(val period: TimePeriod) : MainEvent
    data class ToggleExpand(val paletteId: Long) : MainEvent
    data class SharePalette(val paletteId: Long) : MainEvent

    /** The app came to the front: re-check access and look for new photos. */
    data object AppResumed : MainEvent

    /** The system folder picker returned a folder. */
    data class FolderPicked(val treeUri: String) : MainEvent

    /** The system photos permission dialog was answered. */
    data class PhotosPermissionAnswered(val granted: Boolean) : MainEvent
    data class RemoveFolder(val treeUri: String) : MainEvent
    data object OpenPhotoAccess : MainEvent
    data object ClosePhotoAccess : MainEvent
    data class ToggleFolder(val path: String, val include: Boolean) : MainEvent
    data object ReprocessGallery : MainEvent

    /** Give the palette's period a name, or take it away with null. */
    data class NamePeriod(val paletteId: Long, val name: String?) : MainEvent
    data class OpenColor(val paletteId: Long, val colorIndex: Int) : MainEvent
    data object CloseColor : MainEvent
    data class NotificationNudgeAnswered(val accepted: Boolean) : MainEvent
    data object DismissRecapCard : MainEvent
}

/**
 * What the app should say about processing. A run in flight reports its own [progress]. Otherwise
 * the checkpoint is the record of what has been done (an unfinished one means a first read was
 * interrupted), and before any has been written there is only what was [requested].
 */
fun resolveProcessingState(
    progress: ProcessingProgress?,
    checkpoint: ProcessingCheckpointEntity?,
    requested: ProcessingState,
): ProcessingState = when {
    // A run in flight says exactly what it is doing.
    progress != null -> when (progress.phase) {
        ProcessingProgress.Phase.FIRST_READ -> ProcessingState.InitialProcessing(progress.total, progress.done)
        ProcessingProgress.Phase.OLDER_PHOTOS -> ProcessingState.UpdatingHistory(progress.total, progress.done)
        ProcessingProgress.Phase.CATCHING_UP -> ProcessingState.Updating(progress.total, progress.done)
    }
    checkpoint == null -> requested
    checkpoint.isComplete -> ProcessingState.Ready
    checkpoint.currentYearDone -> ProcessingState.UpdatingHistory(checkpoint.totalFound, checkpoint.totalProcessed)
    else -> ProcessingState.InitialProcessing(checkpoint.totalFound, checkpoint.totalProcessed)
}
