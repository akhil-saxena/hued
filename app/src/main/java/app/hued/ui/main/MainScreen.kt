package app.hued.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.hued.BuildConfig
import app.hued.R
import app.hued.data.model.PermissionState
import app.hued.data.model.ProcessingState
import app.hued.data.model.TimePeriod
import app.hued.ui.browse.BrowseScreen
import app.hued.ui.components.PaletteStrip
import app.hued.ui.components.PillButton
import app.hued.ui.components.TimePeriodSelector
import app.hued.ui.devtools.DevToolsScreen
import app.hued.ui.insights.InsightsScreen
import app.hued.ui.settings.SettingsScreen
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

/** The screens reachable from home. Order matters: a later screen slides in from the right. */
private enum class Screen { HOME, BROWSE, INSIGHTS, SETTINGS, DEV_TOOLS }

@Composable
fun MainScreen(
    viewModel: MainViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }

    val closeSettings = {
        viewModel.onEvent(MainEvent.HideSettings)
        screen = Screen.HOME
    }

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            // Going deeper slides in from the right; coming back slides out the same way.
            val forward = targetState.ordinal > initialState.ordinal
            val enter = fadeIn(tween(220)) +
                slideInHorizontally(tween(260)) { if (forward) it / 10 else -it / 10 }
            val exit = fadeOut(tween(140)) +
                slideOutHorizontally(tween(200)) { if (forward) -it / 10 else it / 10 }
            enter togetherWith exit
        },
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        label = "screen",
    ) { current ->
        when (current) {
            Screen.HOME -> HomeContent(
                state = state,
                onEvent = viewModel::onEvent,
                onOpenBrowse = { screen = Screen.BROWSE },
                onOpenInsights = { screen = Screen.INSIGHTS },
                onOpenSettings = {
                    viewModel.onEvent(MainEvent.ShowSettings)
                    screen = Screen.SETTINGS
                },
            )
            Screen.BROWSE -> BrowseScreen(onClose = { screen = Screen.HOME })
            Screen.INSIGHTS -> InsightsScreen(onClose = { screen = Screen.HOME })
            Screen.SETTINGS -> SettingsScreen(
                folders = state.folders,
                onToggleFolder = { path, include ->
                    viewModel.onEvent(MainEvent.ToggleFolder(path, include))
                },
                onReprocess = { viewModel.onEvent(MainEvent.ReprocessGallery) },
                onClose = closeSettings,
                onOpenDevTools = if (BuildConfig.SHOW_DEV_TOOLS) {
                    { screen = Screen.DEV_TOOLS }
                } else {
                    null
                },
            )
            Screen.DEV_TOOLS -> {
                BackHandler { screen = Screen.SETTINGS }
                DevToolsScreen(onClose = { screen = Screen.SETTINGS })
            }
        }
    }
}

@Composable
private fun HomeContent(
    state: MainUiState,
    onEvent: (MainEvent) -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    // Tapping the hero strip flips its band labels between colour names and hex codes.
    var showHex by rememberSaveable { mutableStateOf(false) }

    val periods = TimePeriod.entries
    val currentIndex = periods.indexOf(state.activePeriod)

    val isProcessing = state.processingState is ProcessingState.InitialProcessing
    val isUpdatingHistory = state.processingState is ProcessingState.UpdatingHistory

    // Only take over the whole screen on the very first run, when there's nothing to show yet.
    // Incremental processing of newly-added photos shouldn't blank out existing palettes.
    if (isProcessing && state.currentPalette == null) {
        FirstRunProcessing(state.processingState as ProcessingState.InitialProcessing)
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Sticky wordmark + actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 8.dp)
                .height(56.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeaderIcon(R.drawable.ic_browse, stringResource(R.string.browse), onOpenBrowse)
                HeaderIcon(R.drawable.ic_insights, stringResource(R.string.insights), onOpenInsights)
                HeaderIcon(R.drawable.ic_settings, stringResource(R.string.settings), onOpenSettings)
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentIndex) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
                            onDragEnd = {
                                val threshold = 80f
                                if (totalDrag < -threshold && currentIndex < periods.lastIndex) {
                                    onEvent(MainEvent.SelectPeriod(periods[currentIndex + 1]))
                                } else if (totalDrag > threshold && currentIndex > 0) {
                                    onEvent(MainEvent.SelectPeriod(periods[currentIndex - 1]))
                                }
                            },
                        )
                    },
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 48.dp),
            ) {
                item(key = "selector") {
                    TimePeriodSelector(
                        selected = state.activePeriod,
                        onSelect = { onEvent(MainEvent.SelectPeriod(it)) },
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                val current = state.currentPalette

                if (current != null) {
                    item(key = "hero") {
                        Hero(
                            palette = current,
                            state = state,
                            showHex = showHex,
                            onToggleHex = { showHex = !showHex },
                            onShare = { onEvent(MainEvent.SharePalette(current.id)) },
                        )
                    }
                } else {
                    item(key = "empty") { EmptyHero(state) }
                }

                // A year ago this week — only meaningful beside the weekly palette.
                val onThisDay = state.onThisDay
                if (onThisDay != null && state.activePeriod == TimePeriod.WEEK) {
                    item(key = "onThisDay") {
                        SectionLabel(stringResource(R.string.on_this_day))
                        PaletteStrip(
                            colors = onThisDay.colors,
                            height = 32.dp,
                            colorNames = onThisDay.colorNames,
                            cornerRadius = 4.dp,
                        )
                        if (onThisDay.poeticDescription.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = onThisDay.poeticDescription,
                                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                color = LocalHuedTextMuted.current,
                            )
                        }
                        Spacer(modifier = Modifier.height(28.dp))
                    }
                }

                if (state.history.isNotEmpty()) {
                    item(key = "earlier") { SectionLabel(stringResource(R.string.earlier)) }

                    items(items = state.history, key = { it.id }) { palette ->
                        HistoryRow(
                            palette = palette,
                            isExpanded = state.expandedPeriodId == palette.id,
                            useWeightedBands = state.useWeightedBands,
                            onToggle = { onEvent(MainEvent.ToggleExpand(palette.id)) },
                            onShare = { onEvent(MainEvent.SharePalette(palette.id)) },
                        )
                    }
                }

                // Processing older data footer
                if (isUpdatingHistory) {
                    item(key = "processing") {
                        val updating = state.processingState as ProcessingState.UpdatingHistory
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.processing_earlier),
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalHuedTextMuted.current,
                            )
                            Text(
                                text = stringResource(R.string.count_of_total, updating.totalProcessed, updating.totalFound),
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalHuedTextFaint.current,
                            )
                        }
                    }
                }
            }

            // Content scrolls away under the header through a short fade, not a hard edge.
            val canvas = MaterialTheme.colorScheme.background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .background(Brush.verticalGradient(listOf(canvas, canvas.copy(alpha = 0f)))),
            )
        }
    }
}

@Composable
private fun Hero(
    palette: PeriodPaletteUi,
    state: MainUiState,
    showHex: Boolean,
    onToggleHex: () -> Unit,
    onShare: () -> Unit,
) {
    // Only claim "this week/month/year" when the hero palette actually covers the live period.
    // Otherwise the newest data is older, so say "most recent" instead.
    val periodWord = if (palette.isCurrentPeriod) {
        when (state.activePeriod) {
            TimePeriod.WEEK -> stringResource(R.string.this_week)
            TimePeriod.MONTH -> stringResource(R.string.this_month)
            TimePeriod.YEAR -> stringResource(R.string.this_year)
        }
    } else {
        stringResource(R.string.most_recent)
    }
    val eyebrow = if (palette.photoCount > 0) {
        stringResource(
            R.string.eyebrow_with_count,
            periodWord,
            pluralStringResource(R.plurals.images_count, palette.photoCount, palette.photoCount),
        )
    } else {
        periodWord
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextMuted.current,
        )
        if (state.streakWeeks >= 1 && state.activePeriod == TimePeriod.WEEK) {
            Text(
                text = if (state.streakWeeks == 1) {
                    stringResource(R.string.streak_one_week)
                } else {
                    pluralStringResource(R.plurals.streak_weeks, state.streakWeeks, state.streakWeeks)
                },
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
            )
        }
    }
    Spacer(modifier = Modifier.height(10.dp))

    // The palette is the screen: a tall strip whose bands name themselves.
    val toggleLabel = stringResource(R.string.cd_show_hex)
    PaletteStrip(
        colors = palette.colors,
        height = 248.dp,
        cornerRadius = 6.dp,
        colorNames = palette.colorNames,
        colorWeights = palette.colorWeights,
        useWeightedBands = state.useWeightedBands,
        bandLabels = if (showHex && palette.hexCodes.size == palette.colors.size) {
            palette.hexCodes
        } else {
            palette.colorNames
        },
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = toggleLabel,
                onClick = onToggleHex,
            ),
    )
    Spacer(modifier = Modifier.height(18.dp))

    Text(
        text = palette.periodLabel,
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = palette.poeticDescription,
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = LocalHuedTextMuted.current,
            )
            // One quiet line at most: the delight observation, or a caveat about the data.
            val note = when {
                state.delightMessage != null -> state.delightMessage
                palette.photoCount in 1..4 -> stringResource(R.string.few_photos_note)
                state.permissionState is PermissionState.Partial -> stringResource(R.string.partial_access_note)
                else -> null
            }
            if (note != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalHuedTextFaint.current,
                )
            }
        }
        PillButton(
            text = stringResource(R.string.share),
            onClick = onShare,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
    Spacer(modifier = Modifier.height(36.dp))
}

@Composable
private fun EmptyHero(state: MainUiState) {
    Spacer(modifier = Modifier.height(80.dp))
    Text(
        text = when {
            state.processingState is ProcessingState.Updating ->
                stringResource(R.string.refreshing_palette)
            state.permissionState is PermissionState.Denied ||
                state.permissionState is PermissionState.Revoked ->
                stringResource(R.string.permission_needed)
            state.permissionState is PermissionState.Partial ->
                stringResource(R.string.no_photos_partial)
            else -> stringResource(R.string.no_photos_message)
        },
        style = MaterialTheme.typography.bodyLarge,
        color = LocalHuedTextMuted.current,
    )
    if (state.processingState is ProcessingState.Updating) {
        Spacer(modifier = Modifier.height(16.dp))
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f),
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
        )
    }
    Spacer(modifier = Modifier.height(32.dp))
}

@Composable
private fun HistoryRow(
    palette: PeriodPaletteUi,
    isExpanded: Boolean,
    useWeightedBands: Boolean,
    onToggle: () -> Unit,
    onShare: () -> Unit,
) {
    val stripHeight by animateDpAsState(if (isExpanded) 168.dp else 32.dp, tween(280), label = "strip")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            )
            .padding(vertical = 9.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = palette.periodLabel,
                style = MaterialTheme.typography.bodySmall,
                color = if (isExpanded) MaterialTheme.colorScheme.onBackground else LocalHuedTextMuted.current,
            )
            if (palette.photoCount in 1..4) {
                Text(
                    text = stringResource(R.string.few_photos),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalHuedTextFaint.current,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        PaletteStrip(
            colors = palette.colors,
            height = stripHeight,
            colorNames = palette.colorNames,
            colorWeights = palette.colorWeights,
            useWeightedBands = useWeightedBands && isExpanded,
            cornerRadius = 4.dp,
            // Opening a row turns it into a small version of the hero.
            bandLabels = if (isExpanded) palette.colorNames else emptyList(),
        )

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(tween(280)) + fadeIn(tween(280, delayMillis = 80)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(160)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = palette.poeticDescription,
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = LocalHuedTextMuted.current,
                    modifier = Modifier.weight(1f),
                )
                PillButton(
                    text = stringResource(R.string.share),
                    onClick = onShare,
                    color = LocalHuedTextMuted.current,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
        }
    }
}

private val processingPalette = listOf(
    Color(0xFFCB6D51),
    Color(0xFF3B6B8A),
    Color(0xFF4A7C59),
    Color(0xFF7B6897),
    Color(0xFFC49540),
)

/**
 * The first read of the gallery. Progress is a palette strip that fills in left to right, so the
 * wait already looks like what the app is about to show.
 */
@Composable
private fun FirstRunProcessing(processing: ProcessingState.InitialProcessing) {
    val target = if (processing.totalFound > 0) {
        (processing.totalProcessed.toFloat() / processing.totalFound).coerceIn(0f, 1f)
    } else {
        0f
    }
    val fraction by animateFloatAsState(target, tween(400), label = "progress")
    val canvas = MaterialTheme.colorScheme.background

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(6.dp))
                .drawWithContent {
                    // The whole strip, with the part not read yet veiled by the canvas colour.
                    drawContent()
                    drawRect(
                        color = canvas,
                        topLeft = Offset(size.width * fraction, 0f),
                        size = Size(size.width * (1f - fraction), size.height),
                        alpha = 0.82f,
                    )
                },
        ) {
            processingPalette.forEach { color ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(color),
                )
            }
        }
        Spacer(modifier = Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.building_color_history),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (processing.totalFound > 0) {
                pluralStringResource(R.plurals.processing_progress, processing.totalFound, processing.totalProcessed, processing.totalFound)
            } else {
                stringResource(R.string.scanning_gallery)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = LocalHuedTextMuted.current,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.processing_stays_on_device),
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextFaint.current,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = LocalHuedTextFaint.current,
    )
    Spacer(modifier = Modifier.height(10.dp))
}

@Composable
private fun HeaderIcon(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp),
            tint = LocalHuedTextMuted.current,
        )
    }
}
