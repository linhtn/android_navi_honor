package com.band6.gnav.ui.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.band6.gnav.data.SettingsRepository
import com.band6.gnav.domain.AlertPacing
import com.band6.gnav.domain.CompanionApp
import com.band6.gnav.domain.DisplayStyle
import com.band6.gnav.domain.GNavSettings
import com.band6.gnav.domain.MapTheme
import com.band6.gnav.domain.MotorbikeRouteStyle
import com.band6.gnav.domain.TravelMode
import com.band6.gnav.ui.theme.AccentDanger
import com.band6.gnav.ui.theme.AccentEmerald
import com.band6.gnav.ui.theme.BorderSubtle
import com.band6.gnav.ui.theme.SurfaceDark
import com.band6.gnav.ui.theme.TextMuted
import com.band6.gnav.ui.theme.TextPrimary
import com.band6.gnav.util.PermissionHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    context: Context,
    settings: GNavSettings,
    locationGranted: Boolean,
    postNotifGranted: Boolean,
    batteryIgnored: Boolean,
    onRequestLocation: () -> Unit,
    onRequestPostNotif: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var cooldownText by remember(settings.cooldownSeconds) {
        mutableStateOf(settings.cooldownSeconds.toString())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Cài đặt Band6 GNav",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        // Permissions status card
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Quyền hệ thống (Không cần Đọc thông báo)", color = TextPrimary, fontWeight = FontWeight.Bold)
                PermissionRow(
                    title = "Vị trí GPS chính xác",
                    granted = locationGranted,
                    actionLabel = "Cấp quyền",
                    onClick = onRequestLocation
                )
                PermissionRow(
                    title = "Thông báo đẩy sang Band 6",
                    granted = postNotifGranted,
                    actionLabel = "Cấp quyền",
                    onClick = onRequestPostNotif
                )
                PermissionRow(
                    title = "Chạy nền không giới hạn pin",
                    granted = batteryIgnored,
                    actionLabel = "Mở",
                    onClick = { PermissionHelper.openBatteryOptimizationSettings(context) }
                )
            }
        }

        // Map & driving settings
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Bản đồ & dẫn đường", color = TextPrimary, fontWeight = FontWeight.Bold)
                Text("Giao diện bản đồ", color = TextMuted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MapTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = settings.mapTheme == theme,
                            onClick = { SettingsRepository.updateSettings { it.copy(mapTheme = theme) } },
                            label = { Text(theme.label) }
                        )
                    }
                }
                Text("Phương tiện mặc định", color = TextMuted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TravelMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.travelMode == mode,
                            onClick = { SettingsRepository.updateSettings { it.copy(travelMode = mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }
                if (settings.travelMode == TravelMode.MOTORBIKE) {
                    Text("Kiểu chọn đường xe máy", color = TextMuted, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MotorbikeRouteStyle.entries.forEach { style ->
                            FilterChip(
                                selected = settings.motorbikeRouteStyle == style,
                                onClick = { SettingsRepository.updateSettings { it.copy(motorbikeRouteStyle = style) } },
                                label = { Text(style.label) }
                            )
                        }
                    }
                    Text(
                        text = settings.motorbikeRouteStyle.subtitle,
                        color = TextMuted,
                        fontSize = 11.5.sp
                    )
                }
                ToggleRow(
                    title = "Giữ sáng màn hình khi dẫn đường",
                    subtitle = "Tiện khi gắn điện thoại trên ghi-đông",
                    checked = settings.keepScreenOn,
                    onCheckedChange = { v -> SettingsRepository.updateSettings { it.copy(keepScreenOn = v) } }
                )
                ToggleRow(
                    title = "Xoay bản đồ theo hướng xe (Heading-up)",
                    subtitle = "Hướng đi luôn quay lên trên màn hình",
                    checked = settings.headingUp,
                    onCheckedChange = { v -> SettingsRepository.updateSettings { it.copy(headingUp = v) } }
                )
            }
        }

        // HONOR Band 6 formatting & pacing
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Hiển thị trên HONOR Band 6", color = TextPrimary, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DisplayStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.displayStyle == style,
                            onClick = { SettingsRepository.updateSettings { it.copy(displayStyle = style) } },
                            label = { Text(style.label) }
                        )
                    }
                }
                Text("Tần suất báo lên Band 6", color = TextMuted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlertPacing.entries.forEach { pacing ->
                        FilterChip(
                            selected = settings.alertPacing == pacing,
                            onClick = { SettingsRepository.updateSettings { it.copy(alertPacing = pacing) } },
                            label = { Text(pacing.label) }
                        )
                    }
                }
                Text(
                    text = settings.alertPacing.subtitle,
                    color = TextMuted,
                    fontSize = 11.5.sp
                )
                ToggleRow(
                    title = "Tự động bỏ dấu tiếng Việt",
                    subtitle = "Bật nếu đồng hồ bản nội địa lỗi font ô vuông □",
                    checked = settings.stripDiacritics,
                    onCheckedChange = { v -> SettingsRepository.updateSettings { it.copy(stripDiacritics = v) } }
                )
                ToggleRow(
                    title = "Tự xóa thông báo trên điện thoại (8s)",
                    subtitle = "Giữ thanh thông báo gọn gàng, vẫn kịp đẩy sang vòng",
                    checked = settings.autoDismissOnPhone,
                    onCheckedChange = { v -> SettingsRepository.updateSettings { it.copy(autoDismissOnPhone = v) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = cooldownText,
                        onValueChange = { cooldownText = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("Nhịp nghỉ tối thiểu (2–20s)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Button(onClick = {
                        val sec = cooldownText.trim().toIntOrNull()
                        if (sec == null || sec !in 2..20) {
                            onShowMessage("Nhập từ 2 đến 20 giây.")
                        } else {
                            SettingsRepository.updateSettings { it.copy(cooldownSeconds = sec) }
                            onShowMessage("Đã lưu nhịp nghỉ: ${sec}s")
                        }
                    }) { Text("Lưu") }
                }
                Text("Ứng dụng đồng hành", color = TextMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompanionApp.entries.forEach { app ->
                        FilterChip(
                            selected = settings.companionApp == app,
                            onClick = { SettingsRepository.updateSettings { it.copy(companionApp = app) } },
                            label = { Text(app.displayName) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(
                text = if (granted) "Đã sẵn sàng" else "Chưa bật",
                color = if (granted) AccentEmerald else AccentDanger,
                fontSize = 11.5.sp
            )
        }
        if (!granted) {
            OutlinedButton(onClick = onClick) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextMuted, fontSize = 11.5.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
