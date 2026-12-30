package app.hued.data.backup

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Everything hued has worked out, as one file: the colours read from each photo, the palettes
 * built from them, names, collections and settings. No image data — a photo appears only as its
 * address on the device (needed so it is not read twice after a restore), the folder it is in,
 * when it was taken, and its colours.
 */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = CURRENT_VERSION,
    val exportedAt: Long = 0,
    val photos: List<PhotoColors> = emptyList(),
    val palettes: List<BackupPalette> = emptyList(),
    val names: List<BackupName> = emptyList(),
    val collections: List<BackupCollection> = emptyList(),
    val leftOutFolders: List<String> = emptyList(),
    val settings: BackupSettings? = null,
) {
    companion object {
        const val FORMAT = "hued-backup"
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class PhotoColors(val uri: String, val takenAt: Long, val colors: List<String>, val folder: String)

@Serializable
data class BackupPalette(
    val type: String,
    val start: Long,
    val end: Long,
    val colors: List<String>,
    val photoCount: Int,
    val dominant: String,
    val line: String,
    val weights: List<Float>? = null,
)

@Serializable
data class BackupName(val type: String, val start: Long, val name: String)

@Serializable
data class BackupCollection(
    val name: String,
    val start: Long? = null,
    val end: Long? = null,
    val folder: String? = null,
    val createdAt: Long = 0,
)

@Serializable
data class BackupSettings(
    val paletteDepth: Int = 5,
    val weightedBands: Boolean = false,
    val wallpaperFollowsWeek: Boolean = false,
    val wallpaperTarget: String = "BOTH",
    val wallpaperStyle: String = "STRIPES",
    val notesWeekly: Boolean = true,
    val notesMonthly: Boolean = false,
    val notesYearly: Boolean = false,
)

/** Why a file could not be restored. */
enum class BackupProblem { NOT_A_BACKUP, NEWER_VERSION, DAMAGED }

class BackupException(val problem: BackupProblem) : Exception(problem.name)

/** Reads and writes backup files, and refuses anything that is not a sound one. Pure. */
object BackupCodec {

    // Unknown keys are ignored so a later version can add fields without breaking this one.
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val hex = Regex("#[0-9A-Fa-f]{6}")
    private val periodTypes = setOf("WEEK", "MONTH", "YEAR")

    fun encode(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    /** @throws BackupException when [text] is not a backup this version can restore. */
    fun decode(text: String): BackupFile {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            throw BackupException(BackupProblem.NOT_A_BACKUP)
        } catch (e: IllegalArgumentException) {
            throw BackupException(BackupProblem.NOT_A_BACKUP)
        }
        if (file.format != BackupFile.FORMAT) throw BackupException(BackupProblem.NOT_A_BACKUP)
        if (file.version > BackupFile.CURRENT_VERSION) throw BackupException(BackupProblem.NEWER_VERSION)
        if (file.version < 1) throw BackupException(BackupProblem.DAMAGED)

        val colorsSound = file.photos.all { photo -> photo.uri.isNotBlank() && photo.colors.all(hex::matches) } &&
            file.palettes.all { it.colors.isNotEmpty() && it.colors.all(hex::matches) && hex.matches(it.dominant) }
        val weightsSound = file.palettes.all { it.weights == null || it.weights.size == it.colors.size }
        if (!colorsSound || !weightsSound) throw BackupException(BackupProblem.DAMAGED)

        // Periods this version does not have (a backup from when there were seasons) are left out.
        return file.copy(
            palettes = file.palettes.filter { it.type in periodTypes },
            names = file.names.filter { it.type in periodTypes && it.name.isNotBlank() },
            collections = file.collections.filter { it.name.isNotBlank() },
        )
    }
}

enum class RestoreMode {
    /** What is here is thrown away and the file takes its place, settings included. */
    REPLACE,

    /** The file is added to what is here. Where both have the same thing, what is here stays. */
    MERGE,
}

/** Works out what the app should hold after a restore. Pure, so the rules can be unit tested. */
object BackupMerger {

    fun merge(current: BackupFile, incoming: BackupFile, mode: RestoreMode): BackupFile = when (mode) {
        RestoreMode.REPLACE -> incoming.copy(settings = incoming.settings ?: current.settings)
        RestoreMode.MERGE -> current.copy(
            photos = (current.photos + incoming.photos).distinctBy { it.uri },
            palettes = (current.palettes + incoming.palettes).distinctBy { it.type to it.start },
            names = (current.names + incoming.names).distinctBy { it.type to it.start },
            collections = (current.collections + incoming.collections)
                .distinctBy { listOf(it.name, it.start, it.end, it.folder) },
            leftOutFolders = (current.leftOutFolders + incoming.leftOutFolders).distinct(),
        )
    }
}
