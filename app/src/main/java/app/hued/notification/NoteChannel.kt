package app.hued.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import app.hued.R

/** The one channel every note from hued uses: the week's, the month's and the year's. */
object NoteChannel {
    // The id it was created with, when it only carried the weekly note. Kept, so the user's
    // choices for it in system settings carry over; only its name is brought up to date.
    const val ID = "hued_weekly"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            ID,
            context.getString(R.string.channel_weekly_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.channel_weekly_description) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
