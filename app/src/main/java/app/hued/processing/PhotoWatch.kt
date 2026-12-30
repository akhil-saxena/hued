package app.hued.processing

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.hued.data.DevToolsSettingsProvider
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Notices new photos, in two ways.
 *
 * In the background, a job that Android runs when the photo library changes. It waits until the
 * library has been quiet for a few seconds, so a burst of shots is one run, and it only ever reads
 * the photos that are new.
 *
 * In the app, a cheap question asked each time it comes to the front: has the library changed at
 * all since it was last looked at? Only if it has is it scanned.
 */
@Singleton
class PhotoWatch @Inject constructor(
    @ApplicationContext private val context: Context,
    private val accessManager: PhotoAccessManager,
    private val settings: DevToolsSettingsProvider,
) {

    /**
     * Arm the background job. Safe to call often: an armed job is left alone. A content trigger
     * fires once, so [PhotoWatchWorker] calls this again with [afterCurrentRun] when it is done.
     */
    fun arm(afterCurrentRun: Boolean = false) {
        val constraints = Constraints.Builder()
            .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
            .setTriggerContentUpdateDelay(QUIET_SECONDS, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(MAX_WAIT_SECONDS, TimeUnit.SECONDS)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = OneTimeWorkRequestBuilder<PhotoWatchWorker>().setConstraints(constraints).build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            if (afterCurrentRun) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    /**
     * A number Android changes whenever any photo or video is added, changed or removed. Null
     * when it cannot be relied on: before Android 11, or when a granted folder lives somewhere
     * the media library does not index (a cloud drive, say).
     */
    fun libraryGeneration(): Long? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        if (accessManager.folders().any { !it.treeUri.startsWith(LOCAL_STORAGE_PREFIX) }) return null
        return try {
            MediaStore.getGeneration(context, MediaStore.VOLUME_EXTERNAL)
        } catch (e: Exception) {
            null
        }
    }

    /** True when the library is known not to have changed since [remember] was last called. */
    suspend fun unchangedSince(generation: Long?): Boolean =
        generation != null && generation == settings.lastLibraryGeneration()

    suspend fun remember(generation: Long?) {
        if (generation != null) settings.setLastLibraryGeneration(generation)
    }

    companion object {
        private const val WORK_NAME = "hued_photo_watch"
        private const val QUIET_SECONDS = 5L
        private const val MAX_WAIT_SECONDS = 60L
        private const val LOCAL_STORAGE_PREFIX = "content://com.android.externalstorage.documents/"
    }
}

/** Runs when the photo library changes: read what is new, then wait for the next change. */
@HiltWorker
class PhotoWatchWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val processor: GalleryProcessor,
    private val photoWatch: PhotoWatch,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        try {
            // The processor rebuilds the palettes the new photos belong to and then refreshes the
            // widgets and the wallpaper, so nothing more is needed here.
            processor.run()
        } catch (e: Exception) {
            android.util.Log.w("PhotoWatchWorker", "Could not read new photos", e)
        } finally {
            photoWatch.arm(afterCurrentRun = true)
        }
        return Result.success()
    }
}
