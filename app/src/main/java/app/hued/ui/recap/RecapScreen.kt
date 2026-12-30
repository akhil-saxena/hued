package app.hued.ui.recap

import android.app.Activity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.core.view.WindowCompat
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import app.hued.ui.components.SectionHeading
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hued.R
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import app.hued.processing.ColorNamer
import app.hued.ui.components.ContentMaxWidth
import app.hued.ui.components.PaletteStrip
import app.hued.ui.components.PillButton
import app.hued.ui.share.ShareCardRenderer
import app.hued.ui.share.ShareOverlay
import app.hued.ui.theme.LocalHuedTextFaint
import app.hued.ui.theme.LocalHuedTextMuted
import app.hued.ui.theme.inkOn
import app.hued.util.DateUtils
import app.hued.util.toComposeColor
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface RecapEntryPoint {
    fun paletteRepository(): PaletteRepository
    fun colorNamer(): ColorNamer
}

private const val PAGE_COUNT = 5
private val recapJson = Json { ignoreUnknownKeys = true }

private suspend fun loadRecap(year: Int, repository: PaletteRepository, namer: ColorNamer): RecapData? {
    fun hexes(raw: String): List<String> =
        runCatching { recapJson.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

    fun periods(type: TimePeriod, entities: List<app.hued.data.local.entity.PeriodPaletteEntity>) =
        entities.map { entity ->
            val start = LocalDate.ofEpochDay(entity.startDate)
            val hex = hexes(entity.colors)
            RecapPeriod(
                start = start,
                label = if (type == TimePeriod.WEEK) DateUtils.formatPeriodShort(type, start, LocalDate.of(year, 12, 31)) else DateUtils.formatMonth(start),
                colors = hex.map { it.toComposeColor() },
                colorNames = hex.map { namer.getName(it) },
                dominant = entity.dominantColor.toComposeColor(),
                dominantHex = entity.dominantColor.uppercase(),
                line = entity.poeticDescription,
                photoCount = entity.photoCount,
            )
        }.filter { it.start.year == year && it.colors.isNotEmpty() }

    val weeks = periods(TimePeriod.WEEK, repository.getAllPalettes(TimePeriod.WEEK).first())
    if (weeks.isEmpty()) return null
    val months = periods(TimePeriod.MONTH, repository.getAllPalettes(TimePeriod.MONTH).first()).sortedBy { it.start }

    val yearEntity = repository.getPaletteByStart(TimePeriod.YEAR, LocalDate.of(year, 1, 1).toEpochDay())
    val yearHex = yearEntity?.let { hexes(it.colors) }.orEmpty()
    val yearWeights = yearEntity?.colorWeights?.let { raw ->
        runCatching { recapJson.decodeFromString<List<Float>>(raw) }.getOrDefault(emptyList())
    }.orEmpty()

    val byStart = weeks.associateBy { it.start }
    val (top, topWeeks) = RecapMath.topColor(weeks) ?: return null
    val (brightest, softest) = RecapMath.extremes(weeks) ?: return null

    return RecapData(
        year = year,
        yearColors = yearHex.map { it.toComposeColor() },
        yearColorNames = yearHex.map { namer.getName(it) },
        yearColorWeights = yearWeights,
        totalPhotos = yearEntity?.photoCount ?: weeks.sumOf { it.photoCount },
        weeksWithPhotos = weeks.size,
        weeklyStripes = RecapMath.mondaysOf(year, LocalDate.now()).map { byStart[it]?.dominant },
        topColor = top.dominant,
        topColorName = namer.getName(top.dominantHex),
        topColorWeeks = topWeeks,
        brightestWeek = brightest,
        softestWeek = softest,
        months = months,
    )
}

/**
 * A year told in five pages: its palette, the colour that led it, every week as a stripe, the
 * brightest and softest weeks, and the months — ending with a poster to share. Tap the right side
 * to go on, the left to go back, or swipe.
 */
@Composable
fun RecapScreen(year: Int, onClose: () -> Unit) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val entryPoint = remember { EntryPointAccessors.fromApplication(context, RecapEntryPoint::class.java) }
    var data by remember { mutableStateOf<RecapData?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }

    LaunchedEffect(year) {
        data = withContext(Dispatchers.IO) {
            loadRecap(year, entryPoint.paletteRepository(), entryPoint.colorNamer())
        }
        loaded = true
    }

    val recap = data
    val pagerState = rememberPagerState(pageCount = { PAGE_COUNT })
    val scope = rememberCoroutineScope()

    // Page 2 is a wall of the year's leading colour; the chrome above it switches ink to match.
    val canvas = MaterialTheme.colorScheme.background
    val pageBackground by animateColorAsState(
        if (recap != null && pagerState.currentPage == 1) recap.topColor else canvas,
        tween(350),
        label = "recapBackground",
    )
    val chromeInk = if (recap != null && pagerState.currentPage == 1) {
        inkOn(recap.topColor)
    } else {
        MaterialTheme.colorScheme.onBackground
    }

    // The clock and the battery sit on that colour too.
    val view = LocalView.current
    val darkInk = chromeInk.luminance() < 0.5f
    DisposableEffect(view, darkInk) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = darkInk
        onDispose { if (before != null) bars?.isAppearanceLightStatusBars = before }
    }

    // The colour fills the whole display; the pages keep to a readable column inside it.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBackground)
            // Story-style: tap the left third to go back, anywhere else to go on. It covers the
            // whole display, so the space beside the column on a wide window works too.
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val step = if (offset.x < size.width / 3f) -1 else 1
                    val target = pagerState.currentPage + step
                    if (target in 0 until PAGE_COUNT) {
                        scope.launch { pagerState.animateScrollToPage(target) }
                    }
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
    Column(
        modifier = Modifier
            .widthIn(max = ContentMaxWidth)
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Progress segments + close
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = HuedSpacing.screen, end = 12.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clearAndSetSemantics { },
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(PAGE_COUNT) { index ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(chromeInk.copy(alpha = if (index <= pagerState.currentPage) 0.9f else 0.25f)),
                    )
                }
            }
            val closeLabel = stringResource(R.string.close)
            Text(
                text = "\u00D7",
                style = MaterialTheme.typography.headlineMedium,
                color = chromeInk,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = closeLabel }
                    .size(48.dp)
                    .wrapContentSize(),
            )
        }

        when {
            !loaded -> Unit
            recap == null -> Text(
                text = stringResource(R.string.recap_empty, year),
                style = MaterialTheme.typography.bodyLarge,
                color = LocalHuedTextMuted.current,
                modifier = Modifier.padding(horizontal = HuedSpacing.screen, vertical = 96.dp),
            )
            else -> HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize(),
            ) { page ->
                // Centred when there is room; scrolls when there isn't (a short window, large text).
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val room = maxHeight
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = room)
                        .padding(horizontal = HuedSpacing.screen, vertical = 12.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    when (page) {
                        0 -> TitlePage(recap)
                        1 -> TopColorPage(recap)
                        2 -> StripesPage(recap, height = room * 0.62f)
                        3 -> ExtremesPage(recap)
                        else -> MonthsPage(recap, onShare = { sharing = true })
                    }
                }
                }
            }
        }
    }
    } // Box

    if (sharing && recap != null) {
        ShareOverlay(
            key = recap,
            render = { _, dark, _ -> ShareCardRenderer.renderYearPoster(context, recap, dark) },
            onDismiss = { sharing = false },
        )
    }
}

@Composable
private fun TitlePage(recap: RecapData) {
    SectionHeading(stringResource(R.string.palette_of_the_year))
    Text(
        text = recap.year.toString(),
        style = MaterialTheme.typography.displaySmall.copy(fontSize = 88.sp, lineHeight = 92.sp, letterSpacing = (-2).sp),
        color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(modifier = Modifier.height(20.dp))
    if (recap.yearColors.isNotEmpty()) {
        PaletteStrip(
            colors = recap.yearColors,
            height = 300.dp,
            cornerRadius = HuedRadius.medium,
            colorNames = recap.yearColorNames,
            colorWeights = recap.yearColorWeights,
            useWeightedBands = true,
            bandLabels = recap.yearColorNames,
        )
        Spacer(modifier = Modifier.height(20.dp))
    }
    Text(
        text = stringResource(
            R.string.recap_totals,
            pluralStringResource(R.plurals.images_count, recap.totalPhotos, recap.totalPhotos),
            pluralStringResource(R.plurals.weeks_count, recap.weeksWithPhotos, recap.weeksWithPhotos),
        ),
        style = MaterialTheme.typography.bodyLarge,
        color = LocalHuedTextMuted.current,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.recap_tap_hint),
        style = MaterialTheme.typography.labelSmall,
        color = LocalHuedTextFaint.current,
    )
}

@Composable
private fun TopColorPage(recap: RecapData) {
    val ink = inkOn(recap.topColor)
    SectionHeading(stringResource(R.string.favorite_color), ink)
    Text(
        text = recap.topColorName,
        style = MaterialTheme.typography.displaySmall.copy(fontSize = 56.sp, lineHeight = 60.sp, letterSpacing = (-1).sp),
        color = ink,
    )
    Spacer(modifier = Modifier.height(28.dp))
    Text(
        text = pluralStringResource(R.plurals.recap_top_color_weeks, recap.topColorWeeks, recap.topColorWeeks),
        style = MaterialTheme.typography.bodyLarge,
        color = ink,
    )
}

@Composable
private fun StripesPage(recap: RecapData, height: Dp) {
    SectionHeading(stringResource(R.string.recap_week_by_week))
    val gap = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(HuedRadius.medium))
            .clearAndSetSemantics { },
    ) {
        recap.weeklyStripes.forEach { color ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(color ?: gap),
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    // The first letter of each month, where that month's stripes begin.
    val months = remember(recap) {
        RecapMath.mondaysOf(recap.year, LocalDate.MAX).take(recap.weeklyStripes.size).groupingBy { it.month }.eachCount()
    }
    Row(modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }) {
        months.forEach { (month, weeks) ->
            Text(
                text = month.getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextFaint.current,
                maxLines = 1,
                modifier = Modifier.weight(weeks.toFloat()),
            )
        }
    }
    Spacer(modifier = Modifier.height(20.dp))
    Text(
        text = stringResource(R.string.recap_stripes_caption),
        style = MaterialTheme.typography.bodyLarge,
        color = LocalHuedTextMuted.current,
    )
}

@Composable
private fun ExtremesPage(recap: RecapData) {
    ExtremeWeek(stringResource(R.string.recap_brightest_week), recap.brightestWeek)
    Spacer(modifier = Modifier.height(36.dp))
    ExtremeWeek(stringResource(R.string.recap_softest_week), recap.softestWeek)
}

@Composable
private fun ExtremeWeek(title: String, week: RecapPeriod) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = LocalHuedTextFaint.current)
        Text(week.label, style = MaterialTheme.typography.labelSmall, color = LocalHuedTextFaint.current)
    }
    Spacer(modifier = Modifier.height(10.dp))
    PaletteStrip(
        colors = week.colors,
        height = 190.dp,
        cornerRadius = HuedRadius.medium,
        colorNames = week.colorNames,
        bandLabels = week.colorNames,
    )
    if (week.line.isNotBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = week.line,
            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
            color = LocalHuedTextMuted.current,
        )
    }
}

@Composable
private fun MonthsPage(recap: RecapData, onShare: () -> Unit) {
    SectionHeading(stringResource(R.string.recap_month_by_month))
    recap.months.forEach { month ->
        Row(
            modifier = Modifier.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = month.start.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                style = MaterialTheme.typography.labelSmall,
                color = LocalHuedTextMuted.current,
                // Grows with the label's own size, so a month never touches its colours.
                modifier = Modifier.width(with(LocalDensity.current) { MaterialTheme.typography.labelSmall.fontSize.toDp() } * 3.4f),
            )
            PaletteStrip(
                colors = month.colors,
                height = 30.dp,
                cornerRadius = HuedRadius.small,
                colorNames = month.colorNames,
            )
        }
    }
    Spacer(modifier = Modifier.height(28.dp))
    PillButton(
        text = stringResource(R.string.recap_share, recap.year),
        onClick = onShare,
        color = MaterialTheme.colorScheme.onBackground,
        filled = true,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
    )
}
