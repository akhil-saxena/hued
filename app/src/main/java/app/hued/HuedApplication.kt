package app.hued

import app.hued.notification.NotificationScheduler
import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.hued.processing.PhotoWatch
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class HuedApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var photoWatch: PhotoWatch

    @Inject
    lateinit var notificationScheduler: NotificationScheduler

    override fun onCreate() {
        super.onCreate()
        // Watch for new photos from the moment the process exists, so the palettes, the widgets
        // and the wallpaper follow the camera without the app being opened.
        photoWatch.arm()
        notificationScheduler.scheduleRecapNotes()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
