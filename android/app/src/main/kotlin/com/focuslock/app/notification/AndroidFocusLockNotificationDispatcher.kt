package com.focuslock.app.notification

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.MainActivity
import com.focuslock.app.R
import com.focuslock.core.database.repository.FocusLockDataRepository
import com.focuslock.enforcement.restrictionengine.FocusLockNotificationDispatcher
import com.focuslock.enforcement.usagemonitor.AndroidPermissionInspector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AndroidFocusLockNotificationDispatcher(
    private val context: Context,
    private val repository: FocusLockDataRepository,
    private val permissionInspector: AndroidPermissionInspector
) : FocusLockNotificationDispatcher {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun notifyFocusCompleted(sessionLabel: String, durationMinutes: Int) {
        postIfAllowed(
            notificationId = NOTIF_ID_FOCUS_COMPLETED,
            title = "Focus session completed",
            body = "$sessionLabel ($durationMinutes min) finished. Daily allowances were not altered."
        )
    }

    override fun notifyLimitReached(packageName: String, appName: String, dailyLimitMinutes: Int) {
        postIfAllowed(
            notificationId = NOTIF_ID_LIMIT_BASE + (packageName.hashCode() and 0x0FFF),
            title = "$appName daily allowance reached",
            body = "Your ${dailyLimitMinutes}m daily limit for $appName has been reached."
        )
    }

    override fun notifyDailyReset(dayKey: String) {
        postIfAllowed(
            notificationId = NOTIF_ID_DAILY_RESET,
            title = "Daily allowances reset",
            body = "Fresh daily app allowances are now active for $dayKey."
        )
    }

    private fun postIfAllowed(notificationId: Int, title: String, body: String) {
        scope.launch {
            if (!permissionInspector.hasNotificationPermission()) return@launch
            val prefs = repository.getUserPreferencesOnce()
            if (!prefs.notificationsEnabled) return@launch

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, FocusLockApplication.CHANNEL_FOCUS_STATUS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.notify(notificationId, notification)
        }
    }

    companion object {
        private const val NOTIF_ID_FOCUS_COMPLETED = 1001
        private const val NOTIF_ID_DAILY_RESET = 1002
        private const val NOTIF_ID_LIMIT_BASE = 2000
    }
}
