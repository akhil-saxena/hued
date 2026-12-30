package app.hued.ui.access

import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.hued.processing.PhotoAccessManager

/** The two ways to give hued photos. Each one opens Android's own screen, never one of ours. */
class PhotoAccessActions(
    /** Opens the system folder picker. */
    val chooseFolder: () -> Unit,
    /** Opens the system photos permission dialog ("allow all" / "select photos" on Android 14+). */
    val allowPhotos: () -> Unit,
)

/**
 * Where the folder picker opens: the camera folder on the phone's own storage, since that is the
 * folder most people want. Null before Android 8, where the picker cannot be told where to start.
 */
private fun cameraFolder(): Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:DCIM")
} else {
    null
}

@Composable
fun rememberPhotoAccessActions(
    onFolderPicked: (treeUri: String) -> Unit,
    onPhotosPermission: (granted: Boolean) -> Unit,
): PhotoAccessActions {
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        // Null means the picker was closed without choosing: nothing changes.
        if (uri != null) onFolderPicked(uri.toString())
    }
    val permissionDialog = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { answers ->
        // On Android 14+ "select photos" grants only the user-selected permission; that counts.
        onPhotosPermission(answers.values.any { it })
    }
    return remember(folderPicker, permissionDialog) {
        PhotoAccessActions(
            chooseFolder = { folderPicker.launch(cameraFolder()) },
            allowPhotos = { permissionDialog.launch(PhotoAccessManager.mediaPermissions()) },
        )
    }
}
