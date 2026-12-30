package app.hued.ui.devtools

import app.hued.data.model.TimePeriod
import app.hued.data.model.PeriodKey
import kotlinx.coroutines.flow.first
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.hued.data.AppSettings
import app.hued.data.SettingsStore
import androidx.core.graphics.ColorUtils
import app.hued.data.local.entity.PaletteResultEntity
import app.hued.util.DateUtils
import java.time.ZoneId
import app.hued.data.repository.PaletteRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.Locale
import kotlin.random.Random

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DevToolsEntryPoint {
    fun paletteRepository(): PaletteRepository
    fun settingsStore(): SettingsStore
    fun galleryProcessor(): app.hued.processing.GalleryProcessor
}

private val json = Json { ignoreUnknownKeys = true }

@Composable
fun DevToolsScreen(onClose: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entryPoint = remember {
        EntryPointAccessors.fromApplication(context, DevToolsEntryPoint::class.java)
    }
    val settingsProvider = remember { entryPoint.settingsStore() }

    val settings by settingsProvider.settingsFlow.collectAsState(initial = AppSettings())

    var seedStatus by remember { mutableStateOf<String?>(null) }
    Column(modifier = Modifier.padding(24.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Dev Tools",
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                text = "✕",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .clickable { onClose() }
                    .padding(8.dp),
            )
        }
        Spacer(modifier = Modifier.height(24.dp))

        // Palette depth
        Text(
            text = "Palette depth: ${settings.paletteDepth} colors",
            style = MaterialTheme.typography.bodyMedium,
        )
        Slider(
            value = settings.paletteDepth.toFloat(),
            onValueChange = { newValue ->
                scope.launch { settingsProvider.setPaletteDepth(newValue.toInt()) }
            },
            valueRange = 3f..15f,
            steps = 11,
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Weighted bands
        DevToolToggle(
            label = "Weighted color bands",
            checked = settings.weightedBands,
            onToggle = { scope.launch { settingsProvider.setWeightedBands(!settings.weightedBands) } },
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Seed test data
        Button(
            onClick = {
                seedStatus = "Seeding…"
                scope.launch {
                    seedTestData(context)
                    onClose()
                }
            },
        ) {
            Text("Seed 2 years of test data")
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Reprocess gallery — closes dev tools to show progress on main screen
        Button(
            onClick = {
                app.hued.processing.ProcessingService.start(context, app.hued.processing.ProcessingMode.FRESH)
                onClose()
            },
        ) {
            Text("Reprocess gallery")
        }

        seedStatus?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Two years of made-up photos, then the real palette builder run over them — so weeks, months,
 * years, insights and the recap are all built the way they are for real photos, and agree with
 * one another. Each week has its own mood: a place or two (sea, forest, city at night, a market…)
 * that drifts with the time of year, a different number of photos, and now and then no photos.
 */
private suspend fun seedTestData(context: Context) = withContext(Dispatchers.IO) {
    val entryPoint = EntryPointAccessors.fromApplication(context, DevToolsEntryPoint::class.java)
    val repo = entryPoint.paletteRepository()
    val zone = ZoneId.systemDefault()
    val rng = Random(42)

    repo.clearCheckpoint()
    repo.deleteAllPalettes()
    repo.deleteAllResults()

    var weekStart = DateUtils.startOfWeek(LocalDate.now())
    repeat(SEED_WEEKS) { week ->
        // About one week in fifteen has no photos, and the running week has only a few so far.
        val photos = when {
            week == 0 -> 18
            rng.nextInt(15) == 0 -> 0
            rng.nextInt(6) == 0 -> rng.nextInt(1, 5)
            else -> rng.nextInt(8, 70)
        }
        val scenes = if (week == 0) thisWeek else scenesFor(weekStart, rng)
        repeat(photos) { index ->
            val scene = scenes[rng.nextInt(scenes.size)]
            val takenAt = weekStart.plusDays(rng.nextLong(7)).atTime(rng.nextInt(7, 22), rng.nextInt(60))
                .atZone(zone).toInstant().toEpochMilli()
            repo.savePaletteResult(
                PaletteResultEntity(
                    imageUri = "seed://photo/$week/$index",
                    timestamp = minOf(takenAt, System.currentTimeMillis()),
                    colors = json.encodeToString(ListSerializer(String.serializer()), scene.photoColors(rng)),
                    // Every eighth week was a trip, kept in its own folder.
                    folderPath = if (week % 8 == 3) SEED_TRIP_FOLDER else "DCIM/Camera",
                ),
            )
        }
        weekStart = weekStart.minusWeeks(1)
    }

    entryPoint.galleryProcessor().rebuildPalettes()
}

private const val SEED_TRIP_FOLDER = "Pictures/Trips"

private const val SEED_WEEKS = 104

/** A kind of place: the hues its photos lean on, and how strong and how light they tend to be. */
private class Scene(
    private val hues: List<Float>,
    private val saturation: ClosedFloatingPointRange<Float>,
    private val lightness: ClosedFloatingPointRange<Float>,
) {
    /** Three to five colours for one photo: this scene's hues, each a little off, never repeated exactly. */
    fun photoColors(rng: Random): List<String> = List(rng.nextInt(3, 6)) {
        val hue = (hues[rng.nextInt(hues.size)] + rng.nextFloat() * 16f - 8f + 360f) % 360f
        val s = saturation.start + rng.nextFloat() * (saturation.endInclusive - saturation.start)
        val l = lightness.start + rng.nextFloat() * (lightness.endInclusive - lightness.start)
        String.format(Locale.US, "#%06X", 0xFFFFFF and ColorUtils.HSLToColor(floatArrayOf(hue, s, l)))
    }
}

private val sea = Scene(listOf(200f, 190f, 212f, 42f), 0.30f..0.52f, 0.34f..0.72f)
private val forest = Scene(listOf(118f, 138f, 88f, 32f), 0.20f..0.42f, 0.24f..0.52f)
private val meadow = Scene(listOf(92f, 56f, 138f, 345f), 0.28f..0.52f, 0.45f..0.72f)
private val goldenHour = Scene(listOf(28f, 40f, 15f, 350f), 0.42f..0.68f, 0.42f..0.68f)
private val cityNight = Scene(listOf(222f, 250f, 335f, 24f), 0.22f..0.46f, 0.20f..0.46f)
private val market = Scene(listOf(8f, 34f, 46f, 168f, 345f), 0.38f..0.64f, 0.40f..0.62f)
private val indoors = Scene(listOf(30f, 22f, 38f, 200f), 0.15f..0.4f, 0.3f..0.7f)
private val snow = Scene(listOf(210f, 220f, 195f, 30f), 0.1f..0.35f, 0.55f..0.88f)
private val autumnPark = Scene(listOf(18f, 32f, 8f, 44f, 78f), 0.38f..0.62f, 0.30f..0.55f)
private val blossom = Scene(listOf(335f, 350f, 300f, 100f), 0.3f..0.65f, 0.6f..0.85f)
private val desert = Scene(listOf(25f, 35f, 12f, 205f), 0.35f..0.65f, 0.45f..0.75f)

/** The running week: hued's own five colors, so the first thing seen matches the store graphics. */
private val thisWeek = listOf(
    Scene(listOf(14f), 0.50f..0.58f, 0.53f..0.60f),
    Scene(listOf(203f), 0.38f..0.44f, 0.35f..0.42f),
    Scene(listOf(138f), 0.24f..0.30f, 0.36f..0.42f),
    Scene(listOf(265f), 0.18f..0.24f, 0.48f..0.54f),
    Scene(listOf(39f), 0.52f..0.60f, 0.47f..0.54f),
)

/** One or two places for a week: mostly ones that suit the time of year, sometimes anywhere. */
private fun scenesFor(weekStart: LocalDate, rng: Random): List<Scene> {
    val inSeason = when (weekStart.monthValue) {
        in 3..5 -> listOf(blossom, meadow, forest, market, indoors)
        in 6..8 -> listOf(sea, goldenHour, meadow, market, desert, cityNight)
        in 9..11 -> listOf(autumnPark, forest, goldenHour, cityNight, indoors)
        else -> listOf(snow, indoors, cityNight, market, forest)
    }
    val anywhere = listOf(sea, forest, meadow, goldenHour, cityNight, market, indoors, snow, autumnPark, blossom, desert)
    return List(rng.nextInt(1, 3)) {
        if (rng.nextInt(5) == 0) anywhere[rng.nextInt(anywhere.size)] else inSeason[rng.nextInt(inSeason.size)]
    }
}

@Composable
private fun DevToolToggle(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
        )
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
        )
    }
}
