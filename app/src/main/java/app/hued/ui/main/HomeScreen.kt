package app.hued.ui.main

import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.semantics.isTraversalGroup
import app.hued.ui.components.QuietFocus
import app.hued.ui.components.itemsAbreast
import app.hued.ui.components.PageGutter
import app.hued.ui.components.PageShape
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import app.hued.ui.collections.CollectionQuery
import app.hued.ui.collections.CollectionUi
import app.hued.ui.collections.CollectionsUiState
import app.hued.ui.components.TextEntryDialog
import app.hued.ui.theme.Wordmark
import androidx.compose.foundation.layout.heightIn
import app.hued.ui.components.SectionHeading
import app.hued.ui.components.SectionLabel
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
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
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.LocalDate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.data.model.PhotoAccess
import app.hued.data.model.ProcessingState
import app.hued.data.model.TimePeriod
import app.hued.ui.components.PillButton
import app.hued.ui.components.Gap
import app.hued.ui.components.ProcessingStatus
import app.hued.ui.components.PeriodPill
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
) {
    // The palette being named, while the dialog for it is up.
    var naming by remember { mutableStateOf<Pair<TimePeriod, PeriodPaletteUi>?>(null) }
    naming?.let { (period, palette) ->
        val word = stringResource(
            when (period) {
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

    // The pages, one per tab. Where home is is kept outside, by period and by the collections
    // choice: the pager starts from that, reports where it comes to rest, and follows when it is
    // changed from elsewhere (a tapped note, a collection just saved).
    val shownTabs by rememberUpdatedState(tabs)
    val pager = remember { PagerState(currentPage = tabs.indexOf(tab)) { shownTabs.size } }
    val listStates = HomeTab.entries.associateWith { rememberLazyListState() }
    val scope = rememberCoroutineScope()
    var pillShown by remember { mutableStateOf(true) }
    val select by rememberUpdatedState(selectTab)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { settled ->
            val at = shownTabs.getOrNull(settled) ?: return@collect
            select(at)
            pillShown = true
            // The pages left behind go back to their top, ready to be swiped to again.
            listStates.forEach { (other, list) -> if (other != at) list.scrollToItem(0) }
        }
    }
    LaunchedEffect(tab, tabs.size) {
        val index = tabs.indexOf(tab)
        if (!pager.isScrollInProgress && pager.settledPage != index) {
            pager.animateScrollToPage(index, animationSpec = tween(PAGE_MILLIS))
        }
    }
    // Dragging along the pill moves the pages with it; null is letting go.
    val pillDrag = remember { Channel<Float?>(Channel.UNLIMITED) }
    LaunchedEffect(pager) {
        for (first in pillDrag) {
            if (first == null) continue
            // Taken over by a finger on the page, or a tap: that wins, and this drag is dropped.
            launch {
                pager.scroll(MutatePriority.UserInput) {
                    var dragged: Float? = first
                    while (dragged != null) {
                        scrollBy(dragged * pager.layoutInfo.pageSize)
                        dragged = pillDrag.receive()
                    }
                }
                pager.animateScrollToPage(pager.currentPage)
            }.join()
        }
    }
    val pillOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -PILL_SLOP) pillShown = false else if (available.y > PILL_SLOP) pillShown = true
                return Offset.Zero
            }
        }
    }
    val onList = listStates.getValue(tab)
    val atAnEnd by remember(onList) { derivedStateOf { !onList.canScrollBackward || !onList.canScrollForward } }
    val keepPill = rememberTouchExploration()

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

        // The pages sit side by side and move with the finger.
        BoxWithConstraints(modifier = Modifier.weight(1f).nestedScroll(pillOnScroll).semantics { isTraversalGroup = true }) {
            val shape = PageShape.of(maxWidth, maxHeight)
            // Before there is anything to put beside it, the palette has the width to itself.
            val split = shape == PageShape.SIDE_BY_SIDE && state.pages.values.any { it.history.isNotEmpty() }
            // In a wide window the palette takes the height there is, less its title and the pill.
            val heroHeight = when (shape) {
                PageShape.COLUMN -> 248.dp
                PageShape.BROAD -> 320.dp
                PageShape.SIDE_BY_SIDE -> (maxHeight - 260.dp).coerceIn(160.dp, 480.dp)
            }
            val abreast = PageShape.rowsAbreast(if (shape == PageShape.SIDE_BY_SIDE) (maxWidth - PageGutter) / 2 else maxWidth)
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                key = { shownTabs.getOrNull(it)?.name ?: it },
            ) { index ->
                val pageTab = shownTabs.getOrNull(index) ?: return@HorizontalPager
                val period = pageTab.period
                // The collection at the top of its tab. None: the last one has just been deleted, and
                // this page is about to go too.
                val leading = collections.collections.firstOrNull { it.id == leadingId }
                    ?: collections.collections.firstOrNull()
                val page = period?.let { state.pages[it] }
                val current = page?.current
                // A year with enough in it can be looked back on, from its own menu.
                val recapOf = { palette: PeriodPaletteUi ->
                    val year = LocalDate.ofEpochDay(palette.startEpochDay).year
                    if (period == TimePeriod.YEAR && year in state.recapYears) RecapLink(year) { onOpenRecap(year) } else null
                }

                // What leads the page: what is being read, and the palette itself.
                val lead: LazyListScope.() -> Unit = {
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
                                        .semantics { if (pageTab == tab) liveRegion = LiveRegionMode.Polite },
                                )
                            }
                        }
                        // The palettes stay when access is taken away, but nothing new can join them.
                        if (state.photoAccess == PhotoAccess.NONE && state.currentPalette != null) {
                            item(key = "accessLost") {
                                Text(
                                    text = stringResource(R.string.access_lost) + " \u203A",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LocalHuedTextMuted.current,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            onClickLabel = stringResource(R.string.photo_access),
                                            onClick = onOpenPhotoAccess,
                                        )
                                        .heightIn(min = 48.dp)
                                        .wrapContentHeight(),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }
                    if (period == null) {
                        if (leading != null) {
                            item(key = "collection") {
                                CollectionHero(
                                    collection = leading,
                                    height = heroHeight,
                                    onOpenColor = { index -> onOpenCollectionColor(leading, index) },
                                    onShare = { leading.palette?.let(onShareCollection) },
                                    onDelete = { onDeleteCollection(leading.id) },
                                )
                            }
                        }
                    } else {
                        if (current != null) {
                            item(key = "hero") {
                                Hero(
                                    palette = current,
                                    period = period,
                                    height = heroHeight,
                                    state = state,
                                    onOpenColor = { index -> onEvent(MainEvent.OpenColor(current.id, index)) },
                                    onShare = { onEvent(MainEvent.SharePalette(current.id)) },
                                    onName = { naming = period to current },
                                    // A year is too wide a net to be worth saving as a collection.
                                    onCollect = if (period == TimePeriod.YEAR) null else ({ collect(current) }),
                                    onRecap = recapOf(current),
                                )
                            }
                        } else if (page != null) {
                            item(key = "empty") { EmptyHero(state, onOpenPhotoAccess) }
                        }
                    }
                }
                // Everything after it.
                val rest: LazyListScope.() -> Unit = {
                    if (period == null) {
                        val others = collections.collections.filter { it.id != leading?.id }
                        if (others.isNotEmpty()) {
                            item(key = "others") { SectionHeading(stringResource(R.string.collections_others)) }
                            itemsAbreast(others, abreast, key = { "collection-${it.id}" }) { collection ->
                                CollectionRow(collection) { leadingId = collection.id }
                            }
                        }
                        // Making another comes after the ones there are.
                        item(key = "newCollection") {
                            Gap(12.dp)
                            PillButton(
                                text = stringResource(R.string.collection_new),
                                onClick = { onNewCollection(CollectionQuery(), "") },
                                color = LocalHuedTextMuted.current,
                            )
                        }
                    } else {
                        // The year so far, a stripe a week, on the year's own page. It leads on to the insights.
                        if (period == TimePeriod.YEAR && state.yearStripes.count { it != null } >= MIN_WEEKS_FOR_YEAR_BAND) {
                            item(key = "yearBand") { YearBand(state.yearStripes, onOpenInsights) }
                        }

                        // Then and now: the same week, or the same month, one year back.
                        val yearAgo = state.yearAgo[period]
                        if (yearAgo != null) {
                            item(key = "yearAgo") {
                                YearAgo(
                                    then = yearAgo,
                                    now = current,
                                    period = period,
                                    isOpen = yearAgoOpen,
                                    onToggle = { yearAgoOpen = !yearAgoOpen },
                                    onOpenColor = { index -> onEvent(MainEvent.OpenColor(yearAgo.id, index)) },
                                )
                            }
                        }

                        if (page != null && page.history.isNotEmpty()) {
                            item(key = "earlier") { SectionHeading(stringResource(R.string.earlier)) }

                            itemsAbreast(page.history, abreast, key = { it.id }) { palette ->
                                HistoryRow(
                                    palette = palette,
                                    isExpanded = state.expandedPeriodId == palette.id,
                                    useWeightedBands = state.useWeightedBands,
                                    onToggle = { onEvent(MainEvent.ToggleExpand(palette.id)) },
                                    onOpenColor = { index -> onEvent(MainEvent.OpenColor(palette.id, index)) },
                                    onShare = { onEvent(MainEvent.SharePalette(palette.id)) },
                                    onName = { naming = period to palette },
                                    onCollect = if (period == TimePeriod.YEAR) null else ({ collect(palette) }),
                                    onRecap = recapOf(palette),
                                )
                            }
                        }
                    }
                }
                val edges = PaddingValues(
                    start = HuedSpacing.screen,
                    end = HuedSpacing.screen,
                    top = 8.dp,
                    // Clear of the pill, so the last row can be read and tapped.
                    bottom = 96.dp,
                )
                if (split) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            contentPadding = PaddingValues(
                                start = HuedSpacing.screen,
                                end = PageGutter / 2,
                                top = 8.dp,
                                bottom = 96.dp,
                            ),
                            content = lead,
                        )
                        LazyColumn(
                            state = listStates.getValue(pageTab),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            contentPadding = PaddingValues(
                                start = PageGutter / 2,
                                end = HuedSpacing.screen,
                                top = 8.dp,
                                bottom = 32.dp,
                            ),
                            content = rest,
                        )
                    }
                } else {
                    LazyColumn(state = listStates.getValue(pageTab), modifier = Modifier.fillMaxSize(), contentPadding = edges) {
                        lead()
                        rest()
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

            // Slips away while reading on, and is back at the first move up.
            androidx.compose.animation.AnimatedVisibility(
                visible = split || pillShown || pager.isScrollInProgress || atAnEnd || keepPill,
                enter = fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 2 },
                exit = fadeOut(tween(140)) + slideOutVertically(tween(200)) { it / 2 },
                modifier = Modifier
                    // Side by side, it sits under the palette, clear of the list, and can stay.
                    .align(if (split) Alignment.BottomStart else Alignment.BottomCenter)
                    .then(if (split) Modifier.fillMaxWidth(0.5f).wrapContentWidth() else Modifier)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    // Read out before the page, or it would only be reached after every week there is.
                    .semantics {
                        isTraversalGroup = true
                        traversalIndex = -1f
                    },
            ) {
                PeriodPill(
                    tabs = tabs,
                    selected = shownTabs.getOrElse(pager.targetPage) { tab },
                    position = { pager.currentPage + pager.currentPageOffsetFraction },
                    onSelect = { chosen ->
                        scope.launch {
                            if (chosen == shownTabs.getOrNull(pager.currentPage)) {
                                listStates.getValue(chosen).animateScrollToItem(0)
                            } else {
                                pager.animateScrollToPage(shownTabs.indexOf(chosen), animationSpec = tween(PAGE_MILLIS))
                            }
                        }
                    },
                    onDrag = { dragged -> pillDrag.trySend(dragged) },
                    onDragEnd = { pillDrag.trySend(null) },
                )
            }
        }
    }
}

/** How long the pages take to cross when a tab is tapped. */
private const val PAGE_MILLIS = 320

/** A scroll smaller than this, in pixels, is a finger resting and not a direction. */
private const val PILL_SLOP = 4f

/** Whether a screen reader is finding its way by touch, when nothing may slip off the screen. */
@Composable
private fun rememberTouchExploration(): Boolean {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(AccessibilityManager::class.java) }
    var on by remember { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return on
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
                indication = QuietFocus.Row,
                onClickLabel = stringResource(R.string.insights),
                onClick = onOpen,
            ),
    ) {
        SectionLabel(label)
        Gap(HuedSpacing.labelGap)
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
        Gap(HuedSpacing.section)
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
