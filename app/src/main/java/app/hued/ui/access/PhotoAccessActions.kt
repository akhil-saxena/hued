package app.hued.ui.access

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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

// A dialog has to appear before it can be answered; a refusal quicker than this was not a person.
private const val NOBODY_ANSWERS_FASTER_MILLIS = 350L

/** The app's own page in system settings, where every permission can be changed. */
internal fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

@Composable
fun rememberPhotoAccessActions(
    onFolderPicked: (treeUri: String) -> Unit,
    onPhotosAllowed: () -> Unit,
): PhotoAccessActions {
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        // Null means the picker was closed without choosing: nothing changes.
        if (uri != null) onFolderPicked(uri.toString())
    }
    val context = LocalContext.current
    // When the dialog was asked for, to tell an answer from a dialog that never came.
    var askedAt by remember { mutableLongStateOf(0L) }
    val permissionDialog = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { answers ->
        // On Android 14+ "select photos" grants only the user-selected permission; that counts.
        if (answers.values.any { it }) {
            onPhotosAllowed()
        } else if (SystemClock.elapsedRealtime() - askedAt < NOBODY_ANSWERS_FASTER_MILLIS) {
            // Refused twice, Android answers for the user without showing anything. The app's page
            // in system settings is then the only way, so the button leads there.
            openAppSettings(context)
        }
    }
    return remember(folderPicker, permissionDialog) {
        PhotoAccessActions(
            chooseFolder = { folderPicker.launch(cameraFolder()) },
            allowPhotos = {
                askedAt = SystemClock.elapsedRealtime()
                permissionDialog.launch(PhotoAccessManager.mediaPermissions())
            },
        )
    }
}
