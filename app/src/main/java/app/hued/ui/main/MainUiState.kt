package app.hued.ui.main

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
    val showSettings: Boolean = false,
    val newFolders: List<FolderUiState> = emptyList(),
    val showNewFoldersDialog: Boolean = false,
    // Streak: consecutive weeks (ending now) that captured color. 0 = no streak to show.
    val streakWeeks: Int = 0,
    // A gentle "delight moment" for the current hero palette (monochrome week, new year, …). Null = none.
    val delightMessage: String? = null,
    // The palette from this week, one year ago (on-this-day memory). Null = none.
    val onThisDay: PeriodPaletteUi? = null,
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
    data object HideSettings : MainEvent
    data class ToggleFolder(val path: String, val include: Boolean) : MainEvent
    data object ReprocessGallery : MainEvent
    data class ToggleNewFolder(val path: String, val include: Boolean) : MainEvent
    data object ConfirmNewFolders : MainEvent
    data object DismissNewFolders : MainEvent
}
