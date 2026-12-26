package com.band6.gnav.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.PowerManager
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.band6.gnav.MainActivity
import com.band6.gnav.R
import com.band6.gnav.domain.Band6Payload
import com.band6.gnav.domain.ManeuverType
import com.band6.gnav.domain.UrgencyLevel
import com.band6.gnav.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

object Band6AlertEmitter {

    const val CHANNEL_TURNS = "band6_gnav_turns_v1"
    const val CHANNEL_FG_SERVICE = "band6_gnav_fg_service"
    const val FG_NOTIFICATION_ID = 5100
    private const val BASE_TURN_NOTIFICATION_ID = 5200
    private const val CANCEL_OLD_AFTER_NOTIFY_DELAY_MS = 150L
    private const val AUTO_DISMISS_DELAY_MS = 8_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nextId = AtomicInteger(BASE_TURN_NOTIFICATION_ID)
    private var lastTurnNotificationId: Int = -1

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val turnChannel = NotificationChannel(
            CHANNEL_TURNS,
            context.getString(R.string.channel_turn_alerts_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_turn_alerts_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 150L)
            setShowBadge(true)
        }

        val fgChannel = NotificationChannel(
            CHANNEL_FG_SERVICE,
            context.getString(R.string.channel_fg_service_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_fg_service_desc)
            enableVibration(false)
            setSound(null, null)
            setShowBadge(false)
        }

        nm.createNotificationChannel(turnChannel)
        nm.createNotificationChannel(fgChannel)
    }

    fun emitTurnAlert(
        context: Context,
        payload: Band6Payload,
        autoDismissOnPhone: Boolean
    ): Boolean {
        if (!PermissionHelper.isPostNotificationsGranted(context)) return false
        val appContext = context.applicationContext
        ensureChannels(appContext)
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false

        val contentIntent = openMainActivityPendingIntent(appContext)
        val turnIconRes = turnIconFor(payload.maneuver)
        val accentColor = accentColorFor(payload.urgency)
        val largeIconBitmap = renderTurnBadgeBitmap(appContext, turnIconRes, accentColor)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_TURNS)
            .setSmallIcon(turnIconRes)
            .setLargeIcon(largeIconBitmap)
            .setColor(accentColor)
            .setColorized(false)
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

        val previousId = lastTurnNotificationId
        val newId = nextId.incrementAndGet()
        lastTurnNotificationId = newId

        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val emitWakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Band6GNav::EmitWakeLock"
        )?.apply {
            setReferenceCounted(false)
            runCatching { acquire(3_000L) }
        }

        // Notify-first then cancel previous after 150ms for reliable HONOR Band 6 popup wake
        nm.notify(newId, notification)

        scope.launch {
            try {
                if (previousId > 0 && previousId != newId) {
                    delay(CANCEL_OLD_AFTER_NOTIFY_DELAY_MS)
                    nm.cancel(previousId)
                }
            } finally {
                runCatching {
                    if (emitWakeLock?.isHeld == true) emitWakeLock.release()
                }
            }

            if (autoDismissOnPhone) {
                delay(AUTO_DISMISS_DELAY_MS)
                nm.cancel(newId)
            }
        }
        return true
    }

    fun buildForegroundNotification(context: Context, text: String): Notification {
        ensureChannels(context)
        val contentIntent = openMainActivityPendingIntent(context)
        val stopIntent = Intent(context, NavigationForegroundService::class.java).apply {
            action = NavigationForegroundService.ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            context,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_FG_SERVICE)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle("Band6 GNav đang dẫn đường")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setSilent(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .addAction(0, "Dừng dẫn đường", stopPendingIntent)
            .build()
    }

    fun updateForegroundText(context: Context, text: String) {
        if (!PermissionHelper.isPostNotificationsGranted(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(FG_NOTIFICATION_ID, buildForegroundNotification(context, text))
    }

    fun clearTurnAlerts(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (lastTurnNotificationId > 0) {
            nm.cancel(lastTurnNotificationId)
            lastTurnNotificationId = -1
        }
    }

    private fun openMainActivityPendingIntent(context: Context): PendingIntent {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @DrawableRes
    fun turnIconFor(maneuver: ManeuverType): Int = when (maneuver) {
        ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> R.drawable.ic_turn_right
        ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> R.drawable.ic_turn_left
        ManeuverType.STRAIGHT, ManeuverType.START -> R.drawable.ic_turn_straight
        ManeuverType.ROUNDABOUT -> R.drawable.ic_turn_roundabout
        ManeuverType.U_TURN -> R.drawable.ic_turn_uturn
        ManeuverType.ARRIVE -> R.drawable.ic_turn_arrive
        ManeuverType.OFF_ROUTE -> R.drawable.ic_turn_warning
        ManeuverType.UNKNOWN -> R.drawable.ic_nav_notification
    }

    private fun accentColorFor(urgency: UrgencyLevel): Int = when (urgency) {
        UrgencyLevel.DANGER -> Color.parseColor("#DC2626")
        UrgencyLevel.URGENT -> Color.parseColor("#D97706")
        UrgencyLevel.INFO -> Color.parseColor("#0284C7")
        UrgencyLevel.ARRIVED, UrgencyLevel.NORMAL, UrgencyLevel.PREPARING -> Color.parseColor("#10B981")
    }

    private fun renderTurnBadgeBitmap(
        context: Context,
        @DrawableRes iconRes: Int,
        bgColor: Int
    ): Bitmap? {
        val drawable = ContextCompat.getDrawable(context, iconRes)?.mutate() ?: return null
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 28f, 28f, paint)
        val pad = 22
        drawable.setBounds(pad, pad, size - pad, size - pad)
        drawable.setTint(Color.WHITE)
        drawable.draw(canvas)
        return bitmap
    }
}
