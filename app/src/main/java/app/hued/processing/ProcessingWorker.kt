package app.hued.processing

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.hued.data.DevToolsSettingsProvider
import app.hued.data.local.entity.PaletteResultEntity
import app.hued.data.local.entity.ProcessingCheckpointEntity
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import app.hued.util.DateUtils
import app.hued.widget.HuedWidgets
import app.hued.wallpaper.WallpaperUpdater
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId

@HiltWorker
class ProcessingWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val galleryScanner: GalleryScanner,
    private val paletteExtractor: PaletteExtractor,
    private val colorAggregator: ColorAggregator,
    private val paletteRepository: PaletteRepository,
    private val devToolsSettingsProvider: DevToolsSettingsProvider,
    private val wallpaperUpdater: WallpaperUpdater,
) : CoroutineWorker(appContext, workerParams) {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun doWork(): Result {
        val settings = devToolsSettingsProvider.getCurrent()
        val paletteDepth = settings.paletteDepth

        val checkpoint = paletteRepository.getCheckpoint()
        val sinceDateAdded = checkpoint?.lastDateAdded ?: 0L
        val excludedFolders = paletteRepository.getExcludedFolders()

        val images = galleryScanner.scanGallery(excludedFolders, sinceDateAdded)
        if (images.isEmpty()) return Result.success()

        for (image in images) {
            val extracted = paletteExtractor.extract(image.uri, paletteDepth) ?: continue
            val entity = PaletteResultEntity(
                imageUri = image.uri.toString(),
                timestamp = image.timestamp,
                colors = json.encodeToString(extracted.hexColors),
                folderPath = image.folderPath,
            )
            paletteRepository.savePaletteResult(entity)
        }

        // Advance the watermark so we don't re-scan these next week. When no checkpoint exists yet
        // (the weekly worker beat the initial ProcessingService run, or that run never completed)
        // the old `checkpoint != null` guard silently skipped the write, so the watermark stayed at
        // 0 and this worker re-extracted the entire gallery every single week.
        val maxDateAdded = images.maxOfOrNull { it.dateAdded } ?: 0L
        if (maxDateAdded > (checkpoint?.lastDateAdded ?: 0L)) {
            paletteRepository.saveCheckpoint(
                checkpoint?.copy(lastDateAdded = maxDateAdded) ?: ProcessingCheckpointEntity(
                    lastMediaStoreId = 0,
                    lastTimestamp = images.maxOfOrNull { it.timestamp } ?: 0L,
                    totalProcessed = images.size,
                    totalFound = images.size,
                    isComplete = true,
                    currentYearDone = true,
                    lastDateAdded = maxDateAdded,
                ),
            )
        }

        // Re-aggregate the periods the new photos land in, then refresh the widget. Re-aggregating
        // only the week left the month and year views stale until a full reprocess.
        aggregateCurrentPeriods(paletteDepth)
        HuedWidgets.updateAll(applicationContext)
        wallpaperUpdater.refresh()

        return Result.success()
    }

    private suspend fun aggregateCurrentPeriods(maxColors: Int) {
        val now = LocalDate.now()
        val weekStart = DateUtils.startOfWeek(now)
        val monthStart = DateUtils.startOfMonth(now)
        val yearStart = DateUtils.startOfYear(now)

        aggregatePeriod(TimePeriod.WEEK, weekStart, weekStart.plusDays(7), maxColors)
        aggregatePeriod(TimePeriod.MONTH, monthStart, monthStart.plusMonths(1), maxColors)
        val seasonStart = DateUtils.startOfSeason(now)
        aggregatePeriod(TimePeriod.SEASON, seasonStart, seasonStart.plusMonths(3), maxColors)
        aggregatePeriod(TimePeriod.YEAR, yearStart, yearStart.plusYears(1), maxColors)
    }

    private suspend fun aggregatePeriod(
        type: TimePeriod,
        start: LocalDate,
        end: LocalDate,
        maxColors: Int,
    ) {
        val zone = ZoneId.systemDefault()
        val startTimestamp = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val endTimestamp = end.atStartOfDay(zone).toInstant().toEpochMilli()

        val results = paletteRepository.getResultsForPeriod(startTimestamp, endTimestamp)
        if (results.isNotEmpty()) {
            val palette = colorAggregator.aggregate(results, type, start, end, maxColors)
            paletteRepository.deletePaletteForPeriod(type, start.toEpochDay())
            paletteRepository.savePalette(palette)
        }
    }
}
