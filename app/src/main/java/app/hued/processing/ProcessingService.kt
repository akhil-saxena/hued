package app.hued.processing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import app.hued.R
import app.hued.data.DevToolsSettingsProvider
import app.hued.data.local.entity.PaletteResultEntity
import app.hued.data.local.entity.ProcessingCheckpointEntity
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import app.hued.di.DefaultDispatcher
import app.hued.di.IoDispatcher
import app.hued.util.DateUtils
import app.hued.widget.HuedWidgets
import app.hued.wallpaper.WallpaperUpdater
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@AndroidEntryPoint
class ProcessingService : Service() {

    @Inject lateinit var galleryScanner: GalleryScanner
    @Inject lateinit var paletteExtractor: PaletteExtractor
    @Inject lateinit var colorAggregator: ColorAggregator
    @Inject lateinit var paletteRepository: PaletteRepository
    @Inject lateinit var devToolsSettingsProvider: DevToolsSettingsProvider
    @Inject lateinit var wallpaperUpdater: WallpaperUpdater
    @Inject @DefaultDispatcher lateinit var defaultDispatcher: CoroutineDispatcher
    @Inject @IoDispatcher lateinit var ioDispatcher: CoroutineDispatcher

    private val serviceScope = CoroutineScope(SupervisorJob())
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        const val CHANNEL_ID = "hued_processing"
        const val NOTIFICATION_ID = 1
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.processing_notification)))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A second start request while a run is in flight (new folders confirmed, reprocess tapped,
        // app relaunched) must NOT start a parallel processGallery() — two runs race on the singleton
        // checkpoint row and double-extract the same images. Queue a re-run instead.
        if (processingJob?.isActive == true) {
            rerunRequested = true
            return START_STICKY
        }
        processingJob = serviceScope.launch {
            try {
                do {
                    rerunRequested = false
                    processGallery()
                } while (rerunRequested)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Without this the coroutine dies before stopSelf() and the service is stranded in
                // the foreground with a permanent "Building your color history…" notification.
                android.util.Log.e("ProcessingService", "Gallery processing failed", e)
            } finally {
                stopSelf()
            }
        }
        return START_STICKY
    }

    private var processingJob: Job? = null

    @Volatile
    private var rerunRequested = false

    private var paletteDepth: Int = 5

    private suspend fun processGallery() {
        paletteDepth = devToolsSettingsProvider.getCurrent().paletteDepth

        // On very first run, pre-exclude known junk folders
        // Check excluded folders table — if empty, this is a fresh install
        val existingExclusions = withContext(ioDispatcher) {
            paletteRepository.getExcludedFolders()
        }
        if (existingExclusions.isEmpty()) {
            withContext(ioDispatcher) {
                app.hued.data.model.DEFAULT_EXCLUDED_FOLDERS.forEach { folder ->
                    paletteRepository.addExcludedFolder(folder)
                }
            }
        }

        val checkpoint = withContext(ioDispatcher) {
            paletteRepository.getCheckpoint()
        }

        val excludedFolders = withContext(ioDispatcher) {
            paletteRepository.getExcludedFolders()
        }

        // Scan only photos added since our last completed run (DATE_ADDED watermark). Previously this
        // used the DATE_TAKEN of the last processed image, which made the filter re-scan the whole
        // gallery on every launch.
        val sinceDateAdded = checkpoint?.lastDateAdded ?: 0L

        // Images come sorted DATE_TAKEN DESC (newest first)
        val allImages = withContext(ioDispatcher) {
            galleryScanner.scanGallery(excludedFolders, sinceDateAdded)
        }

        if (allImages.isEmpty()) return

        // Split into current year and older
        val currentYearStart = LocalDate.of(LocalDate.now().year, 1, 1)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val currentYearImages = allImages.filter { it.timestamp >= currentYearStart }
        val olderImages = allImages.filter { it.timestamp < currentYearStart }

        val alreadyProcessed = checkpoint?.totalProcessed ?: 0
        val totalFound = allImages.size + alreadyProcessed
        var totalProcessed = alreadyProcessed

        // The watermark already earned by previous runs. Every intermediate checkpoint write has to
        // carry it forward — writing a checkpoint without it resets the column to its 0 default and
        // the next launch re-scans and re-extracts the entire gallery.
        val baseDateAdded = checkpoint?.lastDateAdded ?: 0L

        // ── Phase 1: Process current year ──
        // Process current-year images when this is a fresh/complete state (covers incremental new
        // photos). Only skip them while *resuming* an interrupted initial run that already finished
        // the current year (isComplete == false && currentYearDone == true).
        val shouldProcessCurrentYear = currentYearImages.isNotEmpty() &&
            (checkpoint?.isComplete == true || checkpoint?.currentYearDone != true)
        if (shouldProcessCurrentYear) {
            for ((index, image) in currentYearImages.withIndex()) {
                totalProcessed = processImage(image, totalProcessed, totalFound,
                    isLast = index == currentYearImages.lastIndex && olderImages.isEmpty(),
                    currentYearDone = false,
                    watermark = baseDateAdded)
            }

            // Aggregate current year periods immediately
            aggregateCurrentPeriods()
            updateWidget()

            // Mark current year done — UI will switch from processing to main screen
            withContext(ioDispatcher) {
                paletteRepository.saveCheckpoint(
                    ProcessingCheckpointEntity(
                        lastMediaStoreId = 0,
                        lastTimestamp = currentYearImages.last().timestamp,
                        totalProcessed = totalProcessed,
                        totalFound = totalFound,
                        isComplete = olderImages.isEmpty(),
                        currentYearDone = true,
                        lastDateAdded = baseDateAdded,
                    )
                )
            }
        }

        // ── Phase 2: Process older images ──
        if (olderImages.isNotEmpty()) {
            for ((index, image) in olderImages.withIndex()) {
                totalProcessed = processImage(image, totalProcessed, totalFound,
                    isLast = index == olderImages.lastIndex,
                    currentYearDone = true,
                    watermark = baseDateAdded)
            }

            // Final full aggregation
            aggregateAllPeriods()
        }

        // Finalize: advance the DATE_ADDED watermark so future launches only scan genuinely new
        // photos, and mark the run complete.
        val maxDateAdded = allImages.maxOfOrNull { it.dateAdded } ?: 0L
        withContext(ioDispatcher) {
            paletteRepository.saveCheckpoint(
                ProcessingCheckpointEntity(
                    lastMediaStoreId = 0,
                    lastTimestamp = allImages.lastOrNull()?.timestamp ?: (checkpoint?.lastTimestamp ?: 0L),
                    totalProcessed = totalProcessed,
                    totalFound = totalFound,
                    isComplete = true,
                    currentYearDone = true,
                    lastDateAdded = maxOf(checkpoint?.lastDateAdded ?: 0L, maxDateAdded),
                )
            )
        }
        updateWidget()
    }

    private suspend fun updateWidget() {
        HuedWidgets.updateAll(applicationContext)
        wallpaperUpdater.refresh()
    }

    private suspend fun processImage(
        image: ImageReference,
        currentProcessed: Int,
        totalFound: Int,
        isLast: Boolean,
        currentYearDone: Boolean,
        watermark: Long,
    ): Int {
        val extracted = withContext(defaultDispatcher) {
            paletteExtractor.extract(image.uri, paletteDepth)
        } ?: return currentProcessed

        val entity = PaletteResultEntity(
            imageUri = image.uri.toString(),
            timestamp = image.timestamp,
            colors = json.encodeToString(extracted.hexColors),
            folderPath = image.folderPath,
        )

        withContext(ioDispatcher) {
            paletteRepository.savePaletteResult(entity)
        }

        val totalProcessed = currentProcessed + 1

        if (totalProcessed % 5 == 0 || isLast) {
            withContext(ioDispatcher) {
                paletteRepository.saveCheckpoint(
                    ProcessingCheckpointEntity(
                        lastMediaStoreId = 0,
                        lastTimestamp = image.timestamp,
                        totalProcessed = totalProcessed,
                        totalFound = totalFound,
                        isComplete = isLast,
                        // Both of these were previously left at their defaults, so every 5th image
                        // wiped the watermark and flipped currentYearDone back to false — which also
                        // made the UI flap between "initial processing" and "updating history".
                        currentYearDone = currentYearDone,
                        lastDateAdded = watermark,
                    )
                )
            }
            updateNotification(
                getString(R.string.processing_notification) + "  " +
                    getString(R.string.count_of_total, totalProcessed, totalFound),
            )
        }

        // Aggregate periodically for older images
        if (totalProcessed % 100 == 0) {
            aggregateAllPeriods()
        }

        return totalProcessed
    }

    private suspend fun aggregateCurrentPeriods() {
        val now = LocalDate.now()
        val zone = ZoneId.systemDefault()

        // Current week
        val weekStart = DateUtils.startOfWeek(now)
        aggregatePeriod(TimePeriod.WEEK, weekStart, weekStart.plusDays(7), zone)

        // All weeks in current year
        var ws = weekStart
        val yearStart = LocalDate.of(now.year, 1, 1)
        while (ws.isAfter(yearStart) || ws.isEqual(yearStart)) {
            aggregatePeriod(TimePeriod.WEEK, ws, ws.plusDays(7), zone)
            ws = ws.minusWeeks(1)
        }

        // All months in current year
        var ms = now.withDayOfMonth(1)
        while (ms.year == now.year) {
            aggregatePeriod(TimePeriod.MONTH, ms, ms.plusMonths(1), zone)
            ms = ms.minusMonths(1)
        }

        // The seasons that touch the current year. Winter starts in December, so step back
        // three months at a time from the current season until one ends before January.
        var ss = DateUtils.startOfSeason(now)
        while (ss.plusMonths(3).isAfter(yearStart)) {
            aggregatePeriod(TimePeriod.SEASON, ss, ss.plusMonths(3), zone)
            ss = ss.minusMonths(3)
        }

        // Current year
        aggregatePeriod(TimePeriod.YEAR, yearStart, yearStart.plusYears(1), zone)
    }

    private suspend fun aggregateAllPeriods() {
        // Each period is upserted individually in aggregatePeriod() — no bulk delete needed
        val now = LocalDate.now()
        val zone = ZoneId.systemDefault()

        // Aggregate WEEKS — go back 52 weeks
        var weekStart = DateUtils.startOfWeek(now)
        repeat(52) {
            val weekEnd = weekStart.plusDays(7)
            aggregatePeriod(TimePeriod.WEEK, weekStart, weekEnd, zone)
            weekStart = weekStart.minusWeeks(1)
        }

        // Aggregate MONTHS — go back 24 months
        var monthStart = now.withDayOfMonth(1)
        repeat(24) {
            val monthEnd = monthStart.plusMonths(1)
            aggregatePeriod(TimePeriod.MONTH, monthStart, monthEnd, zone)
            monthStart = monthStart.minusMonths(1)
        }

        // Aggregate SEASONS — go back 12 seasons, the same three years the year view covers
        var seasonStart = DateUtils.startOfSeason(now)
        repeat(12) {
            aggregatePeriod(TimePeriod.SEASON, seasonStart, seasonStart.plusMonths(3), zone)
            seasonStart = seasonStart.minusMonths(3)
        }

        // Aggregate YEARS — go back 3 years
        var yearStart = LocalDate.of(now.year, 1, 1)
        repeat(3) {
            val yearEnd = yearStart.plusYears(1)
            aggregatePeriod(TimePeriod.YEAR, yearStart, yearEnd, zone)
            yearStart = yearStart.minusYears(1)
        }
    }

    private suspend fun aggregatePeriod(
        type: TimePeriod,
        start: LocalDate,
        end: LocalDate,
        zone: ZoneId,
    ) {
        val startTimestamp = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val endTimestamp = end.atStartOfDay(zone).toInstant().toEpochMilli()

        val results = withContext(ioDispatcher) {
            paletteRepository.getResultsForPeriod(startTimestamp, endTimestamp)
        }

        if (results.isNotEmpty()) {
            val palette = withContext(defaultDispatcher) {
                colorAggregator.aggregate(results, type, start, end, paletteDepth)
            }
            withContext(ioDispatcher) {
                // Delete existing row for this period before inserting to avoid duplicates
                paletteRepository.deletePaletteForPeriod(type, start.toEpochDay())
                paletteRepository.savePalette(palette)
            }
        }
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_share) // placeholder icon
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_processing_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.channel_processing_description)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
