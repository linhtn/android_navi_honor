package com.band6.gnav.domain

data class LatLng(
    val lat: Double,
    val lng: Double
)

enum class TravelMode(
    val label: String,
    val valhallaCosting: String,
    val osrmSubpath: String
) {
    MOTORBIKE("Xe máy", "motor_scooter", "routed-bike"),
    CAR("Ô tô", "auto", "routed-car"),
    BICYCLE("Xe đạp", "bicycle", "routed-bike"),
    WALK("Đi bộ", "pedestrian", "routed-foot")
}

enum class MapTheme(val label: String) {
    DARK_MINIMAL("Ban đêm"),
    LIGHT_VOYAGER("Sáng (OpenStreetMap)")
}

enum class ManeuverType {
    START,
    STRAIGHT,
    TURN_LEFT,
    TURN_RIGHT,
    SLIGHT_LEFT,
    SLIGHT_RIGHT,
    U_TURN,
    ROUNDABOUT,
    OFF_ROUTE,
    ARRIVE,
    UNKNOWN
}

enum class DisplayStyle(val label: String, val subtitle: String) {
    SIMPLE_CLEAR("Rõ ràng (Khuyên dùng)", "CHUẨN BỊ / RẼ NGAY + tên đường"),
    ULTRA_SHORT("Siêu ngắn 2 dòng", "Liếc nhanh khi chạy nhanh"),
    COMPACT_ASCII("ASCII >>>", "Thuần ASCII mọi firmware")
}

enum class UrgencyLevel {
    INFO,
    NORMAL,
    PREPARING,
    URGENT,
    DANGER,
    ARRIVED
}

enum class CompanionApp(val displayName: String) {
    HUAWEI_HEALTH("Huawei Health"),
    HONOR_HEALTH("Honor Health")
}

data class PlaceResult(
    val name: String,
    val subtitle: String,
    val location: LatLng
)

data class RouteStep(
    val index: Int,
    val maneuver: ManeuverType,
    val streetName: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val maneuverLocation: LatLng,
    val geometry: List<LatLng>,
    val roundaboutExit: Int? = null
)

data class NavRoute(
    val id: Int,
    val summary: String,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val geometry: List<LatLng>,
    val steps: List<RouteStep>
)

data class ActiveNavProgress(
    val currentStepIndex: Int,
    val currentStep: RouteStep,
    val nextStep: RouteStep?,
    val distanceToNextManeuverMeters: Int,
    val totalRemainingMeters: Int,
    val totalRemainingSeconds: Int,
    val offRoute: Boolean,
    val arrived: Boolean
)

data class Band6Payload(
    val title: String,
    val body: String,
    val distanceLabel: String,
    val actionLabel: String,
    val streetLabel: String,
    val etaLabel: String,
    val urgency: UrgencyLevel,
    val urgencyBadge: String,
    val maneuver: ManeuverType
)

data class GNavSettings(
    val mapTheme: MapTheme = MapTheme.LIGHT_VOYAGER,
    val travelMode: TravelMode = TravelMode.MOTORBIKE,
    val displayStyle: DisplayStyle = DisplayStyle.SIMPLE_CLEAR,
    val continuousMode: Boolean = true,
    val cooldownSeconds: Int = 4,
    val milestonesMeters: List<Int> = listOf(300, 200, 100, 50, 25),
    val stripDiacritics: Boolean = false,
    val autoDismissOnPhone: Boolean = false,
    val keepScreenOn: Boolean = true,
    val headingUp: Boolean = true,
    val companionApp: CompanionApp = CompanionApp.HUAWEI_HEALTH
) {
    val milestonesAsc: List<Int>
        get() = milestonesMeters.sorted()
}

data class AlertLogEntry(
    val id: Long,
    val timestampText: String,
    val title: String,
    val body: String,
    val reason: String,
    val pushed: Boolean
)

data class ParsedShareTarget(
    val coordinates: LatLng?,
    val label: String?,
    val urlToExpand: String?,
    val searchQuery: String?
)

data class DispatchDecision(
    val shouldPush: Boolean,
    val reason: String
)
