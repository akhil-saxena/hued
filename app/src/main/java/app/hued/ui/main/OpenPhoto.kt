package app.hued.ui.main

import androidx.core.net.toUri
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore

/**
 * Hands one photo to whatever app the user views photos with.
 *
 * A photo read through a granted folder has a document address. Where Android can translate
 * that into the photo library's own address it is used instead, because a gallery app opened
 * that way shows the photo in place, with its neighbours, rather than as a lone file.
 *
 * @return false when no app on the device can show it.
 */
fun openInGallery(context: Context, photoUri: String): Boolean {
    val uri = photoUri.toUri()
    val target = libraryUri(context, uri) ?: uri
    val type = try {
        context.contentResolver.getType(target)
    } catch (e: Exception) {
        null
    } ?: "image/*"
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(target, type)
        // The viewer may not have access of its own; lend it ours for this one photo.
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}

private fun libraryUri(context: Context, uri: Uri): Uri? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !DocumentsContract.isDocumentUri(context, uri)) return null
    return try {
        MediaStore.getMediaUri(context, uri)
    } catch (e: Exception) {
        null
    }
}
