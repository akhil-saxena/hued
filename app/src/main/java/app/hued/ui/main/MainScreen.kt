package app.hued.ui.main

import androidx.compose.runtime.LaunchedEffect
import app.hued.ui.collections.CollectionsScreen
import app.hued.ui.components.TextEntryDialog
import androidx.compose.ui.semantics.Role
import app.hued.ui.theme.Wordmark
import androidx.compose.foundation.layout.heightIn
import app.hued.ui.components.SectionHeading
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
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
import app.hued.data.model.PhotoAccess
import app.hued.data.model.ProcessingState
import app.hued.data.model.TimePeriod
import app.hued.ui.access.PhotoAccessActions
import app.hued.ui.access.PhotoAccessScreen
import app.hued.ui.browse.BrowseScreen
import app.hued.ui.components.CenteredContent
import app.hued.ui.components.NudgeCard
import app.hued.ui.components.PaletteStrip
import app.hued.ui.components.PillButton
import app.hued.ui.components.ProcessingStatus
import app.hued.ui.components.TimePeriodSelector
import app.hued.ui.devtools.DevToolsScreen
import app.hued.ui.insights.InsightsScreen
import app.hued.ui.recap.RecapScreen
import app.hued.ui.settings.SettingsScreen
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

/** The screens reachable from home. Order matters: a later screen slides in from the right. */
private enum class Screen { HOME, BROWSE, COLLECTIONS, INSIGHTS, RECAP, SETTINGS, PHOTO_ACCESS, DEV_TOOLS }

@Composable
fun MainScreen(
    accessActions: PhotoAccessActions,
    viewModel: MainViewModel = hiltViewModel(),
    // The year whose recap a tapped note asked for.
    openRecapYear: Int? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    // The year the recap is showing, and the screen to go back to when it closes.
    var recapYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var recapFrom by rememberSaveable { mutableStateOf(Screen.HOME) }
    // Photo access opens from settings and from the empty home screen; it closes back to either.
    var accessFrom by rememberSaveable { mutableStateOf(Screen.SETTINGS) }
    val openPhotoAccess = {
        viewModel.onEvent(MainEvent.OpenPhotoAccess)
        accessFrom = screen
        screen = Screen.PHOTO_ACCESS
    }
    // A colour handed to browse by "find weeks" on a colour sheet.
    var browseColor by rememberSaveable { mutableStateOf<String?>(null) }
    val findColor = { hex: String ->
        browseColor = hex
        screen = Screen.BROWSE
    }
    val openRecap = { year: Int ->
        recapYear = year
        recapFrom = screen
        screen = Screen.RECAP
    }

    // The Monday notification is offered by a card on the home screen; only a "yes" there
    // brings up the system's own permission dialog.
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* either answer is fine — the notification is optional */ }

    // Once: turning the phone must not reopen a recap that has been closed.
    var recapNoteHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openRecapYear) {
        if (openRecapYear != null && !recapNoteHandled) {
            recapNoteHandled = true
            openRecap(openRecapYear)
        }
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
        // The recap paints whole pages in colour, so it lays itself out edge to edge. Every other
        // screen is a column, held to a readable width on tablets and unfolded phones.
        if (current == Screen.RECAP) {
            RecapScreen(
                year = recapYear ?: java.time.LocalDate.now().year,
                onClose = { screen = recapFrom },
            )
        } else CenteredContent {
        when (current) {
            Screen.HOME -> HomeContent(
                state = state,
                onEvent = viewModel::onEvent,
                onOpenBrowse = { screen = Screen.BROWSE },
                onOpenInsights = { screen = Screen.INSIGHTS },
                onOpenSettings = { screen = Screen.SETTINGS },
                onOpenPhotoAccess = openPhotoAccess,
                onOpenRecap = openRecap,
                onAcceptNotifications = {
                    viewModel.onEvent(MainEvent.NotificationNudgeAnswered(accepted = true))
                    if (Build.VERSION.SDK_INT >= 33) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            )
            Screen.BROWSE -> BrowseScreen(
                onClose = {
                    browseColor = null
                    screen = Screen.HOME
                },
                onOpenCollections = { screen = Screen.COLLECTIONS },
                initialColorHex = browseColor,
            )
            Screen.COLLECTIONS -> CollectionsScreen(
                onClose = { screen = Screen.BROWSE },
                onFindColor = findColor,
            )
            Screen.INSIGHTS -> InsightsScreen(onClose = { screen = Screen.HOME }, onOpenRecap = openRecap)
            Screen.RECAP -> Unit // drawn full-bleed below
            Screen.PHOTO_ACCESS -> PhotoAccessScreen(
                access = state.photoAccess,
                grantedFolders = state.grantedFolders,
                folders = state.folders,
                processingState = state.processingState,
                permissionRefused = state.photosPermissionRefused,
                actions = accessActions,
                onRemoveFolder = { viewModel.onEvent(MainEvent.RemoveFolder(it)) },
                onToggleFolder = { path, include ->
                    viewModel.onEvent(MainEvent.ToggleFolder(path, include))
                },
                onClose = {
                    viewModel.onEvent(MainEvent.ClosePhotoAccess)
                    screen = accessFrom
                },
            )
            Screen.SETTINGS -> SettingsScreen(
                photoAccess = state.photoAccess,
                grantedFolderCount = state.grantedFolderCount,
                onOpenPhotoAccess = openPhotoAccess,
                onReprocess = {
                    // Which screen is showing is decided here, not in the view model. Confirming
                    // the re-read used to raise the event and nothing else, so settings stayed
                    // up, still holding the same unsaved changes, and asked again on every "done".
                    // Home is where the progress is shown.
                    viewModel.onEvent(MainEvent.ReprocessGallery)
                    screen = Screen.HOME
                },
                onClose = { screen = Screen.HOME },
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

    state.colorSheet?.let { sheet ->
        ColorSheet(
            sheet = sheet,
            onDismiss = { viewModel.onEvent(MainEvent.CloseColor) },
            onFind = {
                viewModel.onEvent(MainEvent.CloseColor)
                findColor(sheet.hex)
            },
        )
    }
}

@Composable
private fun HomeContent(
    state: MainUiState,
    onEvent: (MainEvent) -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPhotoAccess: () -> Unit,
    onOpenRecap: (year: Int) -> Unit,
    onAcceptNotifications: () -> Unit,
) {
    // The palette being named, while the dialog for it is up.
    var naming by remember { mutableStateOf<PeriodPaletteUi?>(null) }
    naming?.let { palette ->
        val word = stringResource(
            when (state.activePeriod) {
                TimePeriod.WEEK -> R.string.period_week
                TimePeriod.MONTH -> R.string.period_month
                TimePeriod.YEAR -> R.string.period_year
            },
        )
        TextEntryDialog(
            title = stringResource(R.string.name_period_title, word),
            initial = palette.name.orEmpty(),
            placeholder = stringResource(R.string.name_placeholder),
            confirmLabel = stringResource(R.string.save),
            dismissLabel = stringResource(R.string.cancel),
            onConfirm = { name ->
                onEvent(MainEvent.NamePeriod(palette.id, name))
                naming = null
            },
            onDismiss = { naming = null },
        )
    }

    // Whether the "a year ago" palette is opened up into a labelled strip.
    var yearAgoOpen by rememberSaveable { mutableStateOf(false) }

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
                .padding(start = HuedSpacing.screen, end = 12.dp, top = 8.dp)
                .heightIn(min = 56.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wordmark()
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
                contentPadding = PaddingValues(start = HuedSpacing.screen, end = HuedSpacing.screen, top = 8.dp, bottom = 48.dp),
            ) {
                item(key = "selector") {
                    TimePeriodSelector(
                        selected = state.activePeriod,
                        onSelect = { onEvent(MainEvent.SelectPeriod(it)) },
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }

                val current = state.currentPalette

                // New photos being read into palettes that already exist: one quiet line.
                if (current != null && state.processingState is ProcessingState.Updating) {
                    item(key = "status") {
                        ProcessingStatus(state.processingState)
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                if (current != null) {
                    item(key = "hero") {
                        Hero(
                            palette = current,
                            state = state,
                            onOpenColor = { index -> onEvent(MainEvent.OpenColor(current.id, index)) },
                            onShare = { onEvent(MainEvent.SharePalette(current.id)) },
                            onName = { naming = current },
                        )
                    }

                    // Around the turn of the year: the recap of the year that is ending.
                    val recapYear = state.recapYear
                    if (recapYear != null) {
                        item(key = "recap") {
                            NudgeCard(
                                title = stringResource(R.string.recap_card_title, recapYear),
                                body = stringResource(R.string.recap_card_body),
                                acceptLabel = stringResource(R.string.recap_card_open),
                                onAccept = { onOpenRecap(recapYear) },
                                declineLabel = stringResource(R.string.not_now),
                                onDecline = { onEvent(MainEvent.DismissRecapCard) },
                            )
                            Spacer(modifier = Modifier.height(28.dp))
                        }
                    }

                    // Asked once, here, with a reason — not by a system dialog out of nowhere.
                    // One invitation at a time: this one waits until the recap card is gone.
                    if (state.showNotificationNudge && recapYear == null) {
                        item(key = "notify") {
                            NudgeCard(
                                title = stringResource(R.string.notify_card_title),
                                body = stringResource(R.string.notify_card_body),
                                acceptLabel = stringResource(R.string.notify_card_yes),
                                onAccept = onAcceptNotifications,
                                declineLabel = stringResource(R.string.not_now),
                                onDecline = { onEvent(MainEvent.NotificationNudgeAnswered(accepted = false)) },
                            )
                            Spacer(modifier = Modifier.height(28.dp))
                        }
                    }
                } else {
                    item(key = "empty") { EmptyHero(state, onOpenPhotoAccess) }
                }

                // The year so far, a stripe a week. It gives the screen a second thing to look at
                // and leads on to the insights.
                if (state.yearStripes.count { it != null } >= MIN_WEEKS_FOR_YEAR_BAND) {
                    item(key = "yearBand") { YearBand(state.yearStripes, onOpenInsights) }
                }

                // Then and now: the same week, or the same month, one year back.
                val yearAgo = state.yearAgo[state.activePeriod]
                if (yearAgo != null) {
                    item(key = "yearAgo") {
                        YearAgo(
                            then = yearAgo,
                            now = current,
                            period = state.activePeriod,
                            isOpen = yearAgoOpen,
                            onToggle = { yearAgoOpen = !yearAgoOpen },
                            onOpenColor = { index -> onEvent(MainEvent.OpenColor(yearAgo.id, index)) },
                        )
                    }
                }

                if (state.history.isNotEmpty()) {
                    item(key = "earlier") { SectionHeading(stringResource(R.string.earlier)) }

                    items(items = state.history, key = { it.id }) { palette ->
                        HistoryRow(
                            palette = palette,
                            isExpanded = state.expandedPeriodId == palette.id,
                            useWeightedBands = state.useWeightedBands,
                            onToggle = { onEvent(MainEvent.ToggleExpand(palette.id)) },
                            onOpenColor = { index -> onEvent(MainEvent.OpenColor(palette.id, index)) },
                            onShare = { onEvent(MainEvent.SharePalette(palette.id)) },
                            onName = { naming = palette },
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
    onOpenColor: (index: Int) -> Unit,
    onShare: () -> Unit,
    onName: () -> Unit,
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

    // The palette is the screen: a tall strip whose bands name themselves. Tap a band for that
    // colour and its photos; press and hold to copy the whole palette.
    val context = LocalContext.current
    val copied = stringResource(R.string.copied_palette)
    PaletteStrip(
        colors = palette.colors,
        height = 248.dp,
        cornerRadius = HuedRadius.medium,
        colorNames = palette.colorNames,
        colorWeights = palette.colorWeights,
        useWeightedBands = state.useWeightedBands,
        bandLabels = palette.colorNames,
        onBandClick = onOpenColor,
        onBandClickLabel = stringResource(R.string.cd_open_color),
        onLongClick = {
            copyToClipboard(
                context,
                PaletteMath.asText(palette.periodLabel, palette.colorNames, palette.hexCodes),
                copied,
            )
        },
        onLongClickLabel = stringResource(R.string.cd_copy_palette),
    )
    Spacer(modifier = Modifier.height(18.dp))

    // The title is the name when the period has one, with its dates in small under it.
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = palette.title,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        QuietAction(stringResource(if (palette.name == null) R.string.name else R.string.rename), onName)
    }
    if (palette.name != null) {
        Text(
            text = palette.periodLabel,
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextMuted.current,
        )
    }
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
                state.photoAccess == PhotoAccess.SELECTED -> stringResource(R.string.partial_access_note)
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
private fun EmptyHero(state: MainUiState, onOpenPhotoAccess: () -> Unit) {
    Spacer(modifier = Modifier.height(80.dp))
    if (state.processingState is ProcessingState.Updating) {
        ProcessingStatus(state.processingState)
        Spacer(modifier = Modifier.height(32.dp))
        return
    }
    Text(
        text = when (state.photoAccess) {
            PhotoAccess.NONE -> stringResource(R.string.permission_denied_message)
            PhotoAccess.SELECTED -> stringResource(R.string.no_photos_partial)
            else -> stringResource(R.string.no_photos_message)
        },
        style = MaterialTheme.typography.bodyLarge,
        color = LocalHuedTextMuted.current,
    )
    // With nothing to read, or only a hand-picked few, the way forward is the access screen.
    if (state.photoAccess == PhotoAccess.NONE || state.photoAccess == PhotoAccess.SELECTED) {
        Spacer(modifier = Modifier.height(16.dp))
        PillButton(
            text = stringResource(R.string.photo_access),
            onClick = onOpenPhotoAccess,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
    Spacer(modifier = Modifier.height(32.dp))
}

/**
 * The same week or month a year back. Closed it is a slim strip with one line on how the mood has
 * moved; a tap opens it into a labelled strip like the hero.
 */
@Composable
private fun YearAgo(
    then: PeriodPaletteUi,
    now: PeriodPaletteUi?,
    period: TimePeriod,
    isOpen: Boolean,
    onToggle: () -> Unit,
    onOpenColor: (index: Int) -> Unit,
) {
    val stripHeight by animateDpAsState(if (isOpen) 168.dp else 32.dp, tween(280), label = "yearAgo")
    val periodWord = stringResource(
        when (period) {
            TimePeriod.WEEK -> R.string.period_week
            TimePeriod.MONTH -> R.string.period_month
            TimePeriod.YEAR -> R.string.period_year
        },
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.year_ago, periodWord),
                style = MaterialTheme.typography.labelMedium,
                color = LocalHuedTextFaint.current,
            )
            Text(
                text = then.periodLabel,
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        PaletteStrip(
            colors = then.colors,
            height = stripHeight,
            colorNames = then.colorNames,
            cornerRadius = HuedRadius.small,
            bandLabels = if (isOpen) then.colorNames else emptyList(),
            onBandClick = if (isOpen) onOpenColor else null,
            onBandClickLabel = stringResource(R.string.cd_open_color),
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (now != null) {
            val comparison = when (PaletteMath.compare(now.colors, then.colors)) {
                Comparison.WARMER -> R.string.compare_warmer
                Comparison.COOLER -> R.string.compare_cooler
                Comparison.BRIGHTER -> R.string.compare_brighter
                Comparison.SOFTER -> R.string.compare_softer
                Comparison.SIMILAR -> R.string.compare_similar
            }
            Text(
                text = stringResource(comparison, periodWord),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (then.poeticDescription.isNotBlank()) {
            Text(
                text = then.poeticDescription,
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = LocalHuedTextMuted.current,
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun HistoryRow(
    palette: PeriodPaletteUi,
    isExpanded: Boolean,
    useWeightedBands: Boolean,
    onToggle: () -> Unit,
    onOpenColor: (index: Int) -> Unit,
    onShare: () -> Unit,
    onName: () -> Unit,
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
                text = palette.name?.let { stringResource(R.string.eyebrow_with_count, it, palette.periodLabel) }
                    ?: palette.periodLabel,
                style = MaterialTheme.typography.bodySmall,
                color = if (isExpanded) MaterialTheme.colorScheme.onBackground else LocalHuedTextMuted.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            if (palette.photoCount > 0) {
                Text(
                    text = pluralStringResource(R.plurals.images_count, palette.photoCount, palette.photoCount),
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
            cornerRadius = HuedRadius.small,
            // Opening a row turns it into a small version of the hero.
            bandLabels = if (isExpanded) palette.colorNames else emptyList(),
            // Closed, a tap anywhere opens the row; open, each band is its own button.
            onBandClick = if (isExpanded) onOpenColor else null,
            onBandClickLabel = stringResource(R.string.cd_open_color),
        )

        // Closed, the row still says something: the palette's line, in one quiet line.
        if (!isExpanded && palette.poeticDescription.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = palette.poeticDescription,
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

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
                QuietAction(stringResource(if (palette.name == null) R.string.name else R.string.rename), onName)
                PillButton(
                    text = stringResource(R.string.share),
                    onClick = onShare,
                    color = LocalHuedTextMuted.current,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

/** A small text action that sits beside something bigger without competing with it. */
@Composable
private fun QuietAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = LocalHuedTextFaint.current,
        modifier = Modifier
            .clip(RoundedCornerShape(HuedRadius.pill))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
    )
}

private const val MIN_WEEKS_FOR_YEAR_BAND = 4

/** This year so far: one stripe per week in that week's leading colour. Opens the insights. */
@Composable
private fun YearBand(stripes: List<Color?>, onOpen: () -> Unit) {
    val gap = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)
    val label = stringResource(R.string.year_so_far)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(R.string.insights),
                onClick = onOpen,
            ),
    ) {
        SectionHeading(label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(HuedRadius.small)),
        ) {
            stripes.forEach { color ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(color ?: gap),
                )
            }
        }
        Spacer(modifier = Modifier.height(HuedSpacing.section))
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
            .padding(horizontal = HuedSpacing.screen),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(HuedRadius.medium))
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
