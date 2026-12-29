package app.hued.ui.insights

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
            .padding(horizontal = 24.dp)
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
        SectionLabel(stringResource(R.string.favorite_color))
        val ink = inkOn(data.favoriteColor)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(6.dp))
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
                    color = ink.copy(alpha = 0.8f),
                )
            }
        }
        Spacer(modifier = Modifier.height(28.dp))
    }

    // ── NUMBERS ──
    Row(modifier = Modifier.fillMaxWidth()) {
        Stat(data.totalPhotos, stringResource(R.string.total_photos), Modifier.weight(1f))
        Stat(data.weeksTracked, stringResource(R.string.weeks_tracked), Modifier.weight(1f))
        Stat(data.longestStreak, stringResource(R.string.longest_streak), Modifier.weight(1f))
    }
    Spacer(modifier = Modifier.height(36.dp))

    // ── THE LAST 52 WEEKS ── one stripe per week.
    SectionLabel(stringResource(R.string.last_52_weeks))
    val gap = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(6.dp))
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
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.last_52_weeks_hint),
        style = MaterialTheme.typography.labelSmall,
        color = LocalHuedTextFaint.current,
    )
    Spacer(modifier = Modifier.height(36.dp))

    // ── YEAR IN COLOR ──
    if (data.yearColors.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SectionLabel(stringResource(R.string.palette_of_the_year))
            Text(data.yearLabel, style = MaterialTheme.typography.labelMedium, color = LocalHuedTextFaint.current)
        }
        PaletteStrip(
            colors = data.yearColors,
            height = 200.dp,
            cornerRadius = 6.dp,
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

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = LocalHuedTextFaint.current,
        modifier = Modifier.padding(bottom = 10.dp),
    )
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
