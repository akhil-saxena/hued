package app.hued.processing

import androidx.core.net.toUri
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.core.content.ContextCompat
import app.hued.data.model.PhotoAccess
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** A folder the user granted through the system folder picker. */
data class GrantedFolder(val treeUri: String, val name: String)

/**
 * The single answer to "what may hued read?". Nothing is stored by the app: the level is worked
 * out from what Android says is granted, so it can never disagree with the system.
 *
 * Folders granted through the system folder picker take precedence over the photos permission.
 * The app cannot hand a runtime permission back, so after switching from "all photos" to chosen
 * folders the permission may still be granted in system settings; it is simply not used.
 */
@Singleton
class PhotoAccessManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val _state = MutableStateFlow(current())
    val state: StateFlow<PhotoAccess> = _state.asStateFlow()

    private val _folderCount = MutableStateFlow(folders().size)

    /**
     * How many folders are granted. Read straight from the system's list of grants, so anything
     * that shows it (the settings row) is right without a scan of the folders themselves.
     */
    val folderCount: StateFlow<Int> = _folderCount.asStateFlow()

    /** Re-read what is granted. Call after any permission dialog or picker, and on resume. */
    fun refresh(): PhotoAccess {
        _folderCount.value = folders().size
        return current().also { _state.value = it }
    }

    fun folders(): List<GrantedFolder> = context.contentResolver.persistedUriPermissions
        .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
        .sortedBy { it.persistedTime }
        .map { GrantedFolder(it.uri.toString(), folderName(it.uri)) }

    /** Keep the grant the folder picker just returned, so it survives restarts. */
    fun addFolder(treeUri: Uri): Boolean = try {
        context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        refresh()
        true
    } catch (e: SecurityException) {
        android.util.Log.w("PhotoAccessManager", "Could not keep access to $treeUri", e)
        false
    }

    fun removeFolder(treeUri: String) {
        release(treeUri.toUri())
        refresh()
    }

    /** Give every folder grant back, which returns the app to the photos permission. */
    fun removeAllFolders() {
        folders().forEach { release(it.treeUri.toUri()) }
        refresh()
    }

    /** What the photos permission alone allows, ignoring any granted folders. */
    fun mediaAccess(): PhotoAccess = when {
        Build.VERSION.SDK_INT >= 33 -> when {
            granted(Manifest.permission.READ_MEDIA_IMAGES) -> PhotoAccess.ALL
            Build.VERSION.SDK_INT >= 34 &&
                granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> PhotoAccess.SELECTED
            else -> PhotoAccess.NONE
        }
        granted(Manifest.permission.READ_EXTERNAL_STORAGE) -> PhotoAccess.ALL
        else -> PhotoAccess.NONE
    }

    private fun current(): PhotoAccess =
        if (folders().isNotEmpty()) PhotoAccess.FOLDERS else mediaAccess()

    private fun release(uri: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            // Already gone (taken away in system settings): nothing to give back.
        }
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
    /** The permissions to ask for when the user chooses "all photos", for this Android version. */
    fun mediaPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }


        /**
         * A readable name for a picked folder. The system's storage provider names documents
         * "volume:path" ("primary:DCIM/Camera"), so the path is the part after the colon.
         */
        fun folderName(treeUri: Uri): String = folderPath(DocumentsContract.getTreeDocumentId(treeUri))

        fun folderPath(documentId: String): String {
            val path = documentId.substringAfter(':', documentId).trim('/')
            return path.ifEmpty { documentId.substringBefore(':').ifEmpty { documentId } }
        }
    }
}
