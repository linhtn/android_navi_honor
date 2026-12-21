package com.band6.gnav.domain

import kotlin.math.abs

class TurnAlertDispatcher {

    private var lastUpcomingStepIndex: Int? = null
    private var lastBucketMeters: Int? = null
    private var lastDispatchedDistanceMeters: Int? = null
    private var lastDispatchedAtMs: Long = 0L
    private var lastWasOffRoute: Boolean = false
    private var lastWasArrived: Boolean = false
    private var approachWakeCount: Int = 0

    companion object {
        private val CONTINUOUS_BUCKETS_ASC = listOf(25, 40, 60, 80, 100, 150, 200, 300, 500)
        private const val APPROACH_ZONE_METERS = 250
        private const val WAKE_ZONE_METERS = 150
        private const val WAKE_INTERVAL_MS = 8_000L
        private const val MAX_WAKE_REPEATS = 2
        private const val CONTINUOUS_MIN_DROP_METERS = 15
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

        // New upcoming turn -> push immediately
        if (lastUpcomingStepIndex == null || lastUpcomingStepIndex != upcomingStepIndex || lastWasOffRoute) {
            return DispatchDecision(true, "Ngã rẽ tiếp theo mới")
        }

        val elapsedMs = nowMs - lastDispatchedAtMs
        val cooldownMs = settings.cooldownSeconds.coerceIn(1, 30) * 1000L
        val prevDist = lastDispatchedDistanceMeters ?: distanceMeters

        if (settings.continuousMode) {
            val bucket = matchBucket(distanceMeters, CONTINUOUS_BUCKETS_ASC)
            val crossedBucket = bucket != null && (lastBucketMeters == null || bucket < lastBucketMeters!!)
            val droppedEnough = distanceMeters <= APPROACH_ZONE_METERS &&
                (prevDist - distanceMeters) >= CONTINUOUS_MIN_DROP_METERS

            if (crossedBucket || droppedEnough) {
                if (elapsedMs < cooldownMs) {
                    return DispatchDecision(false, "Chống nghẽn Bluetooth (< ${settings.cooldownSeconds}s)")
                }
                val reason = if (crossedBucket) {
                    "Mốc liên tục ${bucket}m (${distanceMeters}m)"
                } else {
                    "Tiến gần ${prevDist}m → ${distanceMeters}m"
                }
                return DispatchDecision(true, reason)
            }

            if (
                distanceMeters <= WAKE_ZONE_METERS &&
                abs(prevDist - distanceMeters) < CONTINUOUS_MIN_DROP_METERS &&
                elapsedMs >= WAKE_INTERVAL_MS &&
                approachWakeCount < MAX_WAKE_REPEATS
            ) {
                return DispatchDecision(true, "Nhắc sáng Band 6 (${distanceMeters}m, lần ${approachWakeCount + 1}/$MAX_WAKE_REPEATS)")
            }

            return DispatchDecision(false, "Giữ nhịp (${distanceMeters}m)")
        } else {
            val milestonesAsc = settings.milestonesAsc
            val bucket = matchBucket(distanceMeters, milestonesAsc)
            val crossedMilestone = bucket != null && (lastBucketMeters == null || bucket < lastBucketMeters!!)
            if (crossedMilestone) {
                if (elapsedMs < cooldownMs) {
                    return DispatchDecision(false, "Cooldown (< ${settings.cooldownSeconds}s)")
                }
                return DispatchDecision(true, "Chạm mốc ${bucket}m")
            }
            return DispatchDecision(false, "Chưa tới mốc cảnh báo tiếp theo (${distanceMeters}m)")
        }
    }

    fun markDispatched(
        upcomingStepIndex: Int,
        distanceMeters: Int,
        offRoute: Boolean,
        arrived: Boolean,
        settings: GNavSettings,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val isWakeRepeat = lastUpcomingStepIndex == upcomingStepIndex &&
            !offRoute && !arrived && !lastWasOffRoute &&
            lastDispatchedDistanceMeters != null &&
            abs(lastDispatchedDistanceMeters!! - distanceMeters) < CONTINUOUS_MIN_DROP_METERS &&
            matchBucket(distanceMeters, if (settings.continuousMode) CONTINUOUS_BUCKETS_ASC else settings.milestonesAsc) == lastBucketMeters

        approachWakeCount = if (isWakeRepeat) approachWakeCount + 1 else 0
        lastUpcomingStepIndex = upcomingStepIndex
        val buckets = if (settings.continuousMode) CONTINUOUS_BUCKETS_ASC else settings.milestonesAsc
        lastBucketMeters = matchBucket(distanceMeters, buckets)
        lastDispatchedDistanceMeters = distanceMeters
        lastDispatchedAtMs = nowMs
        lastWasOffRoute = offRoute
        lastWasArrived = arrived
    }

    fun reset() {
        lastUpcomingStepIndex = null
        lastBucketMeters = null
        lastDispatchedDistanceMeters = null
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
