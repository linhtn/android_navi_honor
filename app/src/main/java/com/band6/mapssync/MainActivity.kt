package com.band6.mapssync

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.band6.mapssync.data.BridgeStateHolder
import com.band6.mapssync.data.SettingsRepository
import com.band6.mapssync.service.Band6NotificationEmitter
import com.band6.mapssync.ui.screens.DashboardScreen
import com.band6.mapssync.ui.screens.DebugScreen
import com.band6.mapssync.ui.screens.LogsScreen
import com.band6.mapssync.ui.screens.SettingsScreen
import com.band6.mapssync.ui.theme.AccentGreen
import com.band6.mapssync.ui.theme.Band6MapsSyncTheme
import com.band6.mapssync.ui.theme.BgDark
import com.band6.mapssync.ui.theme.SurfaceDark
import com.band6.mapssync.ui.theme.TextMuted
import com.band6.mapssync.util.PermissionHelper
import kotlinx.coroutines.launch

private enum class AppTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Tổng quan", Icons.Rounded.Dashboard),
    LOGS("Nhật ký", Icons.Rounded.History),
    SETTINGS("Cài đặt", Icons.Rounded.Settings),
    DEBUG("Debug", Icons.Rounded.BugReport)
}

class MainActivity : ComponentActivity() {

    private var refreshTick = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BridgeStateHolder.init(this)
        Band6NotificationEmitter.ensureChannel(this)

        setContent {
            Band6MapsSyncTheme {
                Band6MainApp(
                    context = this,
                    refreshTick = refreshTick.value,
                    onRefreshPermissions = { refreshTick.value++ }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick.value++
    }
}

@Composable
private fun Band6MainApp(
    context: ComponentActivity,
    refreshTick: Int,
    onRefreshPermissions: () -> Unit
) {
    var currentTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    val runtimeState by BridgeStateHolder.state.collectAsState()
    val settings by SettingsRepository.settings.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val listenerEnabled = remember(refreshTick) { PermissionHelper.isNotificationListenerEnabled(context) }
    val postNotifGranted = remember(refreshTick) { PermissionHelper.isPostNotificationsGranted(context) }
    val batteryIgnored = remember(refreshTick) { PermissionHelper.isIgnoringBatteryOptimizations(context) }
    val locationGranted = remember(refreshTick) { PermissionHelper.isLocationGranted(context) }

    val postNotifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Đã cấp quyền phát thông báo" else "Chưa cấp quyền POST_NOTIFICATIONS"
            )
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        onRefreshPermissions()
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        scope.launch {
            snackbarHostState.showSnackbar(
                if (ok) "Đã cấp quyền Vị trí — bật chế độ chống đóng băng LOCATION!" else "Chưa cấp quyền Vị trí (sẽ dùng DATA_SYNC)"
            )
        }
    }

    val requestPostNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            PermissionHelper.openAppNotificationSettings(context)
        }
    }

    val requestLocationPermission: () -> Unit = {
        locationLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    Scaffold(
        containerColor = BgDark,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AccentGreen,
                            selectedTextColor = AccentGreen,
                            unselectedIconColor = TextMuted,
                            unselectedTextColor = TextMuted,
                            indicatorColor = AccentGreen.copy(alpha = 0.16f)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                AppTab.DASHBOARD -> DashboardScreen(
                    context = context,
                    runtimeState = runtimeState,
                    settings = settings,
                    listenerEnabled = listenerEnabled,
                    postNotifGranted = postNotifGranted,
                    batteryIgnored = batteryIgnored,
                    locationGranted = locationGranted,
                    onRequestPostNotifications = requestPostNotifications,
                    onRequestLocationPermission = requestLocationPermission,
                    onShowMessage = showMessage
                )

                AppTab.LOGS -> LogsScreen(
                    logs = runtimeState.logs,
                    onClearLogs = {
                        BridgeStateHolder.clearLogs()
                        showMessage("Đã xóa nhật ký")
                    },
                    onShowMessage = showMessage
                )

                AppTab.SETTINGS -> SettingsScreen(
                    context = context,
                    settings = settings,
                    onShowMessage = showMessage
                )

                AppTab.DEBUG -> DebugScreen(
                    context = context,
                    runtimeState = runtimeState,
                    onShowMessage = showMessage
                )
            }
        }
    }
}
