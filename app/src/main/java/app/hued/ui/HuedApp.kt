package app.hued.ui

import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
fun HuedApp(openWeekly: Boolean = false) {
    val viewModel: MainViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Handle notification intent to open weekly view
    LaunchedEffect(openWeekly) {
        if (openWeekly) {
            viewModel.onEvent(MainEvent.SelectPeriod(app.hued.data.model.TimePeriod.WEEK))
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
            SplashScreen()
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
            MainScreen(viewModel = viewModel, accessActions = accessActions)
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

private val splashPalette = listOf(
    Color(0xFFCB6D51),
    Color(0xFF3B6B8A),
    Color(0xFF4A7C59),
    Color(0xFF7B6897),
    Color(0xFFC49540),
)

@Composable
private fun SplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = HuedSpacing.screen),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .clip(RoundedCornerShape(HuedRadius.medium)),
            ) {
                splashPalette.forEach { color ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(72.dp)
                            .background(color),
                    )
                }
            }

            Spacer(modifier = Modifier.height(40.dp))

            Text(
                text = stringResource(R.string.tagline),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleSmall,
                color = LocalHuedTextMuted.current,
            )
            Text(
                text = stringResource(R.string.version_short, app.hued.BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
            )
        }
    }
}
