package com.band6.mapssync.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.band6.mapssync.MainActivity
import com.band6.mapssync.R
import com.band6.mapssync.data.BridgeStateHolder
import com.band6.mapssync.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Keep-alive Foreground Service active only while Google Maps is navigating.
 *
 * Uses two app-level defenses against aggressive background freezing (ColorOS 17):
 * 1) Uses FOREGROUND_SERVICE_TYPE_LOCATION when location permission is granted
 *    (same OS exemption tier as Google Maps itself), falling back to DATA_SYNC otherwise.
 * 2) Actively polls getActiveNotifications() every 1.5s while awake so delayed/batched
 *    onNotificationPosted() push callbacks can no longer stall turn-by-turn alerts.
 */
class KeepAliveForegroundService : Service(), LocationListener {

    companion object {
        const val ACTION_START = "com.band6.mapssync.action.KEEP_ALIVE_START"
        const val ACTION_STOP = "com.band6.mapssync.action.KEEP_ALIVE_STOP"
        private const val CHANNEL_ID = "band6_maps_sync_keepalive"
        private const val NOTIFICATION_ID = 4100
        private const val WAKE_LOCK_TIMEOUT_MS = 3L * 60L * 60L * 1000L
        private const val POLL_INTERVAL_MS = 1_500L

        @Volatile
        var activeFgsMode: String = "STOPPED"
            private set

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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var locationManager: LocationManager? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        ensureChannel()
        acquireWakeLock()
        val notification = buildNotification()
        val hasLocation = PermissionHelper.isLocationGranted(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = if (hasLocation) {
                activeFgsMode = "LOCATION"
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                activeFgsMode = "DATA_SYNC"
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        } else {
            activeFgsMode = if (hasLocation) "LOCATION_LEGACY" else "LEGACY"
            startForeground(NOTIFICATION_ID, notification)
        }

        if (hasLocation) {
            startPassiveLocationKeepAlive()
        }
        startActiveNotificationPolling()
        return START_STICKY
    }

    override fun onDestroy() {
        activeFgsMode = "STOPPED"
        stopActiveNotificationPolling()
        stopPassiveLocationKeepAlive()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startActiveNotificationPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                MapsNotificationListenerService.pollActiveMapsNotification()
            }
        }
    }

    private fun stopActiveNotificationPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    @SuppressLint("MissingPermission")
    private fun startPassiveLocationKeepAlive() {
        if (!PermissionHelper.isLocationGranted(this)) return
        if (locationManager != null) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        locationManager = lm
        runCatching {
            if (lm.allProviders.contains(LocationManager.PASSIVE_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 5_000L, 0f, this)
            } else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 10_000L, 10f, this)
            }
        }
    }

    private fun stopPassiveLocationKeepAlive() {
        locationManager?.let { lm ->
            runCatching { lm.removeUpdates(this) }
        }
        locationManager = null
    }

    override fun onLocationChanged(location: Location) = Unit

    @Deprecated("Deprecated in API 29")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) = Unit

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
            .setContentText("Chủ động đọc live Google Maps → HONOR Band 6 (1.5s)")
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
        stopActiveNotificationPolling()
        stopPassiveLocationKeepAlive()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        BridgeStateHolder.onNavigationSessionEnded(this)
    }
}
