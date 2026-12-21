package com.band6.mapssync.service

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
import com.band6.mapssync.MainActivity
import com.band6.mapssync.R
import com.band6.mapssync.domain.Band6Payload
import com.band6.mapssync.domain.ManeuverType
import com.band6.mapssync.domain.UrgencyLevel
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
    private const val CANCEL_BEFORE_NOTIFY_DELAY_MS = 80L
    private const val AUTO_DISMISS_DELAY_MS = 8000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nextId = AtomicInteger(BASE_NOTIFICATION_ID)
    private var lastNotificationId: Int = -1

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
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

        val turnIconRes = turnIconFor(payload.maneuver)
        val accentColor = accentColorFor(payload.urgency)
        val largeIconBitmap = renderTurnBadgeBitmap(appContext, turnIconRes, accentColor)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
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

        val previousId = lastNotificationId
        val newId = nextId.incrementAndGet()
        lastNotificationId = newId

        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val emitWakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Band6MapsSync::EmitWakeLock"
        )?.apply {
            setReferenceCounted(false)
            runCatching { acquire(3_000L) }
        }

        scope.launch {
            try {
                if (previousId > 0) {
                    nm.cancel(previousId)
                    delay(CANCEL_BEFORE_NOTIFY_DELAY_MS)
                }
                nm.notify(newId, notification)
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

    fun clearAll(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (lastNotificationId > 0) {
            nm.cancel(lastNotificationId)
            lastNotificationId = -1
        }
    }

    @DrawableRes
    private fun turnIconFor(maneuver: ManeuverType): Int = when (maneuver) {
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
        UrgencyLevel.ARRIVED, UrgencyLevel.NORMAL, UrgencyLevel.PREPARING -> Color.parseColor("#16A34A")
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
