package app.hued.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import app.hued.data.SettingsStore
import app.hued.data.local.HuedDatabase
import app.hued.data.local.entity.CollectionEntity
import app.hued.data.local.entity.ExcludedFolderEntity
import app.hued.data.local.entity.PaletteResultEntity
import app.hued.data.local.entity.PeriodNameEntity
import app.hued.data.local.entity.PeriodPaletteEntity
import app.hued.processing.GalleryProcessor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves everything hued has worked out to a file the user chooses, and restores it. Files are
 * read and written through the system file picker only; nothing is sent anywhere.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: HuedDatabase,
    private val settings: SettingsStore,
    private val processor: GalleryProcessor,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Writes a backup to [destination], a document the user created in the file picker. */
    suspend fun save(destination: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val text = BackupCodec.encode(snapshot().copy(exportedAt = System.currentTimeMillis()))
            context.contentResolver.openOutputStream(destination, "wt")?.use { it.write(text.toByteArray()) } != null
        } catch (e: Exception) {
            android.util.Log.w("BackupManager", "Could not save the backup", e)
            false
        }
    }

    /** @throws BackupException when [source] is not a backup this version can restore. */
    suspend fun read(source: Uri): BackupFile = withContext(Dispatchers.IO) {
        val text = try {
            context.contentResolver.openInputStream(source)?.use { stream ->
                // A backup of a very large library is a few megabytes. Anything far beyond that
                // is some other file, and not worth reading into memory to find out.
                val bytes = stream.readNBytesCompat(MAX_BYTES + 1)
                if (bytes.size > MAX_BYTES) throw BackupException(BackupProblem.NOT_A_BACKUP)
                String(bytes)
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: throw BackupException(BackupProblem.NOT_A_BACKUP)
        BackupCodec.decode(text)
    }

    /** Puts [incoming] in place of, or alongside, what is here, then rebuilds the palettes. */
    suspend fun restore(incoming: BackupFile, mode: RestoreMode) {
        val merged = BackupMerger.merge(snapshot(), incoming, mode)
        withContext(Dispatchers.IO) {
            // All or nothing: a restore that fails half-way leaves what was here untouched.
            database.withTransaction {
                database.paletteResultDao().deleteAll()
                database.periodPaletteDao().deleteAll()
                database.periodNameDao().deleteAll()
                database.collectionDao().deleteAll()
                database.excludedFolderDao().deleteAll()

                merged.photos.chunked(500).forEach { chunk ->
                    database.paletteResultDao().insertAll(
                        chunk.map { PaletteResultEntity(imageUri = it.uri, timestamp = it.takenAt, colors = json.encodeToString(it.colors), folderPath = it.folder) },
                    )
                }
                merged.palettes.forEach {
                    database.periodPaletteDao().insert(
                        PeriodPaletteEntity(
                            periodType = it.type,
                            startDate = it.start,
                            endDate = it.end,
                            colors = json.encodeToString(it.colors),
                            photoCount = it.photoCount,
                            dominantColor = it.dominant,
                            poeticDescription = it.line,
                            colorWeights = it.weights?.let { weights -> json.encodeToString(weights) },
                        ),
                    )
                }
                merged.names.forEach { database.periodNameDao().save(PeriodNameEntity(it.type, it.start, it.name)) }
                merged.collections.forEach {
                    database.collectionDao().insert(
                        CollectionEntity(name = it.name, startDate = it.start, endDate = it.end, folderPath = it.folder, createdAt = it.createdAt),
                    )
                }
                merged.leftOutFolders.forEach { database.excludedFolderDao().insert(ExcludedFolderEntity(it)) }
            }
        }
        if (mode == RestoreMode.REPLACE) merged.settings?.let { settings.restore(it) }
        // The palettes are rebuilt from the photos' colours, so they agree with them whatever
        // the file held, and the widgets and the wallpaper follow.
        processor.rebuildPalettes()
    }

    private suspend fun snapshot(): BackupFile = withContext(Dispatchers.IO) {
        fun strings(raw: String) = runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
        BackupFile(
            photos = database.paletteResultDao().getAll().map { PhotoColors(it.imageUri, it.timestamp, strings(it.colors), it.folderPath) },
            palettes = database.periodPaletteDao().getAll().mapNotNull { palette ->
                val colors = strings(palette.colors)
                if (colors.isEmpty()) return@mapNotNull null
                val weights = palette.colorWeights
                    ?.let { runCatching { json.decodeFromString<List<Float>>(it) }.getOrNull() }
                    ?.takeIf { it.size == colors.size }
                BackupPalette(palette.periodType, palette.startDate, palette.endDate, colors, palette.photoCount, palette.dominantColor, palette.poeticDescription, weights)
            },
            names = database.periodNameDao().getAll().map { BackupName(it.periodType, it.startDate, it.name) },
            collections = database.collectionDao().getAll().map { BackupCollection(it.name, it.startDate, it.endDate, it.folderPath, it.createdAt) },
            leftOutFolders = database.excludedFolderDao().getExcludedPaths(),
            settings = settings.backup(),
        )
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (out.size() < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val MAX_BYTES = 64 * 1024 * 1024
    }
}
