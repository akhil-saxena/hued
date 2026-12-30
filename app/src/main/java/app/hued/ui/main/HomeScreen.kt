package app.hued.ui.main

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import app.hued.ui.collections.CollectionQuery
import app.hued.ui.collections.CollectionUi
import app.hued.ui.collections.CollectionsUiState
import androidx.compose.runtime.LaunchedEffect
import app.hued.ui.components.TextEntryDialog
import androidx.compose.ui.semantics.Role
import app.hued.ui.theme.Wordmark
import androidx.compose.foundation.layout.heightIn
import app.hued.ui.components.SectionHeading
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.data.model.PhotoAccess
import app.hued.data.model.ProcessingState
import app.hued.data.model.TimePeriod
import app.hued.ui.components.NudgeCard
import app.hued.ui.components.PillButton
import app.hued.ui.components.ProcessingStatus
import app.hued.ui.components.TimePeriodSelector
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted

// The home screen: the header, the tabs, and the list under them.

@Composable
internal fun HomeContent(
    state: MainUiState,
    onEvent: (MainEvent) -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPhotoAccess: () -> Unit,
    collections: CollectionsUiState,
    onCollectionsTab: Boolean,
    onShowCollectionsTab: (Boolean) -> Unit,
    onNewCollection: (CollectionQuery, String) -> Unit,
    onOpenCollectionColor: (CollectionUi, Int) -> Unit,
    onShareCollection: (PeriodPaletteUi) -> Unit,
    onDeleteCollection: (Long) -> Unit,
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

    // Week, month, year — and collections, after year, once there is one.
    val collectionCount = collections.collections.size
    val tabs = HomeTabs.shown(collectionCount)
    val tab = HomeTabs.current(onCollectionsTab, state.activePeriod, collectionCount)
    val selectTab = { chosen: HomeTab ->
        onShowCollectionsTab(chosen == HomeTab.COLLECTIONS)
        chosen.period?.let { onEvent(MainEvent.SelectPeriod(it)) }
        Unit
    }
    // Which collection leads the tab: the one last tapped, otherwise the newest.
    var leadingId by rememberSaveable { mutableStateOf<Long?>(null) }

    // Turning a period into a collection: its dates, and its name if it has one.
    val collect = { palette: PeriodPaletteUi ->
        onNewCollection(
            CollectionQuery(startDay = palette.startEpochDay, endDay = palette.endEpochDay - 1),
            palette.name.orEmpty(),
        )
    }

    val isProcessing = state.processingState is ProcessingState.InitialProcessing
    val reading = state.processingState !is ProcessingState.Ready
    // True for a few seconds after reading ends, so the end is seen and not just inferred.
    var justFinished by remember { mutableStateOf(false) }
    var wasReading by remember { mutableStateOf(false) }
    LaunchedEffect(reading) {
        if (reading) {
            wasReading = true
            justFinished = false
        } else if (wasReading) {
            wasReading = false
            justFinished = true
            delay(FINISHED_NOTE_MILLIS)
            justFinished = false
        }
    }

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
                    .pointerInput(tab, tabs) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
                            onDragEnd = {
                                val threshold = 80f
                                val step = when {
                                    totalDrag < -threshold -> 1
                                    totalDrag > threshold -> -1
                                    else -> 0
                                }
                                if (step != 0) HomeTabs.neighbour(tabs, tab, step)?.let(selectTab)
                            },
                        )
                    },
                contentPadding = PaddingValues(start = HuedSpacing.screen, end = HuedSpacing.screen, top = 8.dp, bottom = 48.dp),
            ) {
                item(key = "selector") {
                    TimePeriodSelector(tabs = tabs, selected = tab, onSelect = selectTab)
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Whatever is being read — new photos, older years, everything again — says so
                // here, at the top of every tab, with a count that moves. When it ends, one line
                // says it has, for a few seconds.
                if (reading) {
                    item(key = "status") {
                        ProcessingStatus(state.processingState)
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                } else {
                    item(key = "status") {
                        // It folds away when its time is up, so the page settles and does not jump.
                        androidx.compose.animation.AnimatedVisibility(
                            visible = justFinished,
                            enter = EnterTransition.None,
                            exit = shrinkVertically(tween(280)) + fadeOut(tween(160)),
                        ) {
                            Text(
                                text = stringResource(R.string.reading_done),
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalHuedTextMuted.current,
                                modifier = Modifier
                                    .padding(bottom = 20.dp)
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                    // The palettes stay when access is taken away, but nothing new can join them.
                    if (state.photoAccess == PhotoAccess.NONE && state.currentPalette != null) {
                        item(key = "accessLost") {
                            FlowRow(modifier = Modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(R.string.access_lost),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LocalHuedTextMuted.current,
                                    modifier = Modifier.padding(end = 12.dp),
                                )
                                PillButton(
                                    text = stringResource(R.string.photo_access),
                                    onClick = onOpenPhotoAccess,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }

                if (tab == HomeTab.COLLECTIONS) {
                    val leading = collections.collections.firstOrNull { it.id == leadingId }
                        ?: collections.collections.first()
                    item(key = "collection") {
                        CollectionHero(
                            collection = leading,
                            onOpenColor = { index -> onOpenCollectionColor(leading, index) },
                            onShare = { leading.palette?.let(onShareCollection) },
                            onDelete = { onDeleteCollection(leading.id) },
                            onNew = { onNewCollection(CollectionQuery(), "") },
                        )
                    }
                    val others = collections.collections.filter { it.id != leading.id }
                    if (others.isNotEmpty()) {
                        item(key = "others") { SectionHeading(stringResource(R.string.collections_others)) }
                        items(items = others, key = { "collection-${it.id}" }) { collection ->
                            CollectionRow(collection) { leadingId = collection.id }
                        }
                    }
                    return@LazyColumn
                }

                val current = state.currentPalette

                if (current != null) {
                    item(key = "hero") {
                        Hero(
                            palette = current,
                            state = state,
                            onOpenColor = { index -> onEvent(MainEvent.OpenColor(current.id, index)) },
                            onShare = { onEvent(MainEvent.SharePalette(current.id)) },
                            onName = { naming = current },
                            // A year is too wide a net to be worth saving as a collection.
                            onCollect = if (state.activePeriod == TimePeriod.YEAR) null else ({ collect(current) }),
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
                            onCollect = if (state.activePeriod == TimePeriod.YEAR) null else ({ collect(palette) }),
                        )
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
internal fun EmptyHero(state: MainUiState, onOpenPhotoAccess: () -> Unit) {
    Spacer(modifier = Modifier.height(80.dp))
    // While photos are being read the status line above says why this is empty; there is
    // nothing more to add until it is done.
    if (state.processingState !is ProcessingState.Ready) {
        Text(
            text = stringResource(R.string.empty_while_reading),
            style = MaterialTheme.typography.bodyLarge,
            color = LocalHuedTextMuted.current,
        )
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

/** A small text action that sits beside something bigger without competing with it. */
@Composable
internal fun QuietAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = LocalHuedTextFaint.current,
        modifier = Modifier
            .clip(RoundedCornerShape(HuedRadius.pill))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .wrapContentHeight()
            .padding(horizontal = 12.dp),
    )
}

internal const val MIN_WEEKS_FOR_YEAR_BAND = 4
private const val FINISHED_NOTE_MILLIS = 5_000L

/** This year so far: one stripe per week in that week's leading colour. Opens the insights. */
@Composable
internal fun YearBand(stripes: List<Color?>, onOpen: () -> Unit) {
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

@Composable
internal fun HeaderIcon(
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
