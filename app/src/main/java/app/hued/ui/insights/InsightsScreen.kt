package app.hued.ui.insights

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import app.hued.ui.browse.HueFamily
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.heightIn
import app.hued.ui.components.SectionHeading
import app.hued.ui.theme.HuedSpacing
import app.hued.ui.theme.HuedRadius
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.hued.R
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import app.hued.processing.ColorNamer
import app.hued.ui.components.PaletteStrip
import app.hued.ui.main.PaletteMath
import app.hued.ui.components.PillButton
import app.hued.ui.components.ScreenHeader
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
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface InsightsEntryPoint {
    fun paletteRepository(): PaletteRepository
    fun colorNamer(): ColorNamer
}

private const val BARCODE_WEEKS = 52

private data class InsightsData(
    val favoriteColor: Color?,
    val favoriteColorName: String?,
    val favoriteColorHex: String?,
    val totalPhotos: Int,
    val weeksTracked: Int,
    val longestStreak: Int,
    val currentStreak: Int,
    // The last twelve months, oldest first: each month's leading colour, or null without photos.
    val months: List<Pair<LocalDate, Color?>>,
    // The share of the past year's weeks that leaned warm, 0 to 1.
    val warmShare: Float?,
    val brightestWeek: WeekColors?,
    val quietestWeek: WeekColors?,
    // A colour family that has not led a week for a while, and for how many weeks.
    val missingHue: Pair<HueFamily, Int>?,
    // Oldest first. Null marks a week with no photos.
    val weeklyColors: List<Color?>,
    val barcodeStart: LocalDate,
    val barcodeEnd: LocalDate,
    val yearLabel: String,
    val yearColors: List<Color>,
    val yearColorNames: List<String>,
    val yearColorWeights: List<Float>,
)

/** The longest run of back-to-back weeks in [weekStarts] (epoch days of each week's Monday). */
internal fun longestWeekStreak(weekStarts: Collection<Long>): Int {
    var longest = 0
    var run = 0
    var previous: Long? = null
    for (start in weekStarts.sorted()) {
        run = if (previous != null && start - previous == 7L) run + 1 else 1
        if (run > longest) longest = run
        previous = start
    }
    return longest
}

/** The hex (from [dominantHexes]) whose near shades lead the most weeks. */
internal fun mostSeenColor(dominantHexes: List<String>): String? {
    val groups = mutableListOf<MutableList<String>>()
    for (hex in dominantHexes) {
        val color = hex.toComposeColor()
        val home = groups.firstOrNull { PaletteMath.distance(it.first().toComposeColor(), color) < PaletteMath.SAME_COLOR }
        if (home != null) home += hex else groups += mutableListOf(hex)
    }
    return groups.maxByOrNull { it.size }?.first()
}

@Composable
fun InsightsScreen(onClose: () -> Unit, onOpenRecap: (year: Int) -> Unit = {}) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val entryPoint = remember {
        EntryPointAccessors.fromApplication(context, InsightsEntryPoint::class.java)
    }
    val repository = remember { entryPoint.paletteRepository() }
    val colorNamer = remember { entryPoint.colorNamer() }

    var data by remember { mutableStateOf<InsightsData?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        data = withContext(Dispatchers.IO) {
            val json = Json { ignoreUnknownKeys = true }

            val weeks = repository.getAllPalettes(TimePeriod.WEEK).first()
            if (weeks.isEmpty()) return@withContext null

            // Group near shades together; counting exact hex codes would call almost every
            // week's colour unique and crown whichever one happened to repeat.
            val favoriteHex = mostSeenColor(weeks.map { it.dominantColor })
            val dominantByWeek = weeks.associate { it.startDate to it.dominantColor }
            val thisWeek = DateUtils.startOfWeek(LocalDate.now())
            val barcodeStart = thisWeek.minusWeeks((BARCODE_WEEKS - 1).toLong())
            val weeklyColors = (0 until BARCODE_WEEKS).map { i ->
                dominantByWeek[barcodeStart.plusWeeks(i.toLong()).toEpochDay()]?.toComposeColor()
            }

            // The past year of weeks, as colours, for the observations further down.
            val pastYear = weeks
                .filter { it.startDate >= barcodeStart.toEpochDay() }
                .map { entity ->
                    val colors = runCatching { json.decodeFromString<List<String>>(entity.colors) }
                        .getOrDefault(emptyList()).map { it.toComposeColor() }
                    WeekColors(
                        start = LocalDate.ofEpochDay(entity.startDate),
                        colors = colors,
                        dominant = entity.dominantColor.toComposeColor(),
                        photoCount = entity.photoCount,
                    )
                }
            val extremes = InsightsMath.extremes(pastYear)
            val monthColors = repository.getAllPalettes(TimePeriod.MONTH).first()
                .associate { it.startDate to it.dominantColor.toComposeColor() }
            val thisMonth = DateUtils.startOfMonth(LocalDate.now())
            val months = (11 downTo 0).map { back ->
                val month = thisMonth.minusMonths(back.toLong())
                month to monthColors[month.toEpochDay()]
            }

            val yearPalette = repository.getLatestPalette(TimePeriod.YEAR).first()
            val yearHexes: List<String> = yearPalette?.colors?.let { raw ->
                runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
            } ?: emptyList()
            val yearWeights: List<Float> = yearPalette?.colorWeights?.let { raw ->
                runCatching { json.decodeFromString<List<Float>>(raw) }.getOrDefault(emptyList())
            } ?: emptyList()

            InsightsData(
                favoriteColor = favoriteHex?.toComposeColor(),
                favoriteColorName = favoriteHex?.let { colorNamer.getName(it) },
                favoriteColorHex = favoriteHex?.uppercase(),
                totalPhotos = repository.getTotalPhotoCount(),
                weeksTracked = weeks.size,
                longestStreak = longestWeekStreak(weeks.map { it.startDate }),
                currentStreak = InsightsMath.currentStreak(weeks.mapTo(HashSet()) { it.startDate }, thisWeek),
                months = months,
                warmShare = InsightsMath.warmShare(pastYear),
                brightestWeek = extremes?.first,
                quietestWeek = extremes?.second,
                missingHue = InsightsMath.missingHue(pastYear, thisWeek),
                weeklyColors = weeklyColors,
                barcodeStart = barcodeStart,
                barcodeEnd = thisWeek,
                yearLabel = yearPalette?.let { LocalDate.ofEpochDay(it.startDate).year.toString() } ?: "",
                yearColors = yearHexes.map { it.toComposeColor() },
                yearColorNames = yearHexes.map { colorNamer.getName(it) },
                yearColorWeights = yearWeights,
            )
        }
        loaded = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = HuedSpacing.screen)
            .verticalScroll(rememberScrollState()),
    ) {
        ScreenHeader(
            title = stringResource(R.string.insights_title),
            actionLabel = stringResource(R.string.close),
            onAction = onClose,
        )
        Spacer(modifier = Modifier.height(24.dp))

        val current = data
        when {
            // Hold the space quietly while loading; the read takes a few milliseconds.
            !loaded -> Unit
            current == null -> Text(
                text = stringResource(R.string.insights_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = LocalHuedTextMuted.current,
                modifier = Modifier.padding(top = 56.dp),
            )
            else -> InsightsContent(current, onOpenRecap)
        }
    }
}

@Composable
private fun InsightsContent(data: InsightsData, onOpenRecap: (year: Int) -> Unit) {
    // ── MOST-SEEN COLOR ── a block of the colour itself, carrying its own name.
    if (data.favoriteColor != null) {
        SectionHeading(stringResource(R.string.favorite_color))
        val ink = inkOn(data.favoriteColor)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 132.dp)
                .clip(RoundedCornerShape(HuedRadius.medium))
                .background(data.favoriteColor)
                .padding(16.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            Column {
                Text(
                    text = data.favoriteColorName.orEmpty(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = ink,
                )
                Text(
                    text = data.favoriteColorHex.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ink,
                )
            }
        }
        Spacer(modifier = Modifier.height(28.dp))
    }

    // ── NUMBERS ──
    Row(modifier = Modifier.fillMaxWidth()) {
        Stat(data.totalPhotos, stringResource(R.string.total_photos), Modifier.weight(1f))
        Stat(data.weeksTracked, stringResource(R.string.weeks_tracked), Modifier.weight(1f))
    }
    Spacer(modifier = Modifier.height(16.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
        Stat(data.currentStreak, stringResource(R.string.current_streak), Modifier.weight(1f))
        Stat(data.longestStreak, stringResource(R.string.longest_streak), Modifier.weight(1f))
    }
    Spacer(modifier = Modifier.height(36.dp))

    // ── THE LAST 52 WEEKS ── one stripe per week.
    SectionHeading(stringResource(R.string.last_52_weeks))
    val gap = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(HuedRadius.medium))
            .clearAndSetSemantics { },
    ) {
        data.weeklyColors.forEach { color ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(color ?: gap),
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(monthYear(data.barcodeStart), style = MaterialTheme.typography.labelSmall, color = LocalHuedTextFaint.current)
        Text(monthYear(data.barcodeEnd), style = MaterialTheme.typography.labelSmall, color = LocalHuedTextFaint.current)
    }
    Spacer(modifier = Modifier.height(36.dp))

    // ── MONTH BY MONTH ── the colour that led each of the last twelve months.
    if (data.months.any { it.second != null }) {
        SectionHeading(stringResource(R.string.recap_month_by_month))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            data.months.forEach { (month, color) ->
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(HuedRadius.small))
                            .background(color ?: gap),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = month.month.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalHuedTextFaint.current,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(36.dp))
    }

    // ── WARM AND COOL ── how the past year's weeks divide.
    data.warmShare?.let { share ->
        val warmPercent = (share * 100).roundToInt()
        SectionHeading(stringResource(R.string.warm_and_cool))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(HuedRadius.pill))
                .clearAndSetSemantics { },
        ) {
            if (warmPercent > 0) Box(Modifier.weight(warmPercent.toFloat()).fillMaxHeight().background(WarmSide))
            if (warmPercent < 100) Box(Modifier.weight(100f - warmPercent).fillMaxHeight().background(CoolSide))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (warmPercent >= 50) R.string.weeks_leaned_warm else R.string.weeks_leaned_cool,
                if (warmPercent >= 50) warmPercent else 100 - warmPercent,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = LocalHuedTextMuted.current,
        )
        Spacer(modifier = Modifier.height(36.dp))
    }

    // ── BRIGHTEST AND QUIETEST ── the two weeks at either end of the past year.
    val brightest = data.brightestWeek
    val quietest = data.quietestWeek
    if (brightest != null && quietest != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            WeekNote(stringResource(R.string.recap_brightest_week), brightest, Modifier.weight(1f))
            WeekNote(stringResource(R.string.recap_quietest_week), quietest, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(36.dp))
    }

    // ── A COLOUR GONE QUIET ── one line, only when there is one to mention.
    data.missingHue?.let { (family, weeksAway) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(family.swatch),
            )
            Text(
                text = stringResource(R.string.missing_hue, stringResource(family.labelRes), weeksAway),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        Spacer(modifier = Modifier.height(36.dp))
    }

    // ── YEAR IN COLOR ──
    if (data.yearColors.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SectionHeading(stringResource(R.string.palette_of_the_year))
            Text(data.yearLabel, style = MaterialTheme.typography.labelMedium, color = LocalHuedTextFaint.current)
        }
        PaletteStrip(
            colors = data.yearColors,
            height = 200.dp,
            cornerRadius = HuedRadius.medium,
            colorNames = data.yearColorNames,
            colorWeights = data.yearColorWeights,
            useWeightedBands = true,
            bandLabels = data.yearColorNames,
        )
        data.yearLabel.toIntOrNull()?.let { year ->
            Spacer(modifier = Modifier.height(16.dp))
            PillButton(
                text = stringResource(R.string.recap_open, year),
                onClick = { onOpenRecap(year) },
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
    Spacer(modifier = Modifier.height(48.dp))
}

private fun monthYear(date: LocalDate): String =
    "${date.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${date.year}"

// The two ends of the warm/cool bar: the app's own terracotta and harbour blue.
private val WarmSide = Color(0xFFCB6D51)
private val CoolSide = Color(0xFF3B6B8A)

/** A labelled week: its palette as a small strip, and its dates. */
@Composable
private fun WeekNote(label: String, week: WeekColors, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        SectionHeading(label)
        PaletteStrip(colors = week.colors, height = 56.dp, cornerRadius = HuedRadius.small)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = DateUtils.formatWeek(week.start),
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextFaint.current,
        )
    }
}

@Composable
private fun Stat(value: Int, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LocalHuedTextFaint.current,
        )
    }
}
