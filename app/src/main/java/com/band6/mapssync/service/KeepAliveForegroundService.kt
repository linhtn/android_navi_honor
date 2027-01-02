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
 * Keep-alive Foreground Service that prevents ColorOS 17 from freezing Band6 Maps Sync.
 *
 * Defenses:
 * 1) Started immediately when user taps "Bật đồng bộ" (while app is in foreground)
 *    so Android 14–17 never rejects it with ForegroundServiceStartNotAllowedException.
 * 2) Uses FOREGROUND_SERVICE_TYPE_LOCATION + low-power active FUSED/GPS updates when
 *    location permission is granted (same OS exemption tier as Google Maps), with safe
 *    fallback to DATA_SYNC and full error telemetry in Debug Log.
 * 3) Runs a 1.5s active getActiveNotifications() poll loop on Dispatchers.IO while
 *    holding a PARTIAL_WAKE_LOCK so delayed push callbacks cannot stall alerts.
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

        @Volatile
        var pollTickCount: Long = 0L
            private set

        @Volatile
        var lastFgsError: String? = null
            private set

        fun start(context: Context) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, KeepAliveForegroundService::class.java).apply {
                action = ACTION_START
            }
            try {
                ContextCompat.startForegroundService(appContext, intent)
            } catch (t: Throwable) {
                lastFgsError = "${t.javaClass.simpleName}: ${t.message}"
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, KeepAliveForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { appContext.stopService(intent) }
        }
    }

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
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
        var startedAsLocation = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (hasLocation) {
                try {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                    )
                    activeFgsMode = "LOCATION"
                    lastFgsError = null
                    startedAsLocation = true
                } catch (t: Throwable) {
                    lastFgsError = "LOCATION_FALLBACK: ${t.javaClass.simpleName}: ${t.message}"
                }
            }
            if (!startedAsLocation) {
                try {
                    ServiceCompat.startForeground(
                        this,
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                    activeFgsMode = "DATA_SYNC"
                } catch (t: Throwable) {
                    activeFgsMode = "FAILED"
                    lastFgsError = "DATA_SYNC_FAIL: ${t.javaClass.simpleName}: ${t.message}"
                }
            }
        } else {
            activeFgsMode = if (hasLocation) "LOCATION_LEGACY" else "LEGACY"
            startedAsLocation = hasLocation
            startForeground(NOTIFICATION_ID, notification)
        }

        if (startedAsLocation) {
            startActiveLocationKeepAlive()
        }
        startActiveNotificationPolling()
        return START_STICKY
    }

    override fun onDestroy() {
        activeFgsMode = "STOPPED"
        stopActiveNotificationPolling()
        stopActiveLocationKeepAlive()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startActiveNotificationPolling() {
        if (pollJob?.isActive == true) return
        pollJob = ioScope.launch {
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                pollTickCount++
                MapsNotificationListenerService.pollActiveMapsNotification()
            }
        }
    }

    private fun stopActiveNotificationPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    @SuppressLint("MissingPermission")
    private fun startActiveLocationKeepAlive() {
        if (!PermissionHelper.isLocationGranted(this)) return
        if (locationManager != null) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        locationManager = lm
        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    lm.allProviders.contains(LocationManager.FUSED_PROVIDER) ->
                    lm.requestLocationUpdates(LocationManager.FUSED_PROVIDER, 10_000L, 15f, this)
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                    lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 10_000L, 15f, this)
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 10_000L, 15f, this)
                lm.allProviders.contains(LocationManager.PASSIVE_PROVIDER) ->
                    lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 5_000L, 0f, this)
            }
        }.onFailure { t ->
            lastFgsError = "LOC_REQ: ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    private fun stopActiveLocationKeepAlive() {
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
        stopActiveLocationKeepAlive()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        BridgeStateHolder.onNavigationSessionEnded(this)
    }
}
