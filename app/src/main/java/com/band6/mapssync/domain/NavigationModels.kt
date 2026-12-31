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

enum class AlertPacing(
    val label: String,
    val subtitle: String,
    val defaultBucketsAsc: List<Int>,
    val maxWakeRepeats: Int
) {
    PASS_THROUGH("Đẩy ngay (Khuyên dùng)", "Google Maps đổi hướng hoặc đổi mét là đẩy ngay, chỉ chặn trùng lặp", emptyList(), 0),
    MINIMAL("Ít báo (2 lần/rẽ)", "Báo 150m và 50m, không nhắc đèn đỏ", listOf(50, 150), 0),
    BALANCED("Vừa đủ (3 lần/rẽ)", "Báo 200m → 100m → 50m (Khớp Google Maps)", listOf(50, 100, 200), 0),
    FREQUENT("Đầy đủ (6 lần/rẽ)", "Báo 300 → 200 → 150 → 100 → 50 → 30m", listOf(30, 50, 100, 150, 200, 300), 1),
    CUSTOM("Tùy chỉnh mốc", "Dùng các mốc khoảng cách do bạn chọn bên dưới", emptyList(), 0)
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
    val alertPacing: AlertPacing = AlertPacing.PASS_THROUGH,
    val minCooldownSeconds: Int = 2,
    val autoDismissPhoneNotification: Boolean = false,
    val companionApp: CompanionApp = CompanionApp.HUAWEI_HEALTH
) {
    val activeBucketsAsc: List<Int>
        get() = if (alertPacing == AlertPacing.CUSTOM) {
            enabledThresholdsAsc
        } else {
            alertPacing.defaultBucketsAsc
        }

    val activeBucketsDesc: List<Int>
        get() = activeBucketsAsc.sortedDescending()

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
    val timestampMs: Long = System.currentTimeMillis(),
    val postTimeMs: Long = 0L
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
    val reason: String,
    val rawTitle: String = "",
    val rawText: String = "",
    val rawSubText: String = "",
    val rawBigText: String = "",
    val iconHint: String = "",
    val lagMs: Long? = null
)
