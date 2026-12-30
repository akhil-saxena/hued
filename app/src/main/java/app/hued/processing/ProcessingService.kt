package app.hued.processing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.hued.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Keeps the app alive while photos are read. The reading itself is [GalleryProcessor]; this class
 * only holds the foreground notification and decides, through [ProcessingQueue], which requested
 * run happens next.
 */
@AndroidEntryPoint
class ProcessingService : Service() {

    @Inject lateinit var processor: GalleryProcessor

    private val serviceScope = CoroutineScope(SupervisorJob())
    private val queue = ProcessingQueue()

    @Volatile
    private var currentRun: Job? = null

    companion object {
        const val CHANNEL_ID = "hued_processing"
        const val NOTIFICATION_ID = 1
        private const val EXTRA_MODE = "mode"

        /** The one way to ask for processing, so every caller states what kind of run it wants. */
        fun start(context: Context, mode: ProcessingMode = ProcessingMode.INCREMENTAL) {
            val intent = Intent(context, ProcessingService::class.java).putExtra(EXTRA_MODE, mode.name)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.processing_notification)))
        serviceScope.launch {
            processor.progress.collect { progress ->
                if (progress != null && progress.total > 0) {
                    updateNotification(
                        getString(R.string.processing_notification) + "  " +
                            getString(R.string.count_of_total, progress.done, progress.total),
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A restart by the system after the process was killed carries no intent: pick up
        // whatever is new.
        val mode = intent?.getStringExtra(EXTRA_MODE)
            ?.let { name -> ProcessingMode.entries.firstOrNull { it.name == name } }
            ?: ProcessingMode.INCREMENTAL

        // Only one run at a time. A request that arrives mid-run is queued, and one that changes
        // what should be read also stops the run in flight — otherwise that run keeps writing
        // results for a scope that no longer holds.
        when (queue.request(mode, startId)) {
            ProcessingQueue.Decision.START -> serviceScope.launch { runQueue() }
            ProcessingQueue.Decision.RESTART -> currentRun?.cancel()
            ProcessingQueue.Decision.QUEUED -> Unit
        }
        return START_STICKY
    }

    private suspend fun runQueue() {
        var lastStartId = 0
        try {
            while (true) {
                val mode = when (val next = queue.next()) {
                    is ProcessingQueue.Next.Run -> next.mode
                    is ProcessingQueue.Next.Idle -> {
                        lastStartId = next.lastStartId
                        break
                    }
                }
                try {
                    coroutineScope {
                        val run = launch { processor.run(mode) }
                        currentRun = run
                        run.join()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Without this the coroutine dies before the service stops and it is stranded
                    // in the foreground with a permanent "Reading your photos…" notification.
                    android.util.Log.e("ProcessingService", "Gallery processing failed", e)
                }
            }
        } finally {
            // Stop only if no newer request arrived since the queue went idle; a newer one has
            // already started its own loop and must not be torn down with this one.
            stopSelf(lastStartId)
        }
    }

    /** Android 15 limits how long this kind of service may run in a day; stop when told to. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_share) // placeholder icon
            .setOngoing(true)
            .setSilent(true)
            .build()

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_processing_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.channel_processing_description)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
