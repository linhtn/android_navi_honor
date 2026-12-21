package com.band6.mapssync.domain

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

enum class CompanionApp(val displayName: String) {
    HUAWEI_HEALTH("Huawei Health"),
    HONOR_HEALTH("Honor Health")
}

enum class UrgencyLevel {
    INFO,
    NORMAL,
    PREPARING,
    URGENT,
    DANGER,
    ARRIVED
}

enum class ThrottleAction {
    ALLOW,
    FILTERED,
    BLOCKED
}

data class ThresholdItem(
    val meters: Int,
    val enabled: Boolean = true
)

data class BridgeSettings(
    val thresholds: List<ThresholdItem> = defaultThresholds(),
    val displayStyle: DisplayStyle = DisplayStyle.SIMPLE_CLEAR,
    val stripDiacritics: Boolean = false,
    val continuousMode: Boolean = true,
    val minCooldownSeconds: Int = 2,
    val autoDismissPhoneNotification: Boolean = false,
    val companionApp: CompanionApp = CompanionApp.HUAWEI_HEALTH
) {
    val enabledThresholdsAsc: List<Int>
        get() = thresholds.filter { it.enabled }.map { it.meters }.sorted()

    val enabledThresholdsDesc: List<Int>
        get() = thresholds.filter { it.enabled }.map { it.meters }.sortedDescending()

    companion object {
        fun defaultThresholds(): List<ThresholdItem> = listOf(
            ThresholdItem(300, true),
            ThresholdItem(200, true),
            ThresholdItem(150, true),
            ThresholdItem(100, true),
            ThresholdItem(50, true),
            ThresholdItem(30, true)
        )
    }
}

data class RawMapNotification(
    val title: String = "",
    val text: String = "",
    val subText: String = "",
    val bigText: String = "",
    val ongoing: Boolean = true,
    val iconHint: ManeuverType = ManeuverType.UNKNOWN,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ParsedNavigationStep(
    val maneuver: ManeuverType,
    val distanceMeters: Int?,
    val streetName: String,
    val etaText: String,
    val source: String,
    val roundaboutExit: Int? = null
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
    val progressPercent: Int,
    val maneuver: ManeuverType
)

data class ThrottleDecision(
    val action: ThrottleAction,
    val reason: String,
    val matchedThresholdMeters: Int? = null
)

data class DispatchLogEntry(
    val id: Long,
    val timestampText: String,
    val action: ThrottleAction,
    val source: String,
    val bandTitle: String,
    val bandBody: String,
    val reason: String
)
