package com.band6.mapssync.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.band6.mapssync.MainActivity
import com.band6.mapssync.R
import com.band6.mapssync.domain.Band6Payload
import com.band6.mapssync.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

object Band6NotificationEmitter {

    const val CHANNEL_ID = "band6_turn_alerts_v2"
    private const val LEGACY_CHANNEL_ID = "band6_turn_alerts"
    private const val BASE_NOTIFICATION_ID = 4200
    private const val CANCEL_BEFORE_NOTIFY_DELAY_MS = 150L
    private const val AUTO_DISMISS_DELAY_MS = 8000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nextId = AtomicInteger(BASE_NOTIFICATION_ID)
    private var lastNotificationId: Int = -1

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        // Delete legacy silent channel so Android does not reuse cached silent settings
        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_ID) }

        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.channel_turn_alerts_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_turn_alerts_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 150L)
            setShowBadge(true)
        }
        nm.createNotificationChannel(channel)
    }

    /**
     * Huawei Health / Honor Health ignores FLAG_ONGOING_EVENT updates, silent alerts,
     * and often skips CATEGORY_NAVIGATION. Use a normal non-silent CATEGORY_MESSAGE
     * alert with an incremented ID so HONOR Band 6 wakes & vibrates reliably.
     */
    fun emit(
        context: Context,
        payload: Band6Payload,
        autoDismissOnPhone: Boolean
    ): Boolean {
        if (!PermissionHelper.isPostNotificationsGranted(context)) return false
        val appContext = context.applicationContext
        ensureChannel(appContext)

        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false

        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle(payload.title)
            .setContentText(payload.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(payload.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setOngoing(false)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(contentIntent)
            .build()

        val previousId = lastNotificationId
        val newId = nextId.incrementAndGet()
        lastNotificationId = newId

        scope.launch {
            if (previousId > 0) {
                nm.cancel(previousId)
                delay(CANCEL_BEFORE_NOTIFY_DELAY_MS)
            }
            nm.notify(newId, notification)

            if (autoDismissOnPhone) {
                delay(AUTO_DISMISS_DELAY_MS)
                nm.cancel(newId)
            }
        }
        return true
    }

    fun clearAll(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (lastNotificationId > 0) {
            nm.cancel(lastNotificationId)
            lastNotificationId = -1
        }
    }
}
