package com.band6.mapssync.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.band6.mapssync.domain.DispatchLogEntry
import com.band6.mapssync.domain.ThrottleAction
import com.band6.mapssync.ui.theme.AccentDanger
import com.band6.mapssync.ui.theme.AccentGreen
import com.band6.mapssync.ui.theme.AccentWarning
import com.band6.mapssync.ui.theme.BorderSubtle
import com.band6.mapssync.ui.theme.SurfaceDark
import com.band6.mapssync.ui.theme.TextMuted
import com.band6.mapssync.ui.theme.TextPrimary

private enum class LogFilter(val label: String, val match: ThrottleAction?) {
    ALL("Tất cả", null),
    ALLOW("Đã đẩy", ThrottleAction.ALLOW),
    FILTERED("Đã lọc spam", ThrottleAction.FILTERED),
    BLOCKED("Bị chặn", ThrottleAction.BLOCKED)
}

@Composable
fun LogsScreen(
    logs: List<DispatchLogEntry>,
    onClearLogs: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(LogFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(logs, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        logs.filter { entry ->
            val matchStatus = selectedFilter.match == null || entry.action == selectedFilter.match
            val matchQuery = q.isEmpty() ||
                "${entry.bandTitle} ${entry.bandBody} ${entry.reason}".lowercase().contains(q)
            matchStatus && matchQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Nhật ký đồng bộ (${filtered.size}/${logs.size})",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            if (logs.isNotEmpty()) {
                TextButton(onClick = onClearLogs) {
                    Text("Xóa hết", color = AccentDanger)
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Tìm theo tên đường, lý do...") },
            singleLine = true
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LogFilter.entries) { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter.label) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (logs.isEmpty()) {
                        "Chưa có nhật ký nào. Bật đồng bộ hoặc bấm gửi tin test!"
                    } else {
                        "Không có bản ghi nào khớp với bộ lọc."
                    },
                    color = TextMuted,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { entry ->
                    val statusColor = when (entry.action) {
                        ThrottleAction.ALLOW -> AccentGreen
                        ThrottleAction.FILTERED -> AccentWarning
                        ThrottleAction.BLOCKED -> AccentDanger
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        border = BorderStroke(1.dp, BorderSubtle),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = statusColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = entry.action.name,
                                        color = statusColor,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "${entry.timestampText} · ${entry.source}",
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                text = "${entry.bandTitle} — ${entry.bandBody}",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(text = entry.reason, color = TextMuted, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }
}
