package app.hued.ui

import app.hued.data.repository.PeriodKey
import androidx.compose.ui.unit.sp
import app.hued.ui.theme.Wordmark
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.hued.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.hued.ui.access.rememberPhotoAccessActions
import app.hued.ui.components.CenteredContent
import app.hued.ui.main.MainEvent
import app.hued.ui.main.MainScreen
import app.hued.ui.main.MainViewModel
import app.hued.ui.onboarding.OnboardingScreen
import app.hued.ui.share.ShareOverlay
import app.hued.ui.theme.HuedTheme
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

@Composable
fun HuedApp(openPeriod: PeriodKey? = null, openRecapYear: Int? = null) {
    val viewModel: MainViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // A tapped note opens on the period it was about. Once: turning a tablet must not go back to it.
    var noteOpened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openPeriod) {
        if (openPeriod != null && !noteOpened) {
            noteOpened = true
            viewModel.onEvent(MainEvent.OpenPeriod(openPeriod))
        }
    }

    // Skip onboarding if we already have data (e.g. reinstall with existing gallery)
    val needsOnboarding = !state.hasCompletedOnboarding &&
        !state.photoAccess.canRead &&
        state.currentPalette == null &&
        state.processingState is app.hued.data.model.ProcessingState.Ready

    // Android's own screens for giving access; their answers go straight to the view model.
    val accessActions = rememberPhotoAccessActions(
        onFolderPicked = { viewModel.onEvent(MainEvent.FolderPicked(it)) },
        onPhotosPermission = { viewModel.onEvent(MainEvent.PhotosPermissionAnswered(it)) },
    )
    // Coming back to the app is the moment to notice what changed while it was away.
    LifecycleResumeEffect(Unit) {
        viewModel.onEvent(MainEvent.AppResumed)
        onPauseOrDispose { }
    }

    HuedTheme(dominantColor = state.currentPalette?.heaviestColor) {
        if (!state.isInitialized) {
            OpeningPage()
            return@HuedTheme
        }
        if (needsOnboarding) {
            CenteredContent(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
                OnboardingScreen(
                    actions = accessActions,
                    permissionRefused = state.photosPermissionRefused,
                )
            }
        } else {
            MainScreen(viewModel = viewModel, accessActions = accessActions, openRecapYear = openRecapYear)
        }

        // Share overlay — shown when shareTarget is set
        val shareTarget = state.shareTarget
        val sharePeriod = state.shareTargetPeriod
        if (shareTarget != null && sharePeriod != null) {
            ShareOverlay(
                palette = shareTarget,
                period = sharePeriod,
                isCurrent = state.currentPalette?.id == shareTarget.id,
                onDismiss = { viewModel.clearShareTarget() },
            )
        }
    }
}

/**
 * What shows for the moment before the first state arrives: the page as home will have it, with
 * the mark already in its place, so launch settles instead of passing through a second splash.
 */
@Composable
private fun OpeningPage() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Box(
            modifier = Modifier
                .padding(start = HuedSpacing.screen, top = 8.dp)
                .heightIn(min = 56.dp),
            contentAlignment = Alignment.CenterStart,
        ) { Wordmark() }
    }
}
