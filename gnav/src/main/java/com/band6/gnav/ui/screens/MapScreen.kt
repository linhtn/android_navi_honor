package com.band6.gnav.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.band6.gnav.data.NavMode
import com.band6.gnav.data.NavSessionState
import com.band6.gnav.data.NavigationSessionManager
import com.band6.gnav.data.SettingsRepository
import com.band6.gnav.domain.Band6Formatter
import com.band6.gnav.domain.GNavSettings
import com.band6.gnav.domain.ManeuverType
import com.band6.gnav.domain.MapTheme
import com.band6.gnav.domain.PlaceResult
import com.band6.gnav.domain.TravelMode
import com.band6.gnav.domain.UrgencyLevel
import com.band6.gnav.service.Band6AlertEmitter
import com.band6.gnav.ui.components.SimpleOsmMapView
import com.band6.gnav.ui.theme.AccentCyan
import com.band6.gnav.ui.theme.AccentDanger
import com.band6.gnav.ui.theme.AccentEmerald
import com.band6.gnav.ui.theme.AccentWarning
import com.band6.gnav.ui.theme.BorderSubtle
import com.band6.gnav.ui.theme.SurfaceDark
import com.band6.gnav.ui.theme.SurfaceElevated
import com.band6.gnav.ui.theme.TextMuted
import com.band6.gnav.ui.theme.TextPrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun MapScreen(
    session: NavSessionState,
    settings: GNavSettings,
    recentPlaces: List<PlaceResult>,
    locationGranted: Boolean,
    postNotifGranted: Boolean,
    batteryIgnored: Boolean,
    onRequestLocation: () -> Unit,
    onRequestPostNotif: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var recenterSignal by remember { mutableIntStateOf(0) }
    var showBandPreview by remember { mutableStateOf(true) }

    val isNavigating = session.navMode == NavMode.NAVIGATING_GPS ||
        session.navMode == NavMode.NAVIGATING_DEMO ||
        session.navMode == NavMode.ARRIVED

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed simple OpenStreetMap / CartoDB map
        SimpleOsmMapView(
            modifier = Modifier.fillMaxSize(),
            mapTheme = settings.mapTheme,
            userLocation = session.userLocation,
            userBearing = session.userBearing,
            destination = session.destination?.location,
            routes = session.candidateRoutes,
            selectedRouteIndex = session.selectedRouteIndex,
            navMode = session.navMode,
            headingUp = settings.headingUp,
            recenterSignal = recenterSignal,
            onMapLongPress = { latLng ->
                if (!isNavigating) {
                    NavigationSessionManager.handleMapLongPress(context, latLng)
                }
            },
            onRouteSelected = { idx ->
                NavigationSessionManager.selectRouteIndex(idx)
            }
        )

        // TOP OVERLAY: Search bar (IDLE/PREVIEW) OR Turn Banner (NAVIGATING)
        if (!isNavigating) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchBarCard(
                    query = session.searchQuery,
                    isSearching = session.isSearching || session.isResolvingLink,
                    onQueryChange = { NavigationSessionManager.updateSearchQuery(it) },
                    onSubmit = { q ->
                        if (q.contains("http", ignoreCase = true) || q.contains("geo:", ignoreCase = true) || q.contains(",")) {
                            NavigationSessionManager.handleSharedGoogleMapsText(context, q)
                        } else {
                            NavigationSessionManager.searchPlaces(q)
                        }
                    },
                    onClear = {
                        NavigationSessionManager.updateSearchQuery("")
                        NavigationSessionManager.clearSearchResults()
                    }
                )

                // Permission warning chips
                if (!locationGranted || !postNotifGranted || !batteryIgnored) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!locationGranted) {
                            PermissionChip("Cấp quyền GPS", AccentWarning, onRequestLocation)
                        }
                        if (!postNotifGranted) {
                            PermissionChip("Cấp quyền thông báo Band 6", AccentCyan, onRequestPostNotif)
                        }
                        if (!batteryIgnored) {
                            PermissionChip("Cho chạy tắt màn hình (Pin)", AccentEmerald, onOpenBatterySettings)
                        }
                    }
                }

                // Status / error banners
                session.errorMessage?.let { msg ->
                    InfoBanner(text = msg, color = AccentDanger)
                }
                session.statusMessage?.let { msg ->
                    InfoBanner(text = msg, color = AccentCyan)
                }

                // Search results dropdown
                if (session.searchResults.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(alpha = 0.96f)),
                        border = BorderStroke(1.dp, BorderSubtle),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            session.searchResults.forEachIndexed { index, place ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { NavigationSessionManager.selectDestination(context, place) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = AccentEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = place.name,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (place.subtitle.isNotBlank()) {
                                            Text(
                                                text = place.subtitle,
                                                color = TextMuted,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (index < session.searchResults.lastIndex) {
                                    HorizontalDivider(color = BorderSubtle)
                                }
                            }
                        }
                    }
                } else if (session.navMode == NavMode.IDLE && recentPlaces.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        recentPlaces.take(5).forEach { place ->
                            FilterChip(
                                selected = false,
                                onClick = { NavigationSessionManager.selectDestination(context, place) },
                                label = { Text(place.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            }
        } else {
            // Active Navigation Turn Banner
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TurnBannerCard(session = session)

                if (showBandPreview && session.lastBandPayload != null) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.End)
                            .clickable { showBandPreview = false }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Watch, contentDescription = null, tint = AccentEmerald, modifier = Modifier.size(16.dp))
                            Column {
                                Text(
                                    text = session.lastBandPayload.title,
                                    color = AccentEmerald,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                )
                                Text(
                                    text = session.lastBandPayload.body.replace("\n", " · "),
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (session.navMode == NavMode.NAVIGATING_DEMO) {
                    InfoBanner(text = "Chế độ chạy thử (Demo) — đang gửi hướng dẫn thật sang HONOR Band 6", color = AccentCyan)
                }
            }
        }

        // Right-side map utility FABs
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SmallFloatingActionButton(
                onClick = {
                    val next = if (settings.mapTheme == MapTheme.DARK_MINIMAL) MapTheme.LIGHT_VOYAGER else MapTheme.DARK_MINIMAL
                    SettingsRepository.updateSettings { it.copy(mapTheme = next) }
                },
                containerColor = SurfaceDark,
                contentColor = TextPrimary
            ) {
                Icon(Icons.Rounded.Layers, contentDescription = "Đổi nền bản đồ")
            }
            if (isNavigating) {
                SmallFloatingActionButton(
                    onClick = { SettingsRepository.updateSettings { it.copy(headingUp = !it.headingUp) } },
                    containerColor = if (settings.headingUp) AccentEmerald else SurfaceDark,
                    contentColor = if (settings.headingUp) Color(0xFF022C22) else TextPrimary
                ) {
                    Icon(Icons.Rounded.Explore, contentDescription = "Xoay theo hướng xe")
                }
                SmallFloatingActionButton(
                    onClick = { showBandPreview = !showBandPreview },
                    containerColor = SurfaceDark,
                    contentColor = AccentEmerald
                ) {
                    Icon(Icons.Rounded.Watch, contentDescription = "Ẩn/hiện xem trước Band 6")
                }
            }
            FloatingActionButton(
                onClick = { recenterSignal++ },
                containerColor = SurfaceDark,
                contentColor = AccentCyan,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = "Về vị trí hiện tại")
            }
        }

        // BOTTOM OVERLAY: Preview sheet OR Active Nav footer
        when {
            session.navMode == NavMode.PREVIEW -> {
                RoutePreviewSheet(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(12.dp),
                    session = session,
                    travelMode = settings.travelMode,
                    motorbikeStyleLabel = settings.motorbikeRouteStyle.label,
                    onModeSelected = { NavigationSessionManager.changeTravelMode(context, it) },
                    onRouteSelected = { NavigationSessionManager.selectRouteIndex(it) },
                    onStartReal = {
                        if (!NavigationSessionManager.startRealNavigation(context)) {
                            onRequestLocation()
                        } else {
                            onShowMessage("Đang dẫn đường GPS → HONOR Band 6")
                        }
                    },
                    onStartDemo = { NavigationSessionManager.startDemoSimulation(context) },
                    onCancel = { NavigationSessionManager.cancelPreview() }
                )
            }

            isNavigating -> {
                ActiveNavBottomBar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(12.dp),
                    session = session,
                    onStop = { NavigationSessionManager.stopNavigation(context) }
                )
            }

            else -> {
                // Subtle hint chip at bottom in IDLE mode
                Surface(
                    color = SurfaceDark.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                ) {
                    Text(
                        text = "Nhấn giữ bản đồ để chọn điểm đến · Hoặc Share từ Google Maps",
                        color = TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchBarCard(
    query: String,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onClear: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(alpha = 0.96f)),
        border = BorderStroke(1.dp, BorderSubtle),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Tìm địa điểm hoặc dán link Google Maps...", color = TextMuted, fontSize = 13.sp) },
            singleLine = true,
            leadingIcon = {
                if (isSearching) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentEmerald)
                } else {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = AccentEmerald)
                }
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Rounded.Close, contentDescription = "Xóa", tint = TextMuted)
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit(query) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                cursorColor = AccentEmerald
            )
        )
    }
}

@Composable
private fun TurnBannerCard(session: NavSessionState) {
    val progress = session.activeProgress
    val targetStep = if (progress?.arrived == true || progress?.nextStep == null) {
        progress?.currentStep
    } else {
        progress.nextStep
    }
    val maneuver = when {
        progress?.arrived == true -> ManeuverType.ARRIVE
        progress?.offRoute == true -> ManeuverType.OFF_ROUTE
        else -> targetStep?.maneuver ?: ManeuverType.START
    }
    val distMeters = progress?.distanceToNextManeuverMeters ?: 0
    val bannerColor = when {
        progress?.offRoute == true -> Color(0xFFB91C1C)
        progress?.arrived == true -> Color(0xFF047857)
        distMeters <= 50 && maneuver != ManeuverType.STRAIGHT -> Color(0xFFB45309)
        else -> Color(0xFF065F46)
    }

    val stageBadge = when {
        progress?.arrived == true -> "ĐÃ ĐẾN"
        progress?.offRoute == true -> "SAI ĐƯỜNG"
        distMeters <= 50 && maneuver != ManeuverType.STRAIGHT && maneuver != ManeuverType.START -> "RẼ NGAY!"
        distMeters <= 250 && maneuver != ManeuverType.STRAIGHT && maneuver != ManeuverType.START -> "CHUẨN BỊ"
        else -> ""
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = bannerColor),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = Band6AlertEmitter.turnIconFor(maneuver)),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (progress?.arrived == true) {
                            "Đã đến nơi"
                        } else {
                            Band6Formatter.formatDistance(distMeters, maneuver).ifEmpty { "—" }
                        },
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (stageBadge.isNotEmpty()) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = stageBadge,
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${Band6Formatter.maneuverLabel(maneuver, targetStep?.roundaboutExit)} · ${targetStep?.streetName ?: session.destination?.name.orEmpty()}",
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RoutePreviewSheet(
    modifier: Modifier = Modifier,
    session: NavSessionState,
    travelMode: TravelMode,
    motorbikeStyleLabel: String,
    onModeSelected: (TravelMode) -> Unit,
    onRouteSelected: (Int) -> Unit,
    onStartReal: () -> Unit,
    onStartDemo: () -> Unit,
    onCancel: () -> Unit
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(alpha = 0.97f)),
        border = BorderStroke(1.dp, BorderSubtle),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Flag, contentDescription = null, tint = AccentDanger, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = session.destination?.name ?: "Điểm đến",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        session.destination?.subtitle?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = TextMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                IconButton(onClick = onCancel) {
                    Icon(Icons.Rounded.Close, contentDescription = "Đóng", tint = TextMuted)
                }
            }

            // Travel mode chips
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TravelMode.entries.forEach { mode ->
                    FilterChip(
                        selected = travelMode == mode,
                        onClick = { onModeSelected(mode) },
                        label = { Text(mode.label, fontSize = 12.sp) }
                    )
                }
            }

            if (travelMode == TravelMode.MOTORBIKE) {
                Text(
                    text = "Xe máy · $motorbikeStyleLabel · tự tránh cao tốc",
                    color = AccentEmerald,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (session.isRouting) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentEmerald)
                    Spacer(Modifier.width(8.dp))
                    Text("Đang tính lộ trình (${travelMode.label})...", color = TextMuted, fontSize = 12.5.sp)
                }
            } else if (session.candidateRoutes.isNotEmpty()) {
                if (session.candidateRoutes.size > 1) {
                    Text(
                        text = "Có ${session.candidateRoutes.size} tuyến — chạm tuyến xanh trên bản đồ hoặc chọn bên dưới",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    session.candidateRoutes.forEachIndexed { idx, route ->
                        val km = String.format(Locale.US, "%.1f km", route.totalDistanceMeters / 1000.0)
                        val min = (route.totalDurationSeconds / 60.0).roundToInt().coerceAtLeast(1)
                        val selected = idx == session.selectedRouteIndex
                        Surface(
                            onClick = { onRouteSelected(idx) },
                            color = if (selected) AccentEmerald.copy(alpha = 0.16f) else SurfaceElevated,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) AccentEmerald else BorderSubtle
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Tuyến ${idx + 1} · $km · ${min}p",
                                    color = if (selected) AccentEmerald else TextPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "qua ${route.summary}",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onStartReal,
                        modifier = Modifier.weight(1.35f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald, contentColor = Color(0xFF022C22)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Bắt đầu đi", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onStartDemo,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Demo")
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveNavBottomBar(
    modifier: Modifier = Modifier,
    session: NavSessionState,
    onStop: () -> Unit
) {
    val progress = session.activeProgress
    val remMeters = progress?.totalRemainingMeters ?: session.selectedRoute?.totalDistanceMeters?.roundToInt() ?: 0
    val remSec = progress?.totalRemainingSeconds ?: session.selectedRoute?.totalDurationSeconds?.roundToInt() ?: 0
    val remMin = (remSec / 60.0).roundToInt().coerceAtLeast(if (progress?.arrived == true) 0 else 1)
    val etaClock = remember(remSec) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(System.currentTimeMillis() + remSec * 1000L))
    }

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(alpha = 0.96f)),
        border = BorderStroke(1.dp, BorderSubtle),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = if (progress?.arrived == true) "Hoàn tất" else "$remMin phút",
                    color = AccentEmerald,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${Band6Formatter.formatDistance(remMeters, ManeuverType.STRAIGHT)} · Đến lúc $etaClock",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = AccentDanger, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Dừng", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PermissionChip(label: String, color: Color, onClick: () -> Unit) {
    Surface(
        color = color.copy(alpha = 0.2f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.6f)),
        shape = CircleShape,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
            Text(label, color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun InfoBanner(text: String, color: Color) {
    Surface(
        color = SurfaceElevated.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            color = TextPrimary,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
