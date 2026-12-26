package com.band6.gnav.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.band6.gnav.data.NavSessionState
import com.band6.gnav.domain.Band6Payload
import com.band6.gnav.domain.GNavSettings
import com.band6.gnav.domain.UrgencyLevel
import com.band6.gnav.ui.theme.AccentCyan
import com.band6.gnav.ui.theme.AccentDanger
import com.band6.gnav.ui.theme.AccentEmerald
import com.band6.gnav.ui.theme.AccentWarning
import com.band6.gnav.ui.theme.BgDark
import com.band6.gnav.ui.theme.BorderSubtle
import com.band6.gnav.ui.theme.SurfaceDark
import com.band6.gnav.ui.theme.SurfaceElevated
import com.band6.gnav.ui.theme.TextMuted
import com.band6.gnav.ui.theme.TextPrimary

@Composable
fun WatchScreen(
    session: NavSessionState,
    settings: GNavSettings,
    onScheduleTest: () -> Unit,
    onCopyLogs: () -> Unit,
    onClearLogs: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "HONOR Band 6",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Đã đẩy ${session.pushedCount} lần chỉ dẫn trong phiên này",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
            Icon(
                imageVector = Icons.Rounded.Watch,
                contentDescription = null,
                tint = AccentEmerald,
                modifier = Modifier.size(28.dp)
            )
        }

        // Realistic compact Band 6 bezel preview
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Band6ScreenPreview(payload = session.lastBandPayload)
        }

        Button(
            onClick = onScheduleTest,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald, contentColor = Color(0xFF022C22)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Test đẩy Band 6 sau 5 giây (khóa màn hình)", fontWeight = FontWeight.Bold)
        }

        // 3-step setup card
        Card(
            colors = CardDefaults.cardColors(containerColor = AccentCyan.copy(alpha = 0.08f)),
            border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Kết nối nhanh với ${settings.companionApp.displayName}",
                    color = AccentCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                StepRow("1. Mở ${settings.companionApp.displayName} → Thiết bị → HONOR Band 6 → Thông báo.")
                StepRow("2. BẬT nhận thông báo cho Band6 GNav.")
                StepRow("3. Không cần cấp quyền Đọc thông báo → cài APK không bị Play Protect chặn!")
            }
        }

        // Dispatch logs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Lịch sử đẩy lên vòng (${session.logs.size})",
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            if (session.logs.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCopyLogs) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy log")
                    }
                    OutlinedButton(onClick = onClearLogs) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Xóa")
                    }
                }
            }
        }

        if (session.logs.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Chưa có lượt đẩy nào. Hãy bấm nút Test ở trên hoặc chọn điểm đến ở tab Bản đồ.",
                    color = TextMuted,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            session.logs.forEach { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = BorderStroke(1.dp, BorderSubtle),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.title,
                                color = if (entry.pushed) AccentEmerald else AccentDanger,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                            Text(
                                text = entry.timestampText,
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = entry.body,
                            color = TextPrimary,
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = entry.reason,
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepRow(text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = AccentCyan,
            modifier = Modifier.padding(top = 2.dp).size(14.dp)
        )
        Text(text = text, color = TextPrimary, fontSize = 12.5.sp)
    }
}

@Composable
fun Band6ScreenPreview(payload: Band6Payload?) {
    val accent = when (payload?.urgency) {
        UrgencyLevel.DANGER -> AccentDanger
        UrgencyLevel.URGENT -> AccentWarning
        UrgencyLevel.INFO -> AccentCyan
        else -> AccentEmerald
    }

    Box(
        modifier = Modifier
            .width(178.dp)
            .height(296.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(Color(0xFF000000))
            .border(3.dp, Color(0xFF334155), RoundedCornerShape(30.dp))
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0EA5E9)),
                contentAlignment = Alignment.Center
            ) {
                Text("💬", fontSize = 16.sp)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = payload?.title ?: "120m PHẢI",
                    color = accent,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = payload?.body ?: "CHUẨN BỊ →→\nRẼ PHẢI\nĐ. Nguyễn Trãi\nCòn 8p",
                    color = Color.White,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(SurfaceElevated)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (payload != null) "${payload.title.length}/10 kt" else "MẪU HIỂN THỊ",
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
        }
    }
}
