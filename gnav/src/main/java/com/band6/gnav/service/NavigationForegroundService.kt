package com.band6.gnav.service

import android.annotation.SuppressLint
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
import androidx.core.app.ServiceCompat
import com.band6.gnav.data.NavigationSessionManager
import com.band6.gnav.domain.GeoMath
import com.band6.gnav.domain.LatLng
import com.band6.gnav.util.PermissionHelper

class NavigationForegroundService : Service(), LocationListener {

    companion object {
        const val ACTION_START = "com.band6.gnav.action.START_NAV"
        const val ACTION_START_DEMO = "com.band6.gnav.action.START_DEMO"
        const val ACTION_STOP = "com.band6.gnav.action.STOP_NAV"
        private const val HIGH_ACCURACY_FRESH_WINDOW_MS = 8_000L
        private const val WAKE_LOCK_TIMEOUT_MS = 3L * 60L * 60L * 1000L
        private const val MAX_ACCEPTED_ACCURACY_METERS = 45f
        private const val MIN_BEARING_DISPLACEMENT_METERS = 8.0
    }

    private var locationManager: LocationManager? = null
    private var lastHighAccuracyFixMs: Long = 0L
    private var lastAcceptedLocation: LatLng? = null
    private var lastValidBearing: Float = 0f
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelfCleanly()
                NavigationSessionManager.stopNavigation(this)
                return START_NOT_STICKY
            }

            ACTION_START_DEMO -> {
                acquireWakeLock()
                val notification = Band6AlertEmitter.buildForegroundNotification(
                    this,
                    "Đang chạy thử (Demo) — giữ chạy khi tắt màn hình"
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceCompat.startForeground(
                        this,
                        Band6AlertEmitter.FG_NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(Band6AlertEmitter.FG_NOTIFICATION_ID, notification)
                }
                return START_NOT_STICKY
            }

            else -> {
                if (!PermissionHelper.isLocationGranted(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                acquireWakeLock()
                val notification = Band6AlertEmitter.buildForegroundNotification(
                    this,
                    "Đang bắt tín hiệu GPS..."
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceCompat.startForeground(
                        this,
                        Band6AlertEmitter.FG_NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                    )
                } else {
                    startForeground(Band6AlertEmitter.FG_NOTIFICATION_ID, notification)
                }
                startLocationUpdates()
                return START_STICKY
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (!PermissionHelper.isLocationGranted(this)) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        locationManager = lm
        runCatching { lm.removeUpdates(this) }

        if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            runCatching {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, this)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            lm.allProviders.contains(LocationManager.FUSED_PROVIDER)
        ) {
            runCatching {
                lm.requestLocationUpdates(LocationManager.FUSED_PROVIDER, 1_000L, 0f, this)
            }
        }
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            runCatching {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3_000L, 5f, this)
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        val now = System.currentTimeMillis()
        val isHighAccuracyProvider = location.provider == LocationManager.GPS_PROVIDER ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && location.provider == LocationManager.FUSED_PROVIDER)

        if (!isHighAccuracyProvider && (now - lastHighAccuracyFixMs) < HIGH_ACCURACY_FRESH_WINDOW_MS) {
            return
        }
        if (isHighAccuracyProvider) {
            lastHighAccuracyFixMs = now
        }

        // Ignore noisy urban GPS spikes (> 45m) once we already have a lock, preventing false reroutes
        if (location.hasAccuracy() && location.accuracy > MAX_ACCEPTED_ACCURACY_METERS && lastAcceptedLocation != null) {
            return
        }

        val currentLoc = LatLng(location.latitude, location.longitude)
        val computedBearing = when {
            location.hasBearing() && location.bearing > 0f && (!location.hasSpeed() || location.speed >= 1.5f) -> {
                lastValidBearing = location.bearing
                location.bearing
            }
            lastAcceptedLocation != null && GeoMath.distanceMeters(lastAcceptedLocation!!, currentLoc) >= MIN_BEARING_DISPLACEMENT_METERS -> {
                val b = GeoMath.bearingDegrees(lastAcceptedLocation!!, currentLoc)
                lastValidBearing = b
                b
            }
            else -> lastValidBearing
        }
        lastAcceptedLocation = currentLoc

        NavigationSessionManager.onGpsLocation(
            context = this,
            loc = currentLoc,
            bearing = computedBearing,
            accuracy = if (location.hasAccuracy()) location.accuracy else null
        )
    }

    @Deprecated("Deprecated in API 29")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) = Unit

    override fun onDestroy() {
        runCatching { locationManager?.removeUpdates(this) }
        locationManager = null
        releaseWakeLock()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val wl = wakeLock ?: pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Band6GNav::NavWakeLock"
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
        runCatching { locationManager?.removeUpdates(this) }
        locationManager = null
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}
