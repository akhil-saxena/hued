package app.hued.ui.main

import app.hued.data.local.entity.ProcessingCheckpointEntity
import app.hued.data.model.PermissionState
import app.hued.data.model.ProcessingState
import app.hued.data.model.TimePeriod
import app.hued.ui.folders.FolderUiState
import androidx.compose.ui.graphics.Color

data class PeriodPaletteUi(
    val id: Long,
    val periodLabel: String,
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
    val heaviestColor: Color?
        get() = if (colorWeights.size == colors.size && colors.isNotEmpty()) {
            colors[colorWeights.indices.maxBy { colorWeights[it] }]
        } else {
            colors.firstOrNull()
        }
}

data class MainUiState(
    val currentPalette: PeriodPaletteUi? = null,
    val history: List<PeriodPaletteUi> = emptyList(),
    val activePeriod: TimePeriod = TimePeriod.WEEK,
    val useWeightedBands: Boolean = false,
    val expandedPeriodId: Long? = null,
    val processingState: ProcessingState = ProcessingState.Ready,
    val permissionState: PermissionState = PermissionState.NotRequested,
    val isInitialized: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val favoriteColorName: String? = null,
    val shareTarget: PeriodPaletteUi? = null,
    val shareTargetPeriod: TimePeriod? = null,
    val folders: List<FolderUiState> = emptyList(),
    val newFolders: List<FolderUiState> = emptyList(),
    val showNewFoldersDialog: Boolean = false,
    // Streak: consecutive weeks (ending now) that captured color. 0 = no streak to show.
    val streakWeeks: Int = 0,
    // A gentle "delight moment" for the current hero palette (monochrome week, new year, …). Null = none.
    val delightMessage: String? = null,
    // The same week, month and season one year back, where a palette exists for it.
    val yearAgo: Map<TimePeriod, PeriodPaletteUi> = emptyMap(),
    // The colour sheet: one colour of one palette, and the photos it came from. Null = closed.
    val colorSheet: ColorSheetUi? = null,
    // Offer the Monday notification, once, after the first palette exists.
    val showNotificationNudge: Boolean = false,
    // The year whose recap is on offer on the home screen (around the turn of the year). Null = none.
    val recapYear: Int? = null,
)

data class ColorSheetUi(
    val name: String,
    val hex: String,
    val color: Color,
    val periodLabel: String,
    // Content URIs of the photos in the period that contain this colour. Null while loading.
    val photoUris: List<String>? = null,
)

sealed interface MainEvent {
    data class SelectPeriod(val period: TimePeriod) : MainEvent
    data class ToggleExpand(val paletteId: Long) : MainEvent
    data class SharePalette(val paletteId: Long) : MainEvent
    data object PermissionGranted : MainEvent
    data object PermissionDenied : MainEvent
    data object OnboardingComplete : MainEvent
    data object RetryPermission : MainEvent
    data object ShowSettings : MainEvent
    data class ToggleFolder(val path: String, val include: Boolean) : MainEvent
    data object ReprocessGallery : MainEvent
    data class ToggleNewFolder(val path: String, val include: Boolean) : MainEvent
    data object ConfirmNewFolders : MainEvent
    data object DismissNewFolders : MainEvent
    data class OpenColor(val paletteId: Long, val colorIndex: Int) : MainEvent
    data object CloseColor : MainEvent
    data class NotificationNudgeAnswered(val accepted: Boolean) : MainEvent
    data object DismissRecapCard : MainEvent
}

/**
 * What the app should say about processing. The checkpoint is the record of what the service has
 * done; before the service has written one (first run, or just after everything was cleared for a
 * re-read) there is only what was [requested].
 */
fun resolveProcessingState(
    checkpoint: ProcessingCheckpointEntity?,
    requested: ProcessingState,
): ProcessingState = when {
    checkpoint == null -> requested
    checkpoint.isComplete -> ProcessingState.Ready
    checkpoint.currentYearDone -> ProcessingState.UpdatingHistory(checkpoint.totalFound, checkpoint.totalProcessed)
    else -> ProcessingState.InitialProcessing(checkpoint.totalFound, checkpoint.totalProcessed)
}
