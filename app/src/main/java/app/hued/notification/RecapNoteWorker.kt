package app.hued.notification

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.hued.MainActivity
import app.hued.R
import app.hued.data.SettingsStore
import app.hued.data.model.TimePeriod
import app.hued.data.repository.PaletteRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Runs once a day. When a month or a year has just closed and the user asked to hear about it,
 * sends one note that opens that month, or that year's recap. Silent when there were no photos.
 */
@HiltWorker
class RecapNoteWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val settings: SettingsStore,
    private val paletteRepository: PaletteRepository,
    private val permission: NotificationPermissionHelper,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val note = RecapNotes.due(
            LocalDate.now(),
            settings.notePreferences(),
            settings.lastMonthNoted(),
            settings.lastYearNoted(),
        ) ?: return Result.success()

        // Remembered whether or not it is shown, so a quiet month is not asked about again.
        val context = applicationContext
        when (note) {
            is RecapNote.MonthClosed -> {
                settings.setLastMonthNoted(note.month.toString())
                val palette = paletteRepository.getPaletteByStart(TimePeriod.MONTH, note.month.atDay(1).toEpochDay())
                if (palette != null && permission.hasNotificationPermission()) {
                    val name = note.month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
                    show(context.getString(R.string.notification_month_ready, name), MONTH_ID) {
                        putExtra(MainActivity.EXTRA_OPEN_MONTH, true)
                    }
                }
            }
            is RecapNote.YearClosed -> {
                settings.setLastYearNoted(note.year)
                // The year's note stands in for December's.
                settings.setLastMonthNoted("${note.year}-12")
                val palette = paletteRepository.getPaletteByStart(TimePeriod.YEAR, LocalDate.of(note.year, 1, 1).toEpochDay())
                if (palette != null && permission.hasNotificationPermission()) {
                    show(context.getString(R.string.notification_year_ready, note.year), YEAR_ID) {
                        putExtra(MainActivity.EXTRA_OPEN_RECAP_YEAR, note.year)
                    }
                }
            }
        }
        return Result.success()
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
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        context.getSystemService(android.app.NotificationManager::class.java).notify(id, notification)
    }

    private companion object {
        const val MONTH_ID = 101
        const val YEAR_ID = 102
    }
}
