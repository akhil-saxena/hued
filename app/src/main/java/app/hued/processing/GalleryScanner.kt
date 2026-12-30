package app.hued.processing

import androidx.core.net.toUri
import android.content.ContentUris
import android.content.Context
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import app.hued.data.model.PhotoAccess
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject

data class ImageReference(
    val uri: String,
    // When the photo was taken, as well as it is known before the file is opened: DATE_TAKEN, the
    // time in the file name, or failing both the time the file was added or last changed.
    val timestamp: Long,
    val folderPath: String,
    val dateAdded: Long,
    // True when [timestamp] is only the file's own date. The capture time inside the file is then
    // looked up when the photo is read, since a copied or restored file carries the wrong date.
    val timestampIsFileDate: Boolean = false,
)

data class FolderInfo(
    val path: String,
    val imageCount: Int,
)

/**
 * What one look through the library found.
 *
 * @param complete false when part of the library could not be listed — a folder whose grant was
 * taken away, a query the system refused, storage that is not there. An incomplete scan says
 * nothing about what has been deleted.
 * @param volumes the storage volumes that were looked through ("external_primary", a card's id).
 */
data class PhotoScan(
    val images: List<ImageReference>,
    val complete: Boolean = true,
    val volumes: Set<String> = emptySet(),
)

/** Where photos come from. An interface so the processing rules can be tested without a device. */
interface PhotoSource {
    /** What may be read right now, re-checked against the system. */
    fun access(): PhotoAccess

    /** Every photo within that access, before any folder is left out. The app's own cards are not photos. */
    fun scan(): PhotoScan

    /** The capture time recorded inside the file, or null when there is none. */
    fun takenTime(uri: String): Long?
}

/**
 * Lists the photos hued may read. With the photos permission that is a MediaStore query; with
 * folders from the system folder picker it is a walk of those folders through the Storage Access
 * Framework, which needs no permission beyond the folder grants themselves.
 */
class GalleryScanner @Inject constructor(
    private val context: Context,
    private val accessManager: PhotoAccessManager,
) : PhotoSource {

    override fun access(): PhotoAccess = accessManager.refresh()

    override fun scan(): PhotoScan = found().run {
        // A card made from a week and then counted in it would feed the week its own colours.
        copy(images = images.filterNot { FolderPath.isOwnCards(it.folderPath) })
    }

    private fun found(): PhotoScan = when (accessManager.refresh()) {
        PhotoAccess.ALL, PhotoAccess.SELECTED -> scanMediaStore()
        PhotoAccess.FOLDERS -> {
            val scans = accessManager.folders().map { scanFolder(it.treeUri.toUri()) }
            PhotoScan(
                images = scans.flatMap { it.images },
                complete = scans.all { it.complete },
                volumes = scans.flatMapTo(mutableSetOf()) { it.volumes },
            )
        }
        PhotoAccess.NONE -> PhotoScan(emptyList(), complete = false)
    }

    /** Folders within the current access and how many photos each holds, largest first. */
    fun folders(images: List<ImageReference> = scan().images): List<FolderInfo> = images
        .groupingBy { it.folderPath }
        .eachCount()
        .map { (path, count) -> FolderInfo(path, count) }
        .sortedByDescending { it.imageCount }

    private fun scanMediaStore(): PhotoScan {
        val images = mutableListOf<ImageReference>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DISPLAY_NAME,
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC"

        val cursor = try {
            context.contentResolver.query(collection, projection, null, null, sortOrder)
        } catch (e: SecurityException) {
            Log.w(TAG, "Photos permission is gone", e)
            null
        }
        if (cursor == null) {
            Log.w(TAG, "Gallery query returned nothing — permission may have been revoked")
            return PhotoScan(emptyList(), complete = false)
        }
        cursor.use {
            val idColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val dateTakenColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val dateAddedColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val dataColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val displayNameColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)

            while (it.moveToNext()) {
                val dateTaken = it.getLong(dateTakenColumn)
                val dateAdded = it.getLong(dateAddedColumn) * 1000
                val filePath = it.getString(dataColumn) ?: ""
                val displayName = it.getString(displayNameColumn) ?: ""
                val timestamp = if (dateTaken > 0) dateTaken
                    else parseTimestampFromFilename(displayName) ?: dateAdded

                images.add(
                    ImageReference(
                        uri = ContentUris.withAppendedId(collection, it.getLong(idColumn)).toString(),
                        timestamp = timestamp,
                        folderPath = filePath.substringBeforeLast("/"),
                        dateAdded = dateAdded,
                    ),
                )
            }
        }
        // Which storage was there to be looked through. A card that has been taken out drops
        // its photos from this list without their having been deleted.
        val volumes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                MediaStore.getExternalVolumeNames(context)
            } catch (e: Exception) {
                emptySet()
            }
        } else {
            emptySet()
        }
        return PhotoScan(images, complete = true, volumes = volumes)
    }

    /** Every image under one granted folder, sub-folders included. Hidden folders are skipped. */
    private fun scanFolder(tree: Uri): PhotoScan {
        val images = mutableListOf<ImageReference>()
        val rootId = try {
            DocumentsContract.getTreeDocumentId(tree)
        } catch (e: IllegalArgumentException) {
            return PhotoScan(emptyList(), complete = false)
        }
        var complete = true
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        // Walked with an explicit stack: one open cursor at a time, however deep the folders go.
        val pending = ArrayDeque(listOf(rootId to PhotoAccessManager.folderPath(rootId)))
        while (pending.isNotEmpty()) {
            val (documentId, path) = pending.removeLast()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId)
            val cursor = try {
                context.contentResolver.query(children, projection, null, null, null)
            } catch (e: Exception) {
                // The grant was taken away, or the storage is not there (an ejected card).
                Log.w(TAG, "Could not list $path", e)
                null
            }
            if (cursor == null) {
                // Part of this folder could not be looked at, so its photos are unknown, not gone.
                complete = false
                continue
            }
            cursor.use {
                while (it.moveToNext()) {
                    val id = it.getString(0) ?: continue
                    val name = it.getString(1) ?: ""
                    val mime = it.getString(2) ?: ""
                    if (name.startsWith(".")) continue
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        pending.addLast(id to "$path/$name")
                    } else if (mime.startsWith("image/")) {
                        val modified = if (it.isNull(3)) 0L else it.getLong(3)
                        val fromName = parseTimestampFromFilename(name)
                        images.add(
                            ImageReference(
                                uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(),
                                timestamp = fromName ?: modified,
                                folderPath = path,
                                dateAdded = modified,
                                timestampIsFileDate = fromName == null,
                            ),
                        )
                    }
                }
            }
        }
        return PhotoScan(images, complete, volumes = setOf(rootId.substringBefore(':')))
    }

    override fun takenTime(uri: String): Long? = try {
        context.contentResolver.openInputStream(uri.toUri())?.use { stream ->
            val exif = ExifInterface(stream)
            val text = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            text?.let { SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(it)?.time }
        }
    } catch (e: Exception) {
        null
    }

    private val filenameTimestampPattern = Regex("""(\d{4})(\d{2})(\d{2})_(\d{2})(\d{2})(\d{2})""")

    private fun parseTimestampFromFilename(filename: String): Long? {
        val match = filenameTimestampPattern.find(filename) ?: return null
        return try {
            val (y, mo, d, h, mi, s) = match.destructured
            val dt = LocalDateTime.of(y.toInt(), mo.toInt(), d.toInt(), h.toInt(), mi.toInt(), s.toInt())
            dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val TAG = "GalleryScanner"
    }
}
