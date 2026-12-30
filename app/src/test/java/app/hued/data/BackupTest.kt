package app.hued.data

import app.hued.data.backup.BackupCodec
import app.hued.data.backup.BackupCollection
import app.hued.data.backup.BackupException
import app.hued.data.backup.BackupFile
import app.hued.data.backup.BackupMerger
import app.hued.data.backup.BackupName
import app.hued.data.backup.BackupPalette
import app.hued.data.backup.BackupProblem
import app.hued.data.backup.BackupSettings
import app.hued.data.backup.PhotoColors
import app.hued.data.backup.RestoreMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class BackupTest {

    private fun photo(id: Int, color: String = "#CB6D51") =
        PhotoColors("content://media/external/images/media/$id", 1_700_000_000_000 + id, listOf(color, "#3B6B8A"), "/DCIM/Camera")

    private fun palette(type: String, start: Long, color: String = "#CB6D51") =
        BackupPalette(type, start, start + 7, listOf(color, "#3B6B8A"), 12, color, "dust and gold", listOf(0.6f, 0.4f))

    private val full = BackupFile(
        exportedAt = 1_800_000_000_000,
        photos = listOf(photo(1), photo(2)),
        palettes = listOf(palette("WEEK", 20000), palette("MONTH", 19990), palette("YEAR", 19700)),
        names = listOf(BackupName("WEEK", 20000, "lisbon \"old town\"")),
        collections = listOf(BackupCollection("trip", 20000, 20010, "/DCIM/Trip", 5), BackupCollection("all of it")),
        leftOutFolders = listOf("Screenshots"),
        settings = BackupSettings(paletteDepth = 7, wallpaperFollowsWeek = true, wallpaperTarget = "LOCK", wallpaperStyle = "BLOCKS", notesMonthly = true),
    )

    private fun problemOf(text: String) = assertThrows(BackupException::class.java) { BackupCodec.decode(text) }.problem

    @Test
    fun `a backup comes back exactly as it went out`() {
        assertEquals(full, BackupCodec.decode(BackupCodec.encode(full)))
    }

    @Test
    fun `an empty library still makes a sound backup`() {
        assertEquals(BackupFile(), BackupCodec.decode(BackupCodec.encode(BackupFile())))
    }

    @Test
    fun `a backup holds no image data, only addresses, dates and colours`() {
        val text = BackupCodec.encode(full)
        assertFalse(text.contains("base64", ignoreCase = true))
        assertFalse(text.contains("data:image"))
    }

    @Test
    fun `files that are not backups are refused`() {
        assertEquals(BackupProblem.NOT_A_BACKUP, problemOf(""))
        assertEquals(BackupProblem.NOT_A_BACKUP, problemOf("not json at all"))
        assertEquals(BackupProblem.NOT_A_BACKUP, problemOf("[1, 2, 3]"))
        assertEquals(BackupProblem.NOT_A_BACKUP, problemOf("{\"format\":\"something-else\",\"version\":1}"))
        assertEquals(BackupProblem.NOT_A_BACKUP, problemOf("{\"version\":1,\"photos\":\"oops\"}"))
    }

    @Test
    fun `a backup from a newer version is refused, and says so`() {
        assertEquals(BackupProblem.NEWER_VERSION, problemOf(BackupCodec.encode(full.copy(version = 2))))
        assertEquals(BackupProblem.DAMAGED, problemOf(BackupCodec.encode(full.copy(version = 0))))
    }

    @Test
    fun `damaged colours are refused rather than restored`() {
        assertEquals(BackupProblem.DAMAGED, problemOf(BackupCodec.encode(full.copy(photos = listOf(photo(1, "red"))))))
        assertEquals(BackupProblem.DAMAGED, problemOf(BackupCodec.encode(full.copy(palettes = listOf(palette("WEEK", 1, "#12345"))))))
        val lopsided = palette("WEEK", 1).copy(weights = listOf(1f))
        assertEquals(BackupProblem.DAMAGED, problemOf(BackupCodec.encode(full.copy(palettes = listOf(lopsided)))))
    }

    @Test
    fun `fields from a later version and periods this one lacks are passed over`() {
        val withSeason = full.copy(palettes = full.palettes + palette("SEASON", 19900), names = full.names + BackupName("SEASON", 19900, "summer"))
        val text = BackupCodec.encode(withSeason).replaceFirst("{", "{\"somethingNew\":true,")
        assertEquals(full, BackupCodec.decode(text))
    }

    @Test
    fun `replace takes the file as it is`() {
        val here = BackupFile(photos = listOf(photo(9)), names = listOf(BackupName("WEEK", 1, "mine")), settings = BackupSettings(paletteDepth = 3))
        assertEquals(full, BackupMerger.merge(here, full, RestoreMode.REPLACE))
        // A file without settings leaves the settings alone.
        assertEquals(BackupSettings(paletteDepth = 3), BackupMerger.merge(here, full.copy(settings = null), RestoreMode.REPLACE).settings)
    }

    @Test
    fun `merge adds what is new and keeps what is here`() {
        val here = BackupFile(
            photos = listOf(photo(1, "#000000"), photo(9)),
            palettes = listOf(palette("WEEK", 20000, "#000000")),
            names = listOf(BackupName("WEEK", 20000, "mine")),
            collections = listOf(BackupCollection("trip", 20000, 20010, "/DCIM/Trip", 99)),
            leftOutFolders = listOf("Screenshots", "Downloads"),
            settings = BackupSettings(paletteDepth = 3),
        )
        val merged = BackupMerger.merge(here, full, RestoreMode.MERGE)

        assertEquals(listOf(1, 9, 2).map { "content://media/external/images/media/$it" }, merged.photos.map { it.uri })
        assertEquals("#000000", merged.photos.first().colors.first()) // the one here stays
        assertEquals(3, merged.palettes.size)
        assertEquals("#000000", merged.palettes.first { it.type == "WEEK" }.dominant)
        assertEquals(listOf("mine"), merged.names.map { it.name })
        assertEquals(listOf("trip", "all of it"), merged.collections.map { it.name })
        assertEquals(listOf("Screenshots", "Downloads"), merged.leftOutFolders)
        assertEquals(BackupSettings(paletteDepth = 3), merged.settings)
    }
}
