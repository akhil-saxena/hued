package app.hued.notification

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationPermissionHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /**
     * Whether a note would be seen: the permission is given, and neither the app's notifications
     * nor the channel the notes use has been switched off in Android's own settings.
     */
    fun notificationsAllowed(): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(NoteChannel.ID)
        return channel?.importance != NotificationManager.IMPORTANCE_NONE
    }
}
