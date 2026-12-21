package com.band6.gnav.domain

class TurnAlertDispatcher {

    private var lastUpcomingStepIndex: Int? = null
    private var lastBucketMeters: Int? = null
    private var lastDispatchedAtMs: Long = 0L
    private var lastWasOffRoute: Boolean = false
    private var lastWasArrived: Boolean = false
    private var approachWakeCount: Int = 0

    companion object {
        private const val WAKE_ZONE_METERS = 120
        private const val WAKE_INTERVAL_MS = 10_000L
    }

    fun evaluate(
        upcomingStepIndex: Int,
        maneuver: ManeuverType,
        distanceMeters: Int,
        offRoute: Boolean,
        arrived: Boolean,
        settings: GNavSettings,
        nowMs: Long = System.currentTimeMillis(),
        isManualTest: Boolean = false
    ): DispatchDecision {
        if (isManualTest) {
            return DispatchDecision(true, "Thử nghiệm thủ công")
        }
        if (arrived) {
            return if (!lastWasArrived) {
                DispatchDecision(true, "Đã đến đích")
            } else {
                DispatchDecision(false, "Đã báo đến đích trước đó")
            }
        }
        if (offRoute) {
            return if (!lastWasOffRoute) {
                DispatchDecision(true, "Cảnh báo lệch lộ trình")
            } else {
                DispatchDecision(false, "Đang tìm đường mới")
            }
        }
        if (maneuver == ManeuverType.START) {
            return if (lastUpcomingStepIndex != upcomingStepIndex) {
                DispatchDecision(true, "Bắt đầu hành trình")
            } else {
                DispatchDecision(false, "Đã bắt đầu")
            }
        }

        // Straight segments: notify once when entering the step, never spam countdowns
        if (maneuver == ManeuverType.STRAIGHT) {
            return if (lastUpcomingStepIndex != upcomingStepIndex || lastWasOffRoute) {
                DispatchDecision(true, "Tiếp tục đi thẳng")
            } else {
                DispatchDecision(false, "Đang đi thẳng")
            }
        }

        // New upcoming turn -> push immediately
        if (lastUpcomingStepIndex == null || lastUpcomingStepIndex != upcomingStepIndex || lastWasOffRoute) {
            return DispatchDecision(true, "Ngã rẽ tiếp theo mới")
        }

        val elapsedMs = nowMs - lastDispatchedAtMs
        val cooldownMs = settings.cooldownSeconds.coerceIn(2, 20) * 1000L
        val bucketsAsc = settings.alertPacing.bucketsAsc
        val bucket = matchBucket(distanceMeters, bucketsAsc)
        val crossedLowerBucket = bucket != null && (lastBucketMeters == null || bucket < lastBucketMeters!!)

        if (crossedLowerBucket) {
            if (elapsedMs < cooldownMs) {
                return DispatchDecision(false, "Chống rung liên tục (< ${settings.cooldownSeconds}s)")
            }
            return DispatchDecision(true, "Chạm mốc ${bucket}m (${distanceMeters}m)")
        }

        // Optional single wake-up repeat only when user chooses FREQUENT pacing
        val maxRepeats = settings.alertPacing.maxWakeRepeats
        if (
            maxRepeats > 0 &&
            distanceMeters <= WAKE_ZONE_METERS &&
            elapsedMs >= WAKE_INTERVAL_MS &&
            approachWakeCount < maxRepeats
        ) {
            return DispatchDecision(true, "Nhắc lại (${distanceMeters}m, lần ${approachWakeCount + 1}/$maxRepeats)")
        }

        return DispatchDecision(false, "Giữ im lặng (${distanceMeters}m)")
    }

    fun markDispatched(
        upcomingStepIndex: Int,
        distanceMeters: Int,
        offRoute: Boolean,
        arrived: Boolean,
        settings: GNavSettings,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val currentBucket = matchBucket(distanceMeters, settings.alertPacing.bucketsAsc)
        val isWakeRepeat = lastUpcomingStepIndex == upcomingStepIndex &&
            !offRoute && !arrived && !lastWasOffRoute &&
            currentBucket == lastBucketMeters

        approachWakeCount = if (isWakeRepeat) approachWakeCount + 1 else 0
        lastUpcomingStepIndex = upcomingStepIndex
        lastBucketMeters = currentBucket
        lastDispatchedAtMs = nowMs
        lastWasOffRoute = offRoute
        lastWasArrived = arrived
    }

    fun reset() {
        lastUpcomingStepIndex = null
        lastBucketMeters = null
        lastDispatchedAtMs = 0L
        lastWasOffRoute = false
        lastWasArrived = false
        approachWakeCount = 0
    }

    private fun matchBucket(distanceMeters: Int, ascending: List<Int>): Int? {
        if (ascending.isEmpty()) return null
        return ascending.firstOrNull { distanceMeters <= it } ?: ascending.last()
    }
}
