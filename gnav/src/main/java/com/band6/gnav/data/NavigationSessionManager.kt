package com.band6.gnav.data

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.band6.gnav.domain.ActiveNavProgress
import com.band6.gnav.domain.AlertLogEntry
import com.band6.gnav.domain.Band6Formatter
import com.band6.gnav.domain.Band6Payload
import com.band6.gnav.domain.GeoMath
import com.band6.gnav.domain.GpsNavigationEngine
import com.band6.gnav.domain.LatLng
import com.band6.gnav.domain.ManeuverType
import com.band6.gnav.domain.NavRoute
import com.band6.gnav.domain.PlaceResult
import com.band6.gnav.domain.TravelMode
import com.band6.gnav.domain.TurnAlertDispatcher
import com.band6.gnav.service.Band6AlertEmitter
import com.band6.gnav.service.NavigationForegroundService
import com.band6.gnav.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class NavMode {
    IDLE,
    PREVIEW,
    NAVIGATING_GPS,
    NAVIGATING_DEMO,
    ARRIVED
}

data class NavSessionState(
    val userLocation: LatLng? = null,
    val userBearing: Float = 0f,
    val gpsAccuracyMeters: Float? = null,
    val usingFallbackOrigin: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<PlaceResult> = emptyList(),
    val isSearching: Boolean = false,
    val isRouting: Boolean = false,
    val isResolvingLink: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val destination: PlaceResult? = null,
    val candidateRoutes: List<NavRoute> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val navMode: NavMode = NavMode.IDLE,
    val activeProgress: ActiveNavProgress? = null,
    val lastBandPayload: Band6Payload? = null,
    val pushedCount: Int = 0,
    val logs: List<AlertLogEntry> = emptyList()
) {
    val selectedRoute: NavRoute?
        get() = candidateRoutes.getOrNull(selectedRouteIndex) ?: candidateRoutes.firstOrNull()
}

object NavigationSessionManager {

    val DEFAULT_ORIGIN = LatLng(21.0285, 105.8542) // Hồ Gươm, Hà Nội (chỉ dùng khi chưa có GPS)
    private const val MAX_LOGS = 150
    private const val REROUTE_COOLDOWN_MS = 5_000L
    private const val DEMO_SPEED_MPS = 12.0 // ~43 km/h for quick indoor testing

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dispatcher = TurnAlertDispatcher()
    private val logSeq = AtomicLong(1L)
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())

    private var navEngine: GpsNavigationEngine? = null
    private var demoJob: Job? = null
    private var searchJob: Job? = null
    private var routeJob: Job? = null
    private var lastRerouteAtMs: Long = 0L

    private val _state = MutableStateFlow(NavSessionState())
    val state: StateFlow<NavSessionState> = _state.asStateFlow()

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query, errorMessage = null) }
    }

    fun searchPlaces(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob?.cancel()
        searchJob = scope.launch {
            _state.update { it.copy(isSearching = true, errorMessage = null) }
            val results = GeocodingClient.searchPlaces(trimmed, _state.value.userLocation)
            _state.update {
                it.copy(
                    searchResults = results,
                    isSearching = false,
                    errorMessage = if (results.isEmpty()) "Không tìm thấy địa điểm cho \"$trimmed\"" else null
                )
            }
        }
    }

    fun clearSearchResults() {
        _state.update { it.copy(searchResults = emptyList(), isSearching = false) }
    }

    fun clearMessages() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun onInitialLocation(loc: LatLng, bearing: Float = 0f, accuracy: Float? = null) {
        _state.update { prev ->
            if (prev.navMode == NavMode.NAVIGATING_DEMO) prev
            else prev.copy(userLocation = loc, userBearing = bearing, gpsAccuracyMeters = accuracy)
        }
    }

    fun handleSharedGoogleMapsText(context: Context, rawText: String, subject: String? = null) {
        val appContext = context.applicationContext
        SettingsRepository.init(appContext)
        routeJob?.cancel()
        scope.launch {
            _state.update {
                it.copy(
                    isResolvingLink = true,
                    errorMessage = null,
                    statusMessage = "Đang đọc địa điểm từ Google Maps..."
                )
            }
            val place = GoogleMapsLinkResolver.resolve(
                rawText = rawText,
                subject = subject,
                biasLocation = _state.value.userLocation
            )
            _state.update { it.copy(isResolvingLink = false) }
            if (place != null) {
                selectDestination(appContext, place)
            } else {
                _state.update {
                    it.copy(
                        statusMessage = null,
                        errorMessage = "Không trích được tọa độ từ liên kết Google Maps này."
                    )
                }
            }
        }
    }

    fun handleMapLongPress(context: Context, loc: LatLng) {
        val appContext = context.applicationContext
        scope.launch {
            _state.update { it.copy(statusMessage = "Đang lấy tên vị trí đã chọn...") }
            val name = GeocodingClient.reverseGeocode(loc)
            selectDestination(
                appContext,
                PlaceResult(name = name, subtitle = "Đã ghim trên bản đồ", location = loc)
            )
        }
    }

    fun selectDestination(context: Context, place: PlaceResult, modeOverride: TravelMode? = null) {
        val appContext = context.applicationContext
        SettingsRepository.init(appContext)
        SettingsRepository.addRecentPlace(place)
        stopDemoJob()

        val mode = modeOverride ?: SettingsRepository.settings.value.travelMode
        val realLoc = _state.value.userLocation
        val origin = realLoc ?: DEFAULT_ORIGIN
        val usingFallback = realLoc == null

        _state.update {
            it.copy(
                destination = place,
                searchQuery = place.name,
                searchResults = emptyList(),
                isRouting = true,
                errorMessage = null,
                statusMessage = if (usingFallback) "Đang tìm đường từ vị trí mặc định (Hà Nội) — bật GPS để xuất phát đúng vị trí bạn." else "Đang tính lộ trình...",
                usingFallbackOrigin = usingFallback,
                navMode = NavMode.PREVIEW
            )
        }

        routeJob?.cancel()
        routeJob = scope.launch {
            val heading = _state.value.userBearing.takeIf { it > 0f && !usingFallback }
            val motorbikeStyle = SettingsRepository.settings.value.motorbikeRouteStyle
            val res = OsrmRoutingClient.fetchRoutes(
                origin = origin,
                dest = place.location,
                mode = mode,
                originHeadingDegrees = heading,
                motorbikeStyle = motorbikeStyle,
                isReroute = false
            )
            res.onSuccess { routes ->
                _state.update {
                    it.copy(
                        isRouting = false,
                        candidateRoutes = routes,
                        selectedRouteIndex = 0,
                        statusMessage = if (usingFallback) "Chưa có GPS thực — đang dùng tâm Hà Nội để xem trước." else null,
                        errorMessage = null,
                        navMode = NavMode.PREVIEW
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isRouting = false,
                        errorMessage = "Không tìm được đường: ${err.message ?: "lỗi mạng"}",
                        statusMessage = null
                    )
                }
            }
        }
    }

    fun changeTravelMode(context: Context, mode: TravelMode) {
        SettingsRepository.updateSettings { it.copy(travelMode = mode) }
        val dest = _state.value.destination ?: return
        if (_state.value.navMode == NavMode.PREVIEW) {
            selectDestination(context, dest, mode)
        }
    }

    fun selectRouteIndex(index: Int) {
        val current = _state.value
        if (index !in current.candidateRoutes.indices) return
        val newRoute = current.candidateRoutes[index]
        if (current.navMode == NavMode.NAVIGATING_GPS || current.navMode == NavMode.NAVIGATING_DEMO) {
            navEngine = GpsNavigationEngine(newRoute)
            dispatcher.reset()
        }
        _state.update { it.copy(selectedRouteIndex = index, statusMessage = "Đã chuyển sang Tuyến ${index + 1}") }
    }

    fun cancelPreview() {
        routeJob?.cancel()
        stopDemoJob()
        _state.update {
            it.copy(
                destination = null,
                candidateRoutes = emptyList(),
                selectedRouteIndex = 0,
                navMode = NavMode.IDLE,
                isRouting = false,
                activeProgress = null,
                statusMessage = null,
                errorMessage = null
            )
        }
    }

    fun startRealNavigation(context: Context): Boolean {
        val appContext = context.applicationContext
        val route = _state.value.selectedRoute ?: return false
        if (!PermissionHelper.isLocationGranted(appContext)) {
            _state.update { it.copy(errorMessage = "Hãy cấp quyền Vị trí (GPS) trước khi bắt đầu dẫn đường.") }
            return false
        }

        stopDemoJob()
        dispatcher.reset()
        navEngine = GpsNavigationEngine(route)
        lastRerouteAtMs = 0L

        _state.update {
            it.copy(
                navMode = NavMode.NAVIGATING_GPS,
                activeProgress = null,
                errorMessage = null,
                statusMessage = "Đang dẫn đường GPS → HONOR Band 6"
            )
        }

        // Start foreground location service
        val intent = Intent(appContext, NavigationForegroundService::class.java).apply {
            action = NavigationForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(appContext, intent)

        // Emit immediate first instruction if we already know origin
        val currentLoc = _state.value.userLocation ?: route.geometry.firstOrNull()
        if (currentLoc != null) {
            evaluateAndPush(appContext, currentLoc, isDemo = false, forceInitial = true)
        }
        return true
    }

    fun startDemoSimulation(context: Context) {
        val appContext = context.applicationContext
        val route = _state.value.selectedRoute ?: return
        if (route.geometry.size < 2) return

        // Start foreground service in dataSync mode so Demo keeps running when screen is off
        stopDemoJob()

        dispatcher.reset()
        navEngine = GpsNavigationEngine(route)
        val totalLen = GeoMath.polylineLengthMeters(route.geometry)

        val demoIntent = Intent(appContext, NavigationForegroundService::class.java).apply {
            action = NavigationForegroundService.ACTION_START_DEMO
        }
        ContextCompat.startForegroundService(appContext, demoIntent)

        _state.update {
            it.copy(
                navMode = NavMode.NAVIGATING_DEMO,
                errorMessage = null,
                statusMessage = "Đang chạy thử (Demo) — đẩy chỉ dẫn thật sang Band 6"
            )
        }

        demoJob = scope.launch {
            var traveled = 0.0
            var firstTick = true
            while (isActive) {
                val (pos, bearing) = GeoMath.interpolateAlongPolyline(route.geometry, traveled)
                _state.update { it.copy(userLocation = pos, userBearing = bearing, gpsAccuracyMeters = 5f) }
                evaluateAndPush(appContext, pos, isDemo = true, forceInitial = firstTick)
                firstTick = false

                val progress = _state.value.activeProgress
                if (progress?.arrived == true || traveled >= totalLen) {
                    _state.update { it.copy(navMode = NavMode.ARRIVED, statusMessage = "Đã hoàn tất chạy thử!") }
                    stopForegroundService(appContext)
                    break
                }
                delay(1_000L)
                traveled = (traveled + DEMO_SPEED_MPS).coerceAtMost(totalLen)
            }
        }
    }

    fun onGpsLocation(context: Context, loc: LatLng, bearing: Float, accuracy: Float?) {
        if (_state.value.navMode != NavMode.NAVIGATING_GPS) return
        _state.update {
            it.copy(userLocation = loc, userBearing = bearing, gpsAccuracyMeters = accuracy)
        }
        evaluateAndPush(context.applicationContext, loc, isDemo = false, forceInitial = false)
    }

    fun stopNavigation(context: Context) {
        val appContext = context.applicationContext
        stopDemoJob()
        stopForegroundService(appContext)
        Band6AlertEmitter.clearTurnAlerts(appContext)
        navEngine?.reset()
        navEngine = null
        dispatcher.reset()

        _state.update {
            it.copy(
                navMode = if (it.destination != null && it.candidateRoutes.isNotEmpty()) NavMode.PREVIEW else NavMode.IDLE,
                activeProgress = null,
                statusMessage = "Đã dừng dẫn đường."
            )
        }
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList(), pushedCount = 0) }
    }

    fun buildDebugReport(context: Context): String {
        val s = _state.value
        val cfg = SettingsRepository.settings.value
        val sb = StringBuilder()
        sb.appendLine("=== BAND6 GNAV DEBUG LOG ===")
        sb.appendLine("Time: ${timeFormat.format(Date())}")
        sb.appendLine("Mode: ${cfg.travelMode.name} (${cfg.motorbikeRouteStyle.name}) | Pacing: ${cfg.alertPacing.name} | Cooldown: ${cfg.cooldownSeconds}s")
        sb.appendLine("Perms: loc=${PermissionHelper.isLocationGranted(context)}, postNotif=${PermissionHelper.isPostNotificationsGranted(context)}, batteryIgnored=${PermissionHelper.isIgnoringBatteryOptimizations(context)}")
        sb.appendLine("NavMode: ${s.navMode.name} | Routes: ${s.candidateRoutes.size} (selected=${s.selectedRouteIndex + 1}) | Pushed: ${s.pushedCount} | Logs: ${s.logs.size}")
        s.destination?.let { sb.appendLine("Dest: ${it.name} (${it.location.lat}, ${it.location.lng})") }
        sb.appendLine("---------------------------------")
        s.logs.asReversed().forEach { entry ->
            val status = if (entry.pushed) "PUSHED" else "SKIPPED"
            sb.appendLine("[${entry.timestampText}] $status | \"${entry.title}\" :: \"${entry.body.replace("\n", " / ")}\"")
            sb.appendLine("  REASON: ${entry.reason}")
        }
        return sb.toString()
    }

    fun scheduleDelayedTest(context: Context, delayMs: Long = 5_000L) {
        val appContext = context.applicationContext
        SettingsRepository.init(appContext)
        scope.launch {
            delay(delayMs)
            val settings = SettingsRepository.settings.value
            val payload = Band6Formatter.format(
                maneuver = ManeuverType.TURN_RIGHT,
                distanceMeters = 120,
                streetName = "Đ. Nguyễn Trãi",
                remainingMinutes = 8,
                roundaboutExit = null,
                settings = settings
            )
            val pushed = Band6AlertEmitter.emitTurnAlert(
                context = appContext,
                payload = payload,
                autoDismissOnPhone = settings.autoDismissOnPhone
            )
            appendLog(payload, if (pushed) "Test thủ công 5s" else "Thiếu quyền POST_NOTIFICATIONS", pushed)
        }
    }

    private fun evaluateAndPush(
        context: Context,
        location: LatLng,
        isDemo: Boolean,
        forceInitial: Boolean
    ) {
        val settings = SettingsRepository.settings.value
        val nowMs = System.currentTimeMillis()

        // 1) Check instant alternate-route switch BEFORE emitting any OFF_ROUTE alert!
        if (!isDemo && _state.value.candidateRoutes.size > 1) {
            val matchedAlt = GpsNavigationEngine.findMatchingAlternativeRouteIndex(
                location = location,
                routes = _state.value.candidateRoutes,
                currentIndex = _state.value.selectedRouteIndex
            )
            if (matchedAlt != null) {
                val altRoute = _state.value.candidateRoutes[matchedAlt]
                navEngine = GpsNavigationEngine(altRoute)
                dispatcher.reset()
                _state.update {
                    it.copy(
                        selectedRouteIndex = matchedAlt,
                        statusMessage = "Đã tự chuyển sang Tuyến ${matchedAlt + 1} (${altRoute.summary})"
                    )
                }
            }
        }

        val engine = navEngine ?: return
        val progress = engine.update(location)

        val targetStep = if (progress.arrived || progress.nextStep == null) {
            progress.currentStep
        } else {
            progress.nextStep
        }
        val maneuver = when {
            progress.arrived -> ManeuverType.ARRIVE
            progress.offRoute -> ManeuverType.OFF_ROUTE
            else -> targetStep.maneuver
        }

        val payload = Band6Formatter.formatProgress(progress, settings)
        val decision = if (forceInitial) {
            com.band6.gnav.domain.DispatchDecision(true, "Bắt đầu hành trình")
        } else {
            dispatcher.evaluate(
                upcomingStepIndex = targetStep.index,
                maneuver = maneuver,
                distanceMeters = progress.distanceToNextManeuverMeters,
                offRoute = progress.offRoute,
                arrived = progress.arrived,
                settings = settings,
                nowMs = nowMs
            )
        }

        if (decision.shouldPush) {
            val emitted = Band6AlertEmitter.emitTurnAlert(
                context = context,
                payload = payload,
                autoDismissOnPhone = settings.autoDismissOnPhone
            )
            if (emitted) {
                dispatcher.markDispatched(
                    upcomingStepIndex = targetStep.index,
                    distanceMeters = progress.distanceToNextManeuverMeters,
                    offRoute = progress.offRoute,
                    arrived = progress.arrived,
                    settings = settings,
                    nowMs = nowMs
                )
            }
            appendLog(payload, if (emitted) decision.reason else "Thiếu quyền POST_NOTIFICATIONS", emitted)
        }

        val fgText = if (progress.arrived) {
            "Đã đến nơi: ${_state.value.destination?.name.orEmpty()}"
        } else {
            val prefix = if (isDemo) "[Demo] " else ""
            "$prefix${payload.title} · ${payload.streetLabel}"
        }
        Band6AlertEmitter.updateForegroundText(context, fgText)

        _state.update {
            it.copy(
                activeProgress = progress,
                lastBandPayload = if (decision.shouldPush) payload else it.lastBandPayload,
                navMode = if (progress.arrived) NavMode.ARRIVED else it.navMode
            )
        }

        if (progress.arrived && !isDemo) {
            stopForegroundService(context)
        }

        // 2) Flexible forward reroute in real GPS mode using current riding heading + smooth road bias
        if (progress.offRoute && !isDemo) {
            if ((nowMs - lastRerouteAtMs) >= REROUTE_COOLDOWN_MS) {
                lastRerouteAtMs = nowMs
                val dest = _state.value.destination ?: return
                val heading = _state.value.userBearing.takeIf { it > 0f }
                routeJob?.cancel()
                routeJob = scope.launch {
                    _state.update { it.copy(statusMessage = "Đang chuyển sang tuyến phù hợp hơn...") }
                    val res = OsrmRoutingClient.fetchRoutes(
                        origin = location,
                        dest = dest.location,
                        mode = settings.travelMode,
                        originHeadingDegrees = heading,
                        motorbikeStyle = settings.motorbikeRouteStyle,
                        isReroute = true
                    )
                    res.onSuccess { routes ->
                        val newRoute = routes.firstOrNull() ?: return@onSuccess
                        navEngine = GpsNavigationEngine(newRoute)
                        dispatcher.reset()
                        _state.update {
                            it.copy(
                                candidateRoutes = routes,
                                selectedRouteIndex = 0,
                                statusMessage = "Đã chuyển sang tuyến mới qua ${newRoute.summary}"
                            )
                        }
                    }
                }
            }
        }
    }

    private fun appendLog(payload: Band6Payload, reason: String, pushed: Boolean) {
        val entry = AlertLogEntry(
            id = logSeq.getAndIncrement(),
            timestampText = timeFormat.format(Date()),
            title = payload.title,
            body = payload.body,
            reason = reason,
            pushed = pushed
        )
        _state.update { prev ->
            prev.copy(
                pushedCount = if (pushed) prev.pushedCount + 1 else prev.pushedCount,
                lastBandPayload = payload,
                logs = (listOf(entry) + prev.logs).take(MAX_LOGS)
            )
        }
    }

    private fun stopDemoJob() {
        demoJob?.cancel()
        demoJob = null
    }

    private fun stopForegroundService(context: Context) {
        val stopIntent = Intent(context, NavigationForegroundService::class.java).apply {
            action = NavigationForegroundService.ACTION_STOP
        }
        runCatching { context.stopService(stopIntent) }
    }
}
