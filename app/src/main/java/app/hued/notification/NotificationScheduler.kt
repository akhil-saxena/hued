package app.hued.notification

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /**
     * A once-a-day look, mid-morning, for a week, a month or a year that has just closed. Safe to
     * call on every start: an existing schedule is left as it is.
     */
    fun scheduleNotes() {
        val workManager = WorkManager.getInstance(context)
        // Earlier versions ran the weekly note on a seven-day timer of its own, which could come
        // loose from Monday. The daily look decides by the date instead.
        LEGACY_WORK_NAMES.forEach(workManager::cancelUniqueWork)

        val now = LocalDateTime.now()
        val today = now.toLocalDate().atTime(NOTE_HOUR, 0)
        val next = if (today.isAfter(now)) today else today.plusDays(1)
        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            daily().setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES).build(),
        )
    }

    /** Called by the worker as it finishes, so that the next look is at the hour, not a day from now. */
    fun scheduleTomorrow() {
        val next = LocalDateTime.now().toLocalDate().plusDays(1).atTime(NOTE_HOUR, 0)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            daily().setNextScheduleTimeOverride(next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()).build(),
        )
    }

    private fun daily() = PeriodicWorkRequestBuilder<RecapNoteWorker>(1, TimeUnit.DAYS)

    private companion object {
        const val WORK_NAME = "hued_recap_notes"
        const val NOTE_HOUR = 10
        val LEGACY_WORK_NAMES = listOf("hued_weekly_palette", "hued_weekly_process")
    }
}
