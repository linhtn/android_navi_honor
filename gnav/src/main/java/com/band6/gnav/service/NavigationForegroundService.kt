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
import androidx.core.app.ServiceCompat
import com.band6.gnav.data.NavigationSessionManager
import com.band6.gnav.domain.LatLng
import com.band6.gnav.util.PermissionHelper

class NavigationForegroundService : Service(), LocationListener {

    companion object {
        const val ACTION_START = "com.band6.gnav.action.START_NAV"
        const val ACTION_STOP = "com.band6.gnav.action.STOP_NAV"
        private const val GPS_FRESH_WINDOW_MS = 8_000L
    }

    private var locationManager: LocationManager? = null
    private var lastGpsFixMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            NavigationSessionManager.stopNavigation(this)
            return START_NOT_STICKY
        }

        if (!PermissionHelper.isLocationGranted(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = Band6AlertEmitter.buildForegroundNotification(this, "Đang bắt tín hiệu GPS...")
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
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        if (!PermissionHelper.isLocationGranted(this)) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        locationManager = lm
        runCatching { lm.removeUpdates(this) }

        if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            runCatching {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 2f, this)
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
        if (location.provider == LocationManager.NETWORK_PROVIDER && (now - lastGpsFixMs) < GPS_FRESH_WINDOW_MS) {
            return
        }
        if (location.provider == LocationManager.GPS_PROVIDER) {
            lastGpsFixMs = now
        }
        NavigationSessionManager.onGpsLocation(
            context = this,
            loc = LatLng(location.latitude, location.longitude),
            bearing = if (location.hasBearing()) location.bearing else 0f,
            accuracy = if (location.hasAccuracy()) location.accuracy else null
        )
    }

    @Deprecated("Deprecated in API 29")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
        // No-op for API 24-28 compatibility
    }

    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) = Unit

    override fun onDestroy() {
        runCatching { locationManager?.removeUpdates(this) }
        locationManager = null
        super.onDestroy()
    }

    private fun stopSelfCleanly() {
        runCatching { locationManager?.removeUpdates(this) }
        locationManager = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}
