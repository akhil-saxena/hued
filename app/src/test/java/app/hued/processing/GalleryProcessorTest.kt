package app.hued.processing

import app.hued.data.local.dao.FolderCount
import app.hued.data.local.entity.ExcludedFolderEntity
import app.hued.data.local.entity.PaletteResultEntity
import app.hued.data.local.entity.PeriodPaletteEntity
import app.hued.data.local.entity.ProcessingCheckpointEntity
import app.hued.data.model.PhotoAccess
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId

class GalleryProcessorTest {

    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 6, 17) // a Wednesday

    private fun at(date: LocalDate) = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private fun photo(name: String, date: LocalDate = today, folder: String = "DCIM/Camera") =
        ImageReference(uri = "content://photos/$name", timestamp = at(date), folderPath = folder, dateAdded = at(date))

    private class FakeSource(var access: PhotoAccess = PhotoAccess.ALL, var photos: List<ImageReference> = emptyList()) : PhotoSource {
        // Whether the whole library could be listed, and the storage it was listed from.
        var complete = true
        var volumes = setOf("external_primary")
        override fun access() = access
        override fun scan() = if (access.canRead) PhotoScan(photos, complete, volumes) else PhotoScan(emptyList(), complete = false)
        override fun takenTime(uri: String): Long? = null
    }

    private class FakeNotes : ProcessingNotes {
        var depth = 5
        val unreadable = mutableSetOf<String>()
        var stale = false
        var defaultsAdded = true // keep the junk-folder defaults out of these tests
        var volumes = setOf<String>()
        override suspend fun knownVolumes() = volumes
        override suspend fun setKnownVolumes(volumes: Set<String>) { this.volumes = volumes }
        override suspend fun paletteDepth() = depth
        override suspend fun unreadablePhotos(): Set<String> = unreadable.toSet()
        override suspend fun addUnreadablePhotos(uris: Set<String>) { unreadable += uris }
        override suspend fun clearUnreadablePhotos() { unreadable.clear() }
        override suspend fun palettesStale() = stale
        override suspend fun setPalettesStale(stale: Boolean) { this.stale = stale }
        override suspend fun defaultExclusionsAdded() = defaultsAdded
        override suspend fun setDefaultExclusionsAdded() { defaultsAdded = true }
    }

    private class FakeRepository : PaletteRepository {
        val results = linkedMapOf<String, PaletteResultEntity>()
        val palettes = linkedMapOf<Pair<String, Long>, PeriodPaletteEntity>()
        val checkpoint = MutableStateFlow<ProcessingCheckpointEntity?>(null)
        val excluded = mutableSetOf<String>()

        override fun getAllPalettes(type: TimePeriod): Flow<List<PeriodPaletteEntity>> = error("unused")
        override fun getLatestPalette(type: TimePeriod): Flow<PeriodPaletteEntity?> = error("unused")
        override suspend fun getPaletteByStart(type: TimePeriod, startEpochDay: Long) = palettes[type.name to startEpochDay]
        override suspend fun getWeekStartDates(): List<Long> = error("unused")
        override suspend fun getWeekCount(): Int = error("unused")
        override suspend fun getTotalPhotoCount() = results.size
        override suspend fun deleteAllPalettes() = palettes.clear()
        override suspend fun deletePaletteForPeriod(type: TimePeriod, startEpochDay: Long) {
            palettes.remove(type.name to startEpochDay)
        }
        override suspend fun savePalette(palette: PeriodPaletteEntity) {
            palettes[palette.periodType to palette.startDate] = palette
        }
        override suspend fun savePaletteResult(result: PaletteResultEntity) { results[result.imageUri] = result }
        override suspend fun savePaletteResults(results: List<PaletteResultEntity>) {
            writes++
            results.forEach { this.results[it.imageUri] = it }
        }
        var writes = 0
        override suspend fun getResultsForPeriod(startTimestamp: Long, endTimestamp: Long) =
            results.values.filter { it.timestamp in startTimestamp until endTimestamp }
        override suspend fun getExcludedFolders() = excluded.toList()
        override suspend fun getFavoriteColor(): String? = null
        override fun getTotalResultCount(): Flow<Int> = error("unused")
        override suspend fun getCheckpoint() = checkpoint.value
        override fun observeCheckpoint(): Flow<ProcessingCheckpointEntity?> = checkpoint
        override suspend fun saveCheckpoint(checkpoint: ProcessingCheckpointEntity) { this.checkpoint.value = checkpoint }
        override suspend fun clearCheckpoint() { checkpoint.value = null }
        override suspend fun deleteAllResults() = results.clear()
        override suspend fun getReadImageUris() = results.keys.toList()
        override suspend fun deleteResults(uris: Collection<String>) { uris.forEach { results.remove(it) } }
        override suspend fun getFolderCounts(): List<FolderCount> = emptyList()
        override fun observeExcludedFolders(): Flow<List<ExcludedFolderEntity>> =
            checkpoint.map { excluded.map { path -> ExcludedFolderEntity(path) } }
        override suspend fun addExcludedFolder(path: String) { excluded += path }
        override suspend fun removeExcludedFolder(path: String) { excluded -= path }
    }

    private val source = FakeSource()
    private val notes = FakeNotes()
    private val repository = FakeRepository()
    private val readUris = mutableListOf<String>()
    private var unreadableUris = setOf<String>()
    private var surfaceRefreshes = 0
    private val aggregated = mutableListOf<Pair<TimePeriod, LocalDate>>()

    private val aggregator = mockk<ColorAggregator>().also { aggregator ->
        every { aggregator.aggregate(any(), any(), any(), any(), any()) } answers {
            val results = firstArg<List<PaletteResultEntity>>()
            val type = secondArg<TimePeriod>()
            val start = thirdArg<LocalDate>()
            aggregated += type to start
            PeriodPaletteEntity(
                periodType = type.name,
                startDate = start.toEpochDay(),
                endDate = arg<LocalDate>(3).toEpochDay(),
                colors = "[\"#112233\"]",
                dominantColor = "#112233",
                poeticDescription = "",
                photoCount = results.size,
            )
        }
    }

    private val processor = GalleryProcessor(
        source = source,
        reader = { uri, _ ->
            readUris += uri
            if (uri in unreadableUris) null else listOf("#112233")
        },
        aggregator = aggregator,
        repository = repository,
        notes = notes,
        surfaces = { surfaceRefreshes++ },
        defaultDispatcher = Dispatchers.Unconfined,
        ioDispatcher = Dispatchers.Unconfined,
    )

    private suspend fun run(mode: ProcessingMode = ProcessingMode.INCREMENTAL) = processor.run(mode, today, zone)

    private fun weekPalette(date: LocalDate) =
        repository.palettes[TimePeriod.WEEK.name to app.hued.util.DateUtils.startOfWeek(date).toEpochDay()]

    @Test
    fun `a first read stores every photo, builds palettes and finishes`() = runTest {
        source.photos = listOf(photo("a"), photo("b"), photo("old", today.minusMonths(8)))

        assertTrue(run())

        assertEquals(3, repository.results.size)
        assertEquals(2, weekPalette(today)?.photoCount)
        assertEquals(1, weekPalette(today.minusMonths(8))?.photoCount)
        assertEquals(true, repository.checkpoint.value?.isComplete)
        assertNull(processor.progress.value)
        assertTrue(surfaceRefreshes > 0)
    }

    @Test
    fun `opening the app again reads nothing and changes nothing`() = runTest {
        source.photos = listOf(photo("a"), photo("b"))
        run()
        readUris.clear(); aggregated.clear(); surfaceRefreshes = 0

        assertFalse(run())

        assertTrue(readUris.isEmpty())
        assertTrue(aggregated.isEmpty())
        assertEquals(0, surfaceRefreshes)
    }

    @Test
    fun `new photos are read on their own and only their palettes are rebuilt`() = runTest {
        source.photos = listOf(photo("a"), photo("old", today.minusMonths(5)))
        run()
        readUris.clear(); aggregated.clear(); surfaceRefreshes = 0

        source.photos = source.photos + photo("new1") + photo("new2")
        assertTrue(run())

        assertEquals(listOf("content://photos/new1", "content://photos/new2"), readUris)
        assertEquals(3, weekPalette(today)?.photoCount)
        // This week, month and year — not the eighty-odd periods of a full rebuild.
        assertEquals(3, aggregated.size)
        assertEquals(1, surfaceRefreshes)
    }

    @Test
    fun `an older photo found later is still picked up`() = runTest {
        // A date-added watermark would skip this one: it is older than everything already read.
        source.photos = listOf(photo("a"))
        run()
        source.photos = source.photos + photo("restored", today.minusMonths(2))

        assertTrue(run())

        assertEquals(1, weekPalette(today.minusMonths(2))?.photoCount)
    }

    @Test
    fun `a photo that cannot be read is not tried again on every run`() = runTest {
        unreadableUris = setOf("content://photos/broken")
        source.photos = listOf(photo("a"), photo("broken"))
        run()
        readUris.clear()

        assertFalse(run())

        assertTrue(readUris.isEmpty())
        assertEquals(1, repository.results.size)
    }

    @Test
    fun `removing a folder drops its photos and the palettes they made`() = runTest {
        val trip = photo("trip", today.minusMonths(3), folder = "Pictures/Trip")
        source.photos = listOf(photo("a"), trip)
        run()
        assertEquals(1, weekPalette(today.minusMonths(3))?.photoCount)

        source.photos = listOf(photo("a"))
        assertTrue(run(ProcessingMode.SYNC))

        assertEquals(setOf("content://photos/a"), repository.results.keys)
        assertNull(weekPalette(today.minusMonths(3)))
        assertEquals(1, weekPalette(today)?.photoCount)
    }

    @Test
    fun `leaving a folder out works the same way, and putting it back reads it again`() = runTest {
        source.photos = listOf(photo("a"), photo("shot", folder = "Pictures/Screenshots"))
        run()
        assertEquals(2, weekPalette(today)?.photoCount)

        repository.excluded += "Screenshots"
        run(ProcessingMode.SYNC)
        assertEquals(1, weekPalette(today)?.photoCount)

        repository.excluded.clear()
        run(ProcessingMode.SYNC)
        assertEquals(2, weekPalette(today)?.photoCount)
    }

    @Test
    fun `an ordinary run never drops photos, even if the scan comes back empty`() = runTest {
        source.photos = listOf(photo("a"), photo("b"))
        run()

        source.photos = emptyList() // storage unavailable, say
        assertFalse(run())

        assertEquals(2, repository.results.size)
        assertEquals(2, weekPalette(today)?.photoCount)
    }

    @Test
    fun `starting over reads everything again with the new settings`() = runTest {
        source.photos = listOf(photo("a"), photo("b"))
        run()
        readUris.clear()

        assertTrue(run(ProcessingMode.FRESH))

        assertEquals(2, readUris.size)
        assertEquals(2, repository.results.size)
        assertEquals(true, repository.checkpoint.value?.isComplete)
    }

    @Test
    fun `starting over with nothing to read still finishes`() = runTest {
        source.photos = listOf(photo("a"))
        run()
        source.photos = emptyList()

        run(ProcessingMode.FRESH)

        // No checkpoint here once left the app waiting on "looking through your photos" for ever.
        assertEquals(true, repository.checkpoint.value?.isComplete)
        assertTrue(repository.palettes.isEmpty())
    }

    @Test
    fun `another number of colors rebuilds the palettes without reading a photo`() = runTest {
        source.photos = listOf(photo("a"), photo("b", today.minusMonths(2)))
        run()
        readUris.clear()
        aggregated.clear()

        processor.rebuildStale(today, zone)
        assertTrue(aggregated.isEmpty()) // nothing was marked out of date

        notes.depth = 9
        notes.stale = true
        processor.rebuildStale(today, zone)

        assertTrue(readUris.isEmpty())
        assertTrue(TimePeriod.WEEK to app.hued.util.DateUtils.startOfWeek(today) in aggregated)
        assertEquals(2, repository.results.size)
        assertFalse(notes.stale)
    }

    @Test
    fun `a run cut off before its palettes were rebuilt is finished by the next one`() = runTest {
        source.photos = listOf(photo("a"))
        run()
        // Simulate the interruption: a photo stored, the note left behind, no palette rebuilt.
        repository.savePaletteResult(
            PaletteResultEntity(imageUri = "content://photos/b", timestamp = at(today), colors = "[]", folderPath = "DCIM"),
        )
        source.photos = source.photos + photo("b")
        notes.stale = true

        assertTrue(run())

        assertEquals(2, weekPalette(today)?.photoCount)
        assertFalse(notes.stale)
    }

    @Test
    fun `nothing is read or cleared without access`() = runTest {
        source.photos = listOf(photo("a"))
        run()
        source.access = PhotoAccess.NONE

        assertFalse(run(ProcessingMode.SYNC))

        assertEquals(1, repository.results.size)
    }

    // ── Photos that have gone from the library ──

    private fun library(count: Int) = List(count) { photo("p$it", today.minusDays((it % 200).toLong())) }

    @Test
    fun `a deleted photo leaves the palettes on the next ordinary run`() = runTest {
        source.photos = listOf(photo("a"), photo("b"), photo("gone"))
        run()
        assertEquals(3, weekPalette(today)?.photoCount)

        source.photos = listOf(photo("a"), photo("b"))
        assertTrue(run())

        assertEquals(setOf("content://photos/a", "content://photos/b"), repository.results.keys)
        assertEquals(2, weekPalette(today)?.photoCount)
    }

    @Test
    fun `a folder that cannot be listed is not mistaken for deleted photos`() = runTest {
        source.photos = library(40)
        run()

        // Its grant was taken away, or the listing was refused: part of the library is unknown.
        source.photos = source.photos.take(35)
        source.complete = false
        assertFalse(run())

        assertEquals(40, repository.results.size)
    }

    @Test
    fun `a card taken out is not mistaken for deleted photos, and its photos return with it`() = runTest {
        val onCard = List(6) { photo("card$it") }
        source.photos = library(40) + onCard
        source.volumes = setOf("external_primary", "1a2b-3c4d")
        run()

        source.photos = library(40)
        source.volumes = setOf("external_primary")
        assertFalse(run())
        assertEquals(46, repository.results.size)

        // Put back: nothing has to be read again, because nothing was dropped.
        source.photos = library(40) + onCard
        source.volumes = setOf("external_primary", "1a2b-3c4d")
        readUris.clear()
        assertFalse(run())
        assertTrue(readUris.isEmpty())
    }

    @Test
    fun `most of the library vanishing at once is not treated as deletion`() = runTest {
        source.photos = library(100)
        run()

        source.photos = source.photos.take(30)
        assertFalse(run())

        assertEquals(100, repository.results.size)
    }

    @Test
    fun `a clear-out of a modest share of a large library is`() = runTest {
        source.photos = library(100)
        run()

        source.photos = source.photos.take(85)
        assertTrue(run())

        assertEquals(85, repository.results.size)
    }

    @Test
    fun `losing photo access drops nothing`() = runTest {
        source.photos = library(20)
        run()

        source.access = PhotoAccess.NONE
        assertFalse(run())

        assertEquals(20, repository.results.size)
        assertEquals(true, repository.checkpoint.value?.isComplete)
    }

    @Test
    fun `changing photo access drops what is outside it, whatever the share`() = runTest {
        source.photos = library(100)
        run()

        source.photos = source.photos.take(10)
        assertTrue(run(ProcessingMode.SYNC))

        assertEquals(10, repository.results.size)
    }

    @Test
    fun `photos are written in batches, not one at a time`() = runTest {
        source.photos = library(50)
        run()

        assertEquals(50, repository.results.size)
        // Fifty photos, eight to a batch (this year's and older ones batched apart).
        assertTrue(repository.writes in 7..9, "wrote ${repository.writes} times")
    }
}
