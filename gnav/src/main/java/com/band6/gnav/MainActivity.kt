package com.band6.gnav

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.band6.gnav.data.NavMode
import com.band6.gnav.data.NavigationSessionManager
import com.band6.gnav.data.SettingsRepository
import com.band6.gnav.domain.LatLng
import com.band6.gnav.ui.screens.MapScreen
import com.band6.gnav.ui.screens.SettingsScreen
import com.band6.gnav.ui.screens.WatchScreen
import com.band6.gnav.ui.theme.AccentEmerald
import com.band6.gnav.ui.theme.Band6GNavTheme
import com.band6.gnav.ui.theme.BgDark
import com.band6.gnav.ui.theme.SurfaceDark
import com.band6.gnav.ui.theme.TextMuted
import com.band6.gnav.util.PermissionHelper
import kotlinx.coroutines.launch

private enum class GNavTab(val label: String, val icon: ImageVector) {
    MAP("Bản đồ", Icons.Rounded.Map),
    WATCH("Đồng hồ", Icons.Rounded.Watch),
    SETTINGS("Cài đặt", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {

    private var refreshTick = mutableIntStateOf(0)
    private var initialLocListener: LocationListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SettingsRepository.init(this)
        handleIncomingIntent(intent)
        fetchInitialLocationIfPermitted()

        setContent {
            Band6GNavTheme {
                GNavMainApp(
                    activity = this,
                    refreshTick = refreshTick.intValue,
                    onRefreshPermissions = {
                        refreshTick.intValue++
                        fetchInitialLocationIfPermitted()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshTick.intValue++
        fetchInitialLocationIfPermitted()
    }

    override fun onDestroy() {
        stopInitialLocationListener()
        super.onDestroy()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                if (text.isNotBlank() || !subject.isNullOrBlank()) {
                    NavigationSessionManager.handleSharedGoogleMapsText(this, text, subject)
                    intent.action = null
                }
            }

            Intent.ACTION_VIEW -> {
                val dataStr = intent.dataString.orEmpty()
                if (dataStr.startsWith("geo:", ignoreCase = true)) {
                    NavigationSessionManager.handleSharedGoogleMapsText(this, dataStr)
                    intent.action = null
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchInitialLocationIfPermitted() {
        if (!PermissionHelper.isLocationGranted(this)) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return

        val lastKnown = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (lastKnown != null) {
            NavigationSessionManager.onInitialLocation(
                LatLng(lastKnown.latitude, lastKnown.longitude),
                if (lastKnown.hasBearing()) lastKnown.bearing else 0f,
                if (lastKnown.hasAccuracy()) lastKnown.accuracy else null
            )
        }

        if (initialLocListener != null) return
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                NavigationSessionManager.onInitialLocation(
                    LatLng(location.latitude, location.longitude),
                    if (location.hasBearing()) location.bearing else 0f,
                    if (location.hasAccuracy()) location.accuracy else null
                )
                stopInitialLocationListener()
            }
            @Deprecated("Deprecated in API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }
        initialLocListener = listener
        if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2_000L, 5f, listener) }
        }
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            runCatching { lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2_000L, 10f, listener) }
        }
    }

    private fun stopInitialLocationListener() {
        val listener = initialLocListener ?: return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        runCatching { lm?.removeUpdates(listener) }
        initialLocListener = null
    }
}

@Composable
private fun GNavMainApp(
    activity: ComponentActivity,
    refreshTick: Int,
    onRefreshPermissions: () -> Unit
) {
    var currentTab by remember { mutableStateOf(GNavTab.MAP) }
    val session by NavigationSessionManager.state.collectAsState()
    val settings by SettingsRepository.settings.collectAsState()
    val recentPlaces by SettingsRepository.recentPlaces.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val locationGranted = remember(refreshTick) { PermissionHelper.isLocationGranted(activity) }
    val postNotifGranted = remember(refreshTick) { PermissionHelper.isPostNotificationsGranted(activity) }
    val batteryIgnored = remember(refreshTick) { PermissionHelper.isIgnoringBatteryOptimizations(activity) }

    val isNavigating = session.navMode == NavMode.NAVIGATING_GPS ||
        session.navMode == NavMode.NAVIGATING_DEMO ||
        session.navMode == NavMode.ARRIVED

    // Keep screen on during active navigation if enabled
    LaunchedEffect(isNavigating, settings.keepScreenOn) {
        if (isNavigating && settings.keepScreenOn) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Jump to Map tab automatically when receiving a shared Google Maps destination
    LaunchedEffect(session.isResolvingLink, session.navMode) {
        if (session.isResolvingLink || session.navMode == NavMode.PREVIEW || isNavigating) {
            currentTab = GNavTab.MAP
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        onRefreshPermissions()
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        scope.launch {
            snackbarHostState.showSnackbar(if (ok) "Đã cấp quyền Vị trí (GPS)" else "Chưa cấp quyền Vị trí")
        }
    }

    val postNotifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        scope.launch {
            snackbarHostState.showSnackbar(if (granted) "Đã cấp quyền thông báo Band 6" else "Chưa cấp quyền thông báo")
        }
    }

    val requestLocation: () -> Unit = {
        locationLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }
    val requestPostNotif: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            PermissionHelper.openAppNotificationSettings(activity)
        }
    }
    val showMessage: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    Scaffold(
        containerColor = BgDark,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (!isNavigating) {
                NavigationBar(containerColor = SurfaceDark) {
                    GNavTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AccentEmerald,
                                selectedTextColor = AccentEmerald,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted,
                                indicatorColor = AccentEmerald.copy(alpha = 0.16f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (currentTab) {
                GNavTab.MAP -> MapScreen(
                    session = session,
                    settings = settings,
                    recentPlaces = recentPlaces,
                    locationGranted = locationGranted,
                    postNotifGranted = postNotifGranted,
                    batteryIgnored = batteryIgnored,
                    onRequestLocation = requestLocation,
                    onRequestPostNotif = requestPostNotif,
                    onOpenBatterySettings = { PermissionHelper.openBatteryOptimizationSettings(activity) },
                    onShowMessage = showMessage
                )

                GNavTab.WATCH -> WatchScreen(
                    session = session,
                    settings = settings,
                    onScheduleTest = {
                        if (!postNotifGranted) {
                            requestPostNotif()
                        } else {
                            NavigationSessionManager.scheduleDelayedTest(activity)
                            showMessage("Hãy khóa màn hình — sẽ đẩy lên Band 6 sau 5 giây!")
                        }
                    },
                    onCopyLogs = {
                        val report = NavigationSessionManager.buildDebugReport(activity)
                        val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Band6GNavDebugLog", report))
                        showMessage("Đã copy ${session.logs.size} dòng Debug Log!")
                    },
                    onClearLogs = {
                        NavigationSessionManager.clearLogs()
                        showMessage("Đã xóa lịch sử đẩy")
                    }
                )

                GNavTab.SETTINGS -> SettingsScreen(
                    context = activity,
                    settings = settings,
                    locationGranted = locationGranted,
                    postNotifGranted = postNotifGranted,
                    batteryIgnored = batteryIgnored,
                    onRequestLocation = requestLocation,
                    onRequestPostNotif = requestPostNotif,
                    onShowMessage = showMessage
                )
            }
        }
    }
}
