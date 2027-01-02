package com.band6.mapssync.ui.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RoundaboutRight
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TurnLeft
import androidx.compose.material.icons.rounded.TurnRight
import androidx.compose.material.icons.rounded.UTurnLeft
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.band6.mapssync.data.BridgeRuntimeState
import com.band6.mapssync.data.BridgeStateHolder
import com.band6.mapssync.domain.Band6Payload
import com.band6.mapssync.domain.BridgeSettings
import com.band6.mapssync.domain.ManeuverType
import com.band6.mapssync.domain.RawMapNotification
import com.band6.mapssync.domain.UrgencyLevel
import com.band6.mapssync.ui.theme.AccentDanger
import com.band6.mapssync.ui.theme.AccentGreen
import com.band6.mapssync.ui.theme.AccentInfo
import com.band6.mapssync.ui.theme.AccentWarning
import com.band6.mapssync.ui.theme.BorderSubtle
import com.band6.mapssync.ui.theme.SurfaceDark
import com.band6.mapssync.ui.theme.SurfaceElevated
import com.band6.mapssync.ui.theme.TextMuted
import com.band6.mapssync.ui.theme.TextPrimary
import com.band6.mapssync.util.PermissionHelper

@Composable
fun DashboardScreen(
    context: Context,
    runtimeState: BridgeRuntimeState,
    settings: BridgeSettings,
    listenerEnabled: Boolean,
    postNotifGranted: Boolean,
    batteryIgnored: Boolean,
    locationGranted: Boolean,
    onRequestPostNotifications: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val hasRequired = listenerEnabled && postNotifGranted

    val (statusLabel, statusColor) = when {
        !hasRequired -> "Thiếu quyền" to AccentDanger
        runtimeState.liveUpdatesWarning -> "Cảnh báo Live Updates" to AccentWarning
        !runtimeState.syncRunning -> "Sẵn sàng" to AccentInfo
        runtimeState.syncPaused -> "Tạm dừng" to AccentWarning
        runtimeState.activeStep != null -> "Đang dẫn đường" to AccentGreen
        else -> "Đang chờ Google Maps" to AccentGreen
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Band6 Maps Sync",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Qua ${settings.companionApp.displayName}",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
            StatusPill(label = statusLabel, color = statusColor)
        }

        // Live Updates warning (Android 15/16)
        if (runtimeState.liveUpdatesWarning) {
            Card(
                colors = CardDefaults.cardColors(containerColor = AccentWarning.copy(alpha = 0.14f)),
                border = BorderStroke(1.dp, AccentWarning.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Android 15/16 Live Updates đang ẩn chữ từ Google Maps.",
                        color = Color(0xFFFDE68A),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Hãy tắt Live Updates trong Cài đặt → Ứng dụng → Maps → Thông báo.",
                        color = Color(0xFFFEF3C7),
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { PermissionHelper.openGoogleMapsNotificationSettings(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentWarning, contentColor = Color.Black)
                        ) { Text("Mở cài đặt Maps") }
                        TextButton(onClick = { BridgeStateHolder.clearLiveUpdatesWarning() }) {
                            Text("Đã tắt", color = Color(0xFFFDE68A))
                        }
                    }
                }
            }
        }

        // Main Control Card
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Đồng bộ Google Maps → HONOR Band 6",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!runtimeState.syncRunning) {
                        Button(
                            onClick = {
                                if (!hasRequired) {
                                    onShowMessage("Vui lòng cấp đủ Notification Access và POST_NOTIFICATIONS bên dưới.")
                                } else if (BridgeStateHolder.startSync(context)) {
                                    onShowMessage("Đã bật đồng bộ — mở Google Maps để bắt đầu!")
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (hasRequired) AccentGreen else SurfaceElevated,
                                contentColor = if (hasRequired) Color(0xFF052E16) else TextMuted
                            )
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Bật đồng bộ", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                BridgeStateHolder.togglePause()
                                onShowMessage(if (!runtimeState.syncPaused) "Đã tạm dừng" else "Đã tiếp tục")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                if (runtimeState.syncPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (runtimeState.syncPaused) "Tiếp tục" else "Tạm dừng")
                        }
                        OutlinedButton(
                            onClick = {
                                BridgeStateHolder.stopSync(context)
                                onShowMessage("Đã dừng đồng bộ")
                            },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, AccentDanger.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFCA5A5))
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Dừng")
                        }
                    }
                }
            }
        }

        // Sleek AMOLED Preview Card
        AmoledPreviewCard(payload = runtimeState.activePayload)

        // KPI Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KpiCard(
                label = "Đã bắn Band 6",
                value = runtimeState.pushedCount.toString(),
                valueColor = AccentGreen,
                modifier = Modifier.weight(1f)
            )
            KpiCard(
                label = "Đã lọc spam",
                value = runtimeState.filteredCount.toString(),
                valueColor = AccentWarning,
                modifier = Modifier.weight(1f)
            )
            KpiCard(
                label = "Mốc kế tiếp",
                value = runtimeState.nextThresholdMeters?.let { "${it}m" } ?: "—",
                valueColor = AccentInfo,
                modifier = Modifier.weight(1f)
            )
        }

        // Send quick test to real Band 6
        OutlinedButton(
            onClick = {
                if (!postNotifGranted) {
                    onShowMessage("Cần cấp quyền POST_NOTIFICATIONS để gửi tin test.")
                    return@OutlinedButton
                }
                BridgeStateHolder.processIncomingNotification(
                    context = context,
                    raw = RawMapNotification(
                        title = "150 m",
                        text = "Rẽ phải vào Đ. Nguyễn Trãi",
                        subText = "8 phút · 2,4 km",
                        ongoing = false
                    ),
                    sourceOverride = "MANUAL_TEST",
                    bypassCooldown = true
                )
                onShowMessage("Đã bắn thông báo test lên điện thoại & Band 6!")
            },
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, AccentInfo.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentInfo)
        ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Gửi tin test lên HONOR Band 6 ngay")
        }

        OutlinedButton(
            onClick = {
                if (!postNotifGranted) {
                    onShowMessage("Cần cấp quyền POST_NOTIFICATIONS để gửi tin test.")
                    return@OutlinedButton
                }
                BridgeStateHolder.scheduleDelayedTest(context, delayMs = 5000L)
                onShowMessage("Hãy KHÓA MÀN HÌNH ngay! Thông báo sẽ bắn sau 5 giây...")
            },
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, AccentWarning.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentWarning)
        ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Test sau 5 giây (Khóa màn hình ngay)")
        }

        Text(
            text = "Mẹo: Trong ${settings.companionApp.displayName}, hãy BẬT thông báo cho Band6 Maps Sync và TẮT mục \"Chỉ thông báo khi tắt màn hình\" nếu muốn test lúc mở máy.",
            color = TextMuted,
            fontSize = 11.5.sp
        )

        // Permissions Checklist
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Checklist quyền Android",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                PermissionRow(
                    title = "Notification Access",
                    desc = "Đọc thông báo dẫn đường từ Google Maps (bắt buộc)",
                    granted = listenerEnabled,
                    required = true,
                    onClick = { PermissionHelper.openNotificationListenerSettings(context) }
                )
                PermissionRow(
                    title = "POST_NOTIFICATIONS",
                    desc = "Phát thông báo đẩy sang ${settings.companionApp.displayName} (bắt buộc)",
                    granted = postNotifGranted,
                    required = true,
                    onClick = onRequestPostNotifications
                )
                PermissionRow(
                    title = "Bỏ tối ưu pin",
                    desc = "Chống hệ điều hành tắt dịch vụ khi khóa màn hình",
                    granted = batteryIgnored,
                    required = false,
                    onClick = { PermissionHelper.openBatteryOptimizationSettings(context) }
                )
                PermissionRow(
                    title = "Vị trí nền (chống đóng băng)",
                    desc = "Giữ app chạy cấp LOCATION ngang Google Maps khi tắt màn hình",
                    granted = locationGranted,
                    required = false,
                    onClick = onRequestLocationPermission
                )
            }
        }

        // Prominent Disclosure (Google Play friendly)
        Surface(
            color = AccentInfo.copy(alpha = 0.08f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, AccentInfo.copy(alpha = 0.3f))
        ) {
            Text(
                text = "Minh bạch quyền riêng tư: Ứng dụng chỉ đọc thông báo từ Google Maps (com.google.android.apps.maps), xử lý 100% cục bộ trên điện thoại và không gửi dữ liệu lên máy chủ nào.",
                color = Color(0xFFBAE6FD),
                fontSize = 11.5.sp,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
            Text(text = label, color = color, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AmoledPreviewCard(payload: Band6Payload?) {
    val accentColor = when (payload?.urgency) {
        UrgencyLevel.DANGER -> AccentDanger
        UrgencyLevel.URGENT -> AccentWarning
        UrgencyLevel.INFO -> AccentInfo
        else -> AccentGreen
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF020617)),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = maneuverIcon(payload?.maneuver ?: ManeuverType.START),
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(34.dp)
                )
            }
            Text(
                text = payload?.distanceLabel ?: "Sẵn sàng",
                color = TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            )
            if (!payload?.urgencyBadge.isNullOrEmpty()) {
                Surface(
                    color = accentColor.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = payload?.urgencyBadge.orEmpty(),
                        color = accentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = payload?.actionLabel ?: "Chờ tín hiệu Google Maps",
                color = accentColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = payload?.streetLabel ?: "Mở Google Maps dẫn đường để đồng bộ sang Band 6",
                color = TextPrimary.copy(alpha = 0.88f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { (payload?.progressPercent ?: 0) / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = accentColor,
                trackColor = Color(0x3394A3B8)
            )
            if (payload != null && payload.etaLabel.isNotBlank()) {
                Text(text = payload.etaLabel, color = TextMuted, fontSize = 11.5.sp)
            }
        }
    }
}

@Composable
private fun KpiCard(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderSubtle),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = label, color = TextMuted, fontSize = 11.sp)
            Text(text = value, color = valueColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    desc: String,
    granted: Boolean,
    required: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (required && !granted) AccentDanger.copy(alpha = 0.1f) else SurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            if (required && !granted) AccentDanger.copy(alpha = 0.55f) else BorderSubtle
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (granted) AccentGreen else if (required) AccentDanger else AccentWarning,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(text = desc, color = TextMuted, fontSize = 11.5.sp)
            }
            Text(
                text = if (granted) "Đã cấp" else "Cấp quyền",
                color = if (granted) AccentGreen else MaterialTheme.colorScheme.secondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

fun maneuverIcon(maneuver: ManeuverType): ImageVector = when (maneuver) {
    ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> Icons.Rounded.TurnLeft
    ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> Icons.Rounded.TurnRight
    ManeuverType.STRAIGHT -> Icons.Rounded.ArrowUpward
    ManeuverType.ROUNDABOUT -> Icons.Rounded.RoundaboutRight
    ManeuverType.U_TURN -> Icons.Rounded.UTurnLeft
    ManeuverType.OFF_ROUTE -> Icons.Rounded.Warning
    ManeuverType.ARRIVE -> Icons.Rounded.Flag
    else -> Icons.Rounded.Navigation
}
