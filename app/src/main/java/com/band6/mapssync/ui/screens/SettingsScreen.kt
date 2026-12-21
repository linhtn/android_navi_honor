package com.band6.mapssync.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.band6.mapssync.data.SettingsRepository
import com.band6.mapssync.domain.AlertPacing
import com.band6.mapssync.domain.BridgeSettings
import com.band6.mapssync.domain.CompanionApp
import com.band6.mapssync.domain.DisplayStyle
import com.band6.mapssync.domain.ThresholdItem
import com.band6.mapssync.ui.theme.AccentDanger
import com.band6.mapssync.ui.theme.AccentInfo
import com.band6.mapssync.ui.theme.BorderSubtle
import com.band6.mapssync.ui.theme.SurfaceDark
import com.band6.mapssync.ui.theme.TextMuted
import com.band6.mapssync.ui.theme.TextPrimary
import com.band6.mapssync.util.PermissionHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    context: Context,
    settings: BridgeSettings,
    onShowMessage: (String) -> Unit
) {
    var newThresholdText by remember { mutableStateOf("") }
    var thresholdError by remember { mutableStateOf<String?>(null) }
    var cooldownText by remember(settings.minCooldownSeconds) { mutableStateOf(settings.minCooldownSeconds.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Cài đặt HONOR Band 6",
            color = TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        // Thresholds
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Tần suất báo lên HONOR Band 6", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlertPacing.entries.forEach { pacing ->
                        FilterChip(
                            selected = settings.alertPacing == pacing,
                            onClick = { SettingsRepository.updateSettings { it.copy(alertPacing = pacing) } },
                            label = { Text(pacing.label) }
                        )
                    }
                }
                Text(settings.alertPacing.subtitle, color = TextMuted, fontSize = 11.5.sp)
                if (settings.alertPacing == AlertPacing.CUSTOM) {
                Text("Mốc khoảng cách báo rẽ tùy chỉnh", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    settings.thresholds.sortedByDescending { it.meters }.forEach { item ->
                        FilterChip(
                            selected = item.enabled,
                            onClick = {
                                SettingsRepository.updateSettings { prev ->
                                    prev.copy(
                                        thresholds = prev.thresholds.map {
                                            if (it.meters == item.meters) it.copy(enabled = !it.enabled) else it
                                        }
                                    )
                                }
                            },
                            label = { Text("${item.meters}m") },
                            trailingIcon = if (settings.thresholds.size > 1) {
                                {
                                    IconButton(onClick = {
                                        SettingsRepository.updateSettings { prev ->
                                            prev.copy(thresholds = prev.thresholds.filter { it.meters != item.meters })
                                        }
                                    }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Xóa mốc ${item.meters}m")
                                    }
                                }
                            } else null
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newThresholdText,
                        onValueChange = { newThresholdText = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("10 - 2000m (vd: 35)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Button(onClick = {
                        val value = newThresholdText.trim().toIntOrNull()
                        when {
                            value == null || value !in 10..2000 ->
                                thresholdError = "Nhập số nguyên từ 10 đến 2000m."
                            settings.thresholds.any { it.meters == value } ->
                                thresholdError = "Mốc ${value}m đã tồn tại."
                            else -> {
                                thresholdError = null
                                SettingsRepository.updateSettings { prev ->
                                    prev.copy(thresholds = prev.thresholds + ThresholdItem(value, true))
                                }
                                newThresholdText = ""
                                onShowMessage("Đã thêm mốc ${value}m")
                            }
                        }
                    }) { Text("Thêm") }
                }
                thresholdError?.let { Text(it, color = AccentDanger, fontSize = 12.sp) }
                }
            }
        }

        // Format & Options
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Định dạng hiển thị", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DisplayStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.displayStyle == style,
                            onClick = { SettingsRepository.updateSettings { it.copy(displayStyle = style) } },
                            label = { Text(style.label) }
                        )
                    }
                }
                ToggleRow(
                    title = "Tự động bỏ dấu tiếng Việt",
                    subtitle = "Bật nếu HONOR Band 6 bản nội địa bị lỗi ô vuông □",
                    checked = settings.stripDiacritics,
                    onCheckedChange = { checked ->
                        SettingsRepository.updateSettings { it.copy(stripDiacritics = checked) }
                    }
                )
                ToggleRow(
                    title = "Tự xóa tin trên điện thoại (8s)",
                    subtitle = "Giữ gọn thanh trạng thái, vẫn đủ thời gian đẩy sang Band 6",
                    checked = settings.autoDismissPhoneNotification,
                    onCheckedChange = { checked ->
                        SettingsRepository.updateSettings { it.copy(autoDismissPhoneNotification = checked) }
                    }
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
                        label = { Text("Cooldown chống spam (1–30s)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Button(onClick = {
                        val sec = cooldownText.trim().toIntOrNull()
                        if (sec == null || sec !in 1..30) {
                            onShowMessage("Cooldown phải từ 1 đến 30 giây.")
                        } else {
                            SettingsRepository.updateSettings { it.copy(minCooldownSeconds = sec) }
                            onShowMessage("Đã lưu cooldown: ${sec}s")
                        }
                    }) { Text("Lưu") }
                }

                Text("Ứng dụng trung gian", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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

        // Health App Setup Guide
        Card(
            colors = CardDefaults.cardColors(containerColor = AccentInfo.copy(alpha = 0.08f)),
            border = BorderStroke(1.dp, AccentInfo.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Thiết lập trong ${settings.companionApp.displayName}",
                    color = AccentInfo,
                    fontWeight = FontWeight.Bold
                )
                Text("1. Thiết bị → HONOR Band 6 → Thông báo.", color = TextPrimary, fontSize = 12.5.sp)
                Text("2. BẬT nhận thông báo cho Band6 Maps Sync.", color = TextPrimary, fontSize = 12.5.sp)
                Text("3. TẮT thông báo Google Maps gốc để tránh rung trùng.", color = TextPrimary, fontSize = 12.5.sp)
                Text("4. Android 15/16: tắt Live Updates của Google Maps.", color = TextPrimary, fontSize = 12.5.sp)
                OutlinedButton(
                    onClick = { PermissionHelper.openGoogleMapsNotificationSettings(context) },
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Text("Mở Cài đặt thông báo Google Maps")
                }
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
            Text(text = title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = TextMuted, fontSize = 11.5.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
