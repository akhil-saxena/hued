package app.hued.processing

import app.hued.data.local.entity.PaletteResultEntity
import app.hued.data.local.entity.ProcessingCheckpointEntity
import app.hued.data.model.DEFAULT_EXCLUDED_FOLDERS
import app.hued.data.repository.PaletteRepository
import app.hued.di.DefaultDispatcher
import app.hued.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Reads the colours out of one photo. An interface so the processor can be tested off-device. */
fun interface ColorReader {
    fun colors(uri: String, maxColors: Int): List<String>?
}

/** Small facts the processor has to remember between runs. */
interface ProcessingNotes {
    suspend fun paletteDepth(): Int
    suspend fun unreadablePhotos(): Set<String>
    suspend fun addUnreadablePhotos(uris: Set<String>)
    suspend fun clearUnreadablePhotos()
    suspend fun palettesStale(): Boolean
    suspend fun setPalettesStale(stale: Boolean)
    suspend fun defaultExclusionsAdded(): Boolean
    suspend fun setDefaultExclusionsAdded()

    /** The storage volumes photos have been read from, so a missing one can be told from deletion. */
    suspend fun knownVolumes(): Set<String>
    suspend fun setKnownVolumes(volumes: Set<String>)
}

/** Whatever shows palettes outside the app (widgets, the wallpaper) and must follow them. */
fun interface PaletteSurfaces {
    suspend fun refresh()
}

/** What a run in flight is doing, for the screens that show progress. */
data class ProcessingProgress(val phase: Phase, val done: Int, val total: Int) {
    enum class Phase {
        /** Building palettes from nothing: this year's photos first. */
        FIRST_READ,

        /** The first read has reached photos from earlier years; this year's palettes exist. */
        OLDER_PHOTOS,

        /** Palettes exist and are being brought up to date with new or changed photos. */
        CATCHING_UP,
    }
}

/**
 * The one place photos are turned into palettes. Every trigger — first run, opening the app, a
 * change of photo access, a new photo noticed in the background, the daily worker — calls [run].
 *
 * A run compares what may be read now with what has been read already and works on the difference,
 * so it is always safe to call and cheap when nothing changed.
 */
@Singleton
class GalleryProcessor @Inject constructor(
    private val source: PhotoSource,
    private val reader: ColorReader,
    private val aggregator: ColorAggregator,
    private val repository: PaletteRepository,
    private val notes: ProcessingNotes,
    private val surfaces: PaletteSurfaces,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    // Half the cores, at most four, pull colours out of photos at once.
    private val extractSlots = Semaphore((Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4))

    private val _progress = MutableStateFlow<ProcessingProgress?>(null)

    /** Null when nothing is running. */
    val progress: StateFlow<ProcessingProgress?> = _progress.asStateFlow()

    /**
     * Whether a run would have anything to do: photos not read yet, or photos that were read and
     * have since gone. One look through the library; cheap enough to ask when the app is opened.
     */
    suspend fun needsRun(): Boolean = withContext(ioDispatcher) {
        if (!source.access().canRead) return@withContext false
        val excluded = repository.getExcludedFolders()
        val read = repository.getReadImageUris().toHashSet()
        val unreadable = notes.unreadablePhotos()
        val scan = source.scan()
        val wanted = scan.images.filter { it.isWanted(excluded) }
        if (wanted.any { it.uri !in read && it.uri !in unreadable }) return@withContext true
        val missing = read.size - wanted.count { it.uri in read }
        missing > 0 && PhotoPruning.looksLikeDeletion(scan, notes.knownVolumes(), read.size, missing)
    }

    /** @return true when palettes changed. */
    suspend fun run(
        mode: ProcessingMode = ProcessingMode.INCREMENTAL,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean = mutex.withLock {
        try {
            process(mode, today, zone)
        } finally {
            _progress.value = null
        }
    }

    private suspend fun process(mode: ProcessingMode, today: LocalDate, zone: ZoneId): Boolean {
        if (!source.access().canRead) return false
        val depth = notes.paletteDepth()
        addDefaultExclusionsOnce()

        if (mode == ProcessingMode.FRESH) {
            _progress.value = ProcessingProgress(ProcessingProgress.Phase.FIRST_READ, 0, 0)
            withContext(ioDispatcher) {
                repository.clearCheckpoint()
                repository.deleteAllPalettes()
                repository.deleteAllResults()
            }
            notes.clearUnreadablePhotos()
            notes.setPalettesStale(false)
        }

        val checkpoint = withContext(ioDispatcher) { repository.getCheckpoint() }
        // Palettes already exist and this run only brings them up to date.
        val catchingUp = checkpoint?.isComplete == true
        if (!catchingUp) {
            _progress.value = ProcessingProgress(
                ProcessingProgress.Phase.FIRST_READ,
                checkpoint?.totalProcessed ?: 0,
                checkpoint?.totalFound ?: 0,
            )
        }
        // An earlier run was cut off after reading photos but before rebuilding their palettes.
        val staleFromBefore = notes.palettesStale()

        val excluded = withContext(ioDispatcher) { repository.getExcludedFolders() }
        val scan = withContext(ioDispatcher) { source.scan() }
        val wanted = scan.images.filter { it.isWanted(excluded) }
        val read = withContext(ioDispatcher) { repository.getReadImageUris() }.toHashSet()
        val unreadable = notes.unreadablePhotos()

        // Photos that were read but are no longer there to be read.
        val missing = read - wanted.mapTo(HashSet()) { it.uri }
        val knownVolumes = notes.knownVolumes()
        val removed = when {
            missing.isEmpty() -> emptySet()
            // The caller says what may be read has changed (a folder removed or left out, another
            // selection, another access level): what is outside it goes.
            mode == ProcessingMode.SYNC -> missing
            // An ordinary run drops photos only when it is sure they were deleted — see below.
            PhotoPruning.looksLikeDeletion(scan, knownVolumes, readCount = read.size, missingCount = missing.size) -> missing
            else -> emptySet()
        }
        // Remember where photos live. An ordinary run only ever adds to this, so a card that is
        // taken out stays known, and its absence keeps blocking the pruning above; a run that
        // changes the scope starts the list again.
        if (scan.complete) {
            notes.setKnownVolumes(if (mode == ProcessingMode.INCREMENTAL) knownVolumes + scan.volumes else scan.volumes)
        }
        val unread = wanted.filter { it.uri !in read && it.uri !in unreadable }
        if (removed.isNotEmpty() || unread.isNotEmpty()) notes.setPalettesStale(true)
        if (removed.isNotEmpty()) withContext(ioDispatcher) { repository.deleteResults(removed) }

        val alreadyRead = read.size - removed.size
        val total = alreadyRead + unread.size
        var done = alreadyRead
        var currentYearDone = checkpoint?.currentYearDone == true
        val failed = mutableSetOf<String>()
        val newTimestamps = mutableListOf<Long>()
        // A first read counts every photo; a catch-up counts only the ones it is adding.
        val shownFrom = if (catchingUp) alreadyRead else 0

        // Timestamps read since palettes were last rebuilt during a long first read.
        val sinceRebuild = mutableListOf<Long>()

        suspend fun read(images: List<ImageReference>, phase: ProcessingProgress.Phase) {
            for (batch in images.chunked(BATCH_SIZE)) {
                _progress.value = ProcessingProgress(phase, done - shownFrom, total - shownFrom)
                // Pulling the colours out of a photo is the slow part and each photo is
                // independent, so a batch is worked on side by side — on a few threads, not all,
                // so the phone stays responsive and cool.
                val colours = coroutineScope {
                    batch.map { image ->
                        async(defaultDispatcher) { extractSlots.withPermit { reader.colors(image.uri, maxOf(depth, MIN_PHOTO_COLORS)) } }
                    }.awaitAll()
                }
                val entities = mutableListOf<PaletteResultEntity>()
                batch.forEachIndexed { index, image ->
                    val found = colours[index]
                    if (found == null) {
                        failed += image.uri
                        return@forEachIndexed
                    }
                    val takenAt = if (image.timestampIsFileDate) {
                        withContext(ioDispatcher) { source.takenTime(image.uri) } ?: image.timestamp
                    } else {
                        image.timestamp
                    }
                    newTimestamps += takenAt
                    sinceRebuild += takenAt
                    entities += PaletteResultEntity(
                        imageUri = image.uri,
                        timestamp = takenAt,
                        colors = json.encodeToString(found),
                        folderPath = image.folderPath,
                    )
                }
                // One write for the batch rather than one per photo.
                if (entities.isNotEmpty()) withContext(ioDispatcher) { repository.savePaletteResults(entities) }
                done += batch.size
                if (!catchingUp) {
                    saveCheckpoint(checkpoint, done, total, isComplete = false, currentYearDone = currentYearDone)
                }
                // Let the older years fill in on screen as they are read — rebuilding only the
                // palettes the photos just read belong to, not every palette each time.
                if (phase == ProcessingProgress.Phase.OLDER_PHOTOS && sinceRebuild.size >= AGGREGATE_EVERY) {
                    aggregate(PeriodPlanner.touchedBy(sinceRebuild, today, zone), depth, zone)
                    sinceRebuild.clear()
                }
            }
            _progress.value = ProcessingProgress(phase, done - shownFrom, total - shownFrom)
        }

        if (catchingUp) {
            read(unread, ProcessingProgress.Phase.CATCHING_UP)
        } else {
            // First read: this year first, so there is something to show within moments.
            val yearStart = LocalDate.of(today.year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
            val thisYear = unread.filter { it.timestamp >= yearStart }
            val older = unread.filter { it.timestamp < yearStart }
            read(thisYear, ProcessingProgress.Phase.FIRST_READ)
            if (thisYear.isNotEmpty()) {
                aggregate(PeriodPlanner.currentYear(today), depth, zone)
                surfaces.refresh()
            }
            currentYearDone = true
            if (older.isNotEmpty()) {
                saveCheckpoint(checkpoint, done, total, isComplete = false, currentYearDone = true)
                read(older, ProcessingProgress.Phase.OLDER_PHOTOS)
            }
        }

        val changed = unread.isNotEmpty() || removed.isNotEmpty() || staleFromBefore
        // Finishing is not interruptible: photos read without their palettes rebuilt would leave
        // the app showing colours that no longer match.
        withContext(NonCancellable) {
            notes.addUnreadablePhotos(failed)
            if (changed) {
                // A catch-up that only added photos touches a handful of palettes. Anything else
                // (photos removed, a first read, an earlier run cut off) rebuilds them all.
                val onlyAdded = catchingUp && removed.isEmpty() && !staleFromBefore
                val spans = if (onlyAdded) {
                    PeriodPlanner.touchedBy(newTimestamps, today, zone)
                } else {
                    PeriodPlanner.everything(today)
                }
                aggregate(spans, depth, zone)
                notes.setPalettesStale(false)
            }
            if (changed || !catchingUp) {
                val readNow = done - failed.size
                saveCheckpoint(
                    checkpoint,
                    done = readNow,
                    total = readNow,
                    isComplete = true,
                    currentYearDone = true,
                    lastDateAdded = maxOf(checkpoint?.lastDateAdded ?: 0L, wanted.maxOfOrNull { it.dateAdded } ?: 0L),
                )
            }
            if (changed || mode != ProcessingMode.INCREMENTAL) surfaces.refresh()
        }
        return changed
    }

    /**
     * Rebuilds every palette from the colours already kept from each photo, if something has
     * marked them out of date: a changed number of colours, or a run that was cut off.
     */
    suspend fun rebuildStale(
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ) = mutex.withLock {
        if (!notes.palettesStale()) return@withLock
        aggregate(PeriodPlanner.everything(today), notes.paletteDepth(), zone)
        notes.setPalettesStale(false)
        surfaces.refresh()
    }

    /**
     * Rebuild every palette from the photos already stored, without reading any. For data put in
     * by hand (the developer tools' test data).
     */
    suspend fun rebuildPalettes(
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ) = mutex.withLock {
        aggregate(PeriodPlanner.everything(today), notes.paletteDepth(), zone)
        val count = withContext(ioDispatcher) { repository.getTotalPhotoCount() }
        saveCheckpoint(null, done = count, total = count, isComplete = true, currentYearDone = true)
        surfaces.refresh()
    }

    private suspend fun aggregate(spans: Set<PeriodSpan>, depth: Int, zone: ZoneId) {
        for (span in spans) {
            val start = span.start.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = span.end.atStartOfDay(zone).toInstant().toEpochMilli()
            val results = withContext(ioDispatcher) { repository.getResultsForPeriod(start, end) }
            if (results.isEmpty()) {
                // Its photos are gone (a folder was removed): so is the palette.
                withContext(ioDispatcher) { repository.deletePaletteForPeriod(span.type, span.start.toEpochDay()) }
                continue
            }
            val palette = withContext(defaultDispatcher) {
                aggregator.aggregate(results, span.type, span.start, span.end, depth)
            }
            withContext(ioDispatcher) {
                repository.deletePaletteForPeriod(span.type, span.start.toEpochDay())
                repository.savePalette(palette)
            }
        }
    }

    private suspend fun saveCheckpoint(
        previous: ProcessingCheckpointEntity?,
        done: Int,
        total: Int,
        isComplete: Boolean,
        currentYearDone: Boolean,
        lastDateAdded: Long = previous?.lastDateAdded ?: 0L,
    ) = withContext(ioDispatcher) {
        repository.saveCheckpoint(
            ProcessingCheckpointEntity(
                lastMediaStoreId = 0,
                lastTimestamp = previous?.lastTimestamp ?: 0L,
                totalProcessed = done,
                totalFound = total,
                isComplete = isComplete,
                currentYearDone = currentYearDone,
                lastDateAdded = lastDateAdded,
            ),
        )
    }

    /**
     * Screenshots, chat-app images and the like are left out to begin with. Added once: checking
     * for an empty list instead put them back whenever the user had included every folder.
     */
    private suspend fun addDefaultExclusionsOnce() {
        if (notes.defaultExclusionsAdded()) return
        withContext(ioDispatcher) {
            if (repository.getExcludedFolders().isEmpty()) {
                DEFAULT_EXCLUDED_FOLDERS.forEach { repository.addExcludedFolder(it) }
            }
        }
        notes.setDefaultExclusionsAdded()
    }

    private companion object {
        // Photos worked on side by side and written together. Progress moves a batch at a time.
        const val BATCH_SIZE = 8
        const val AGGREGATE_EVERY = 100

        // Kept from each photo even when palettes are smaller, so that asking for more colours
        // later has something to draw on without reading the photos again.
        const val MIN_PHOTO_COLORS = 5
    }
}

/**
 * Decides whether photos that have gone missing from a scan were deleted, or are only out of
 * reach for now. Dropping photos that are merely unreachable would empty the palettes, so every
 * doubt is resolved toward keeping them. Pure, so it can be unit tested.
 */
object PhotoPruning {

    // More than this share of the library vanishing at once is far more likely to be storage
    // that is not there than a clear-out; it waits for a run where the user changes photo access.
    private const val MAX_SHARE = 0.2f

    // A small library may lose a handful of photos that are more than that share of it.
    private const val ALWAYS_ALLOWED = 10

    fun looksLikeDeletion(scan: PhotoScan, knownVolumes: Set<String>, readCount: Int, missingCount: Int): Boolean = when {
        // Part of the library could not be listed: a revoked grant, a refused query.
        !scan.complete -> false
        // Nothing at all came back. A library does not usually empty itself.
        scan.images.isEmpty() -> false
        // Storage that photos were read from before is not there now: a card taken out.
        !scan.volumes.containsAll(knownVolumes) -> false
        missingCount <= ALWAYS_ALLOWED -> true
        else -> missingCount <= readCount * MAX_SHARE
    }
}

/** A photo counts unless its folder has been left out. */
fun ImageReference.isWanted(excludedFolders: List<String>): Boolean =
    excludedFolders.none { folderPath.contains(it, ignoreCase = true) }
