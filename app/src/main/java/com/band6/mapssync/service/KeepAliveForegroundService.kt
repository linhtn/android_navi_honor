package com.band6.mapssync.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.band6.mapssync.MainActivity
import com.band6.mapssync.R
import com.band6.mapssync.data.BridgeStateHolder

/**
 * Lightweight Foreground Service + PARTIAL_WAKE_LOCK active only during an active
 * Google Maps navigation session so OPPO ColorOS 17 cannot freeze Band6 Maps Sync
 * (which causes 1.5–4.5 min silent gaps followed by 50–80ms notification burst dumps).
 */
class KeepAliveForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.band6.mapssync.action.KEEP_ALIVE_START"
        const val ACTION_STOP = "com.band6.mapssync.action.KEEP_ALIVE_STOP"
        private const val CHANNEL_ID = "band6_maps_sync_keepalive"
        private const val NOTIFICATION_ID = 4100
        private const val WAKE_LOCK_TIMEOUT_MS = 3L * 60L * 60L * 1000L

        fun start(context: Context) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, KeepAliveForegroundService::class.java).apply {
                action = ACTION_START
            }
            runCatching { ContextCompat.startForegroundService(appContext, intent) }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, KeepAliveForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { appContext.stopService(intent) }
        }
    }

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        ensureChannel()
        acquireWakeLock()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, KeepAliveForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_notification)
            .setContentTitle("Band6 Maps Sync đang chạy nền")
            .setContentText("Giữ kết nối tức thời Google Maps → HONOR Band 6")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setSilent(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .addAction(0, "Dừng", stopPendingIntent)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Giữ chạy nền khi dẫn đường",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Ngăn hệ thống đóng băng Band6 Maps Sync khi tắt màn hình lúc đang chỉ đường"
            enableVibration(false)
            setSound(null, null)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val wl = wakeLock ?: pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Band6MapsSync::KeepAliveWakeLock"
        ).apply {
            setReferenceCounted(false)
            wakeLock = this
        }
        if (!wl.isHeld) {
            runCatching { wl.acquire(WAKE_LOCK_TIMEOUT_MS) }
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { wl ->
            runCatching {
                if (wl.isHeld) wl.release()
            }
        }
        wakeLock = null
    }

    private fun stopSelfCleanly() {
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        BridgeStateHolder.onNavigationSessionEnded(this)
    }
}
