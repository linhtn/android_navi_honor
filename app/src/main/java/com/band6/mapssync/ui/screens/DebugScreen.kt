package com.band6.mapssync.ui.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.band6.mapssync.data.BridgeRuntimeState
import com.band6.mapssync.data.BridgeStateHolder
import com.band6.mapssync.domain.RawMapNotification
import com.band6.mapssync.ui.theme.BorderSubtle
import com.band6.mapssync.ui.theme.SurfaceDark
import com.band6.mapssync.ui.theme.TextMuted
import com.band6.mapssync.ui.theme.TextPrimary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebugScreen(
    context: Context,
    runtimeState: BridgeRuntimeState,
    onShowMessage: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Debug & Test trực tiếp lên Band 6",
            color = TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bắn mẫu chỉ dẫn giả lập", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = {
                        sendManual(context, "150 m", "Rẽ phải vào Đ. Nguyễn Trãi", "8 phút · 2,4 km")
                        onShowMessage("Đã gửi: Rẽ phải 150m")
                    }) { Text("Rẽ phải 150m") }

                    Button(onClick = {
                        sendManual(context, "30 m", "Rẽ trái vào Đ. Cách Mạng T8", "4 phút · 1,1 km")
                        onShowMessage("Đã gửi: Rẽ gấp 30m")
                    }) { Text("Rẽ gấp 30m") }

                    OutlinedButton(onClick = {
                        sendManual(context, "100 m", "Tại vòng xuyến, đi theo lối ra thứ 2", "3 phút · 800 m")
                        onShowMessage("Đã gửi: Vòng xuyến L2")
                    }) { Text("Vòng xuyến L2") }

                    OutlinedButton(onClick = {
                        sendManual(context, "Đang tìm đường mới", "Bạn đã đi chệch lộ trình", "Lệch 80m")
                        onShowMessage("Đã gửi: Lệch tuyến")
                    }) { Text("Lệch tuyến") }

                    OutlinedButton(onClick = {
                        sendManual(context, "Đã đến điểm đến", "Chợ Bến Thành", "Hoàn tất")
                        onShowMessage("Đã gửi: Đã đến nơi")
                    }) { Text("Đã đến nơi") }

                    OutlinedButton(onClick = {
                        BridgeStateHolder.scheduleDelayedTest(context, delayMs = 5000L)
                        onShowMessage("Hãy KHÓA MÀN HÌNH ngay! Sẽ bắn sau 5 giây...")
                    }) { Text("Test sau 5s (Khóa máy)") }

                    OutlinedButton(onClick = {
                        BridgeStateHolder.scheduleArrowSampleTest(context, delayMs = 5000L)
                        onShowMessage("Hãy KHÓA MÀN HÌNH ngay! Test bộ mũi tên sau 5s...")
                    }) { Text("Test bộ mũi tên (5s)") }

                    OutlinedButton(onClick = {
                        BridgeStateHolder.processIncomingNotification(
                            context = context,
                            raw = RawMapNotification("200 m", "Rẽ phải vào Đ. Nguyễn Trãi", "8 phút"),
                            bypassCooldown = true
                        )
                        BridgeStateHolder.processIncomingNotification(
                            context = context,
                            raw = RawMapNotification("185 m", "Rẽ phải vào Đ. Nguyễn Trãi", "8 phút"),
                            bypassCooldown = false
                        )
                        onShowMessage("Đã test spam 200m → 185m (xem tab Nhật ký)")
                    }) { Text("Test spam 200→185m") }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Raw Google Maps Notification gần nhất", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                val raw = runtimeState.lastRawNotification
                if (raw == null) {
                    Text(
                        text = "Chưa nhận được gói tin nào.",
                        color = TextMuted,
                        fontSize = 12.5.sp
                    )
                } else {
                    Text(
                        text = buildString {
                            appendLine("EXTRA_TITLE   : ${raw.title}")
                            appendLine("EXTRA_TEXT    : ${raw.text}")
                            appendLine("EXTRA_SUB_TEXT: ${raw.subText}")
                            appendLine("EXTRA_BIG_TEXT: ${raw.bigText}")
                            append("FLAG_ONGOING  : ${raw.ongoing}")
                        },
                        color = TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp
                    )
                }
            }
        }
    }
}

private fun sendManual(context: Context, title: String, text: String, subText: String) {
    BridgeStateHolder.processIncomingNotification(
        context = context,
        raw = RawMapNotification(
            title = title,
            text = text,
            subText = subText,
            ongoing = false
        ),
        sourceOverride = "MANUAL_TEST",
        bypassCooldown = true
    )
}
