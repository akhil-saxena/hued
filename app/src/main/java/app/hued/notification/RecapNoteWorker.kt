package app.hued.notification

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.hued.MainActivity
import app.hued.R
import app.hued.data.SettingsStore
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import app.hued.processing.GalleryProcessor
import app.hued.processing.PaletteSurfaces
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException

/**
 * Runs once a day. Brings the palettes, the widgets and the wallpaper up to date, so none of them
 * says "this week" about last week; and when a week, a month or a year has just closed and the
 * user asked to hear about it, sends one note that opens it. Silent when there were no photos.
 */
@HiltWorker
class RecapNoteWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val settings: SettingsStore,
    private val paletteRepository: PaletteRepository,
    private val permission: NotificationPermissionHelper,
    private val processor: GalleryProcessor,
    private val surfaces: PaletteSurfaces,
    private val scheduler: NotificationScheduler,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // Whatever was taken since the app was last open, so the period a note is about is whole.
        try {
            processor.run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("RecapNoteWorker", "Could not read new photos", e)
        }
        // Whether or not anything was read: a new day may have begun a new week.
        surfaces.refresh()

        val today = LocalDate.now()
        val noted = settings.noted()
        RecapNotes.due(today, settings.notePreferences(), noted)?.let { note ->
            // Remembered whether or not it is shown, so a quiet month is not asked about again.
            settings.setNoted(RecapNotes.after(note, today, noted))
            if (permission.notificationsAllowed()) show(note)
        }
        // Each run starts a little after its time; naming the next keeps that from adding up.
        scheduler.scheduleTomorrow()
        return Result.success()
    }

    private suspend fun show(note: RecapNote) {
        val context = applicationContext
        when (note) {
            is RecapNote.WeekClosed -> {
                val start = note.start.toEpochDay()
                val photos = paletteRepository.getPaletteByStart(TimePeriod.WEEK, start)?.photoCount ?: 0
                // Below this there is little to look at: silence, not guilt.
                if (photos >= MIN_WEEK_PHOTOS) {
                    show(context.getString(R.string.notification_weekly_title), WEEK_ID) {
                        putExtra(MainActivity.EXTRA_OPEN_WEEK, start)
                    }
                }
            }
            is RecapNote.MonthClosed -> {
                val start = note.month.atDay(1).toEpochDay()
                if (paletteRepository.getPaletteByStart(TimePeriod.MONTH, start) != null) {
                    val name = note.month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
                    show(context.getString(R.string.notification_month_ready, name), MONTH_ID) {
                        putExtra(MainActivity.EXTRA_OPEN_MONTH, start)
                    }
                }
            }
            is RecapNote.YearClosed -> {
                val start = LocalDate.of(note.year, 1, 1).toEpochDay()
                if (paletteRepository.getPaletteByStart(TimePeriod.YEAR, start) != null) {
                    show(context.getString(R.string.notification_year_ready, note.year), YEAR_ID) {
                        putExtra(MainActivity.EXTRA_OPEN_RECAP_YEAR, note.year)
                    }
                }
            }
        }
    }

    private fun show(text: String, id: Int, extras: Intent.() -> Unit) {
        val context = applicationContext
        NoteChannel.ensure(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            extras()
        }
        val pending = PendingIntent.getActivity(
            context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, NoteChannel.ID)
            .setSmallIcon(R.drawable.ic_stat_hued)
            // The sentence is all there is to say; Android puts the app's name above it.
            .setContentTitle(text)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }

    private companion object {
        const val MIN_WEEK_PHOTOS = 5
        const val WEEK_ID = 100
        const val MONTH_ID = 101
        const val YEAR_ID = 102
    }
}
