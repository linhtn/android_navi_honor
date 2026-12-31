package com.band6.mapssync.domain

import java.util.Locale

class NavigationThrottleEngine {

    private var lastManeuver: ManeuverType? = null
    private var lastStreet: String? = null
    private var lastThresholdMeters: Int? = null
    private var lastDispatchedDistanceMeters: Int? = null
    private var lastDispatchedAtMs: Long = 0L
    private var sameBucketRepeatCount: Int = 0

    companion object {
        private const val WAKE_INTERVAL_MS = 10_000L
        private const val WAKE_ZONE_METERS = 150
        private const val PASS_THROUGH_GUARD_MS = 1_000L
        private const val PASS_THROUGH_MAX_WAKE_REPEATS = 2
        private const val STALE_REFRESH_MS = 30_000L
        private const val MAX_STALE_LAG_MS = 15_000L
    }

    fun matchThreshold(distanceMeters: Int?, settings: BridgeSettings): Int? {
        if (distanceMeters == null) return null
        val asc = settings.activeBucketsAsc
        if (asc.isEmpty()) return null
        return asc.firstOrNull { distanceMeters <= it } ?: asc.last()
    }

    fun nextThresholdAfterLast(settings: BridgeSettings): Int? {
        val desc = settings.activeBucketsDesc
        if (desc.isEmpty()) return null
        val current = lastThresholdMeters ?: return desc.first()
        return desc.firstOrNull { it < current }
    }

    fun evaluate(
        step: ParsedNavigationStep,
        settings: BridgeSettings,
        syncRunning: Boolean,
        syncPaused: Boolean,
        hasRequiredPermissions: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        bypassCooldown: Boolean = false,
        lagMs: Long? = null
    ): ThrottleDecision {
        val isManualTest = step.source == "FONT_TEST" || step.source == "MANUAL_TEST"

        if (!hasRequiredPermissions && !isManualTest) {
            return ThrottleDecision(
                action = ThrottleAction.BLOCKED,
                reason = "Thiếu quyền Notification Access hoặc POST_NOTIFICATIONS"
            )
        }
        if (!syncRunning && !isManualTest) {
            return ThrottleDecision(
                action = ThrottleAction.BLOCKED,
                reason = "Đồng bộ đang tắt (hãy bấm Bật đồng bộ)"
            )
        }
        if (syncPaused && !isManualTest) {
            return ThrottleDecision(
                action = ThrottleAction.BLOCKED,
                reason = "Đồng bộ đang tạm dừng"
            )
        }

        // Drop stale queued notifications released late after OS background freeze (> 15s old)
        if (!isManualTest && step.maneuver != ManeuverType.ARRIVE && lagMs != null && lagMs > MAX_STALE_LAG_MS) {
            return ThrottleDecision(
                action = ThrottleAction.FILTERED,
                reason = "Bỏ qua tin cũ bị treo ${lagMs / 1000}s"
            )
        }

        if (
            isManualTest ||
            step.maneuver == ManeuverType.OFF_ROUTE ||
            step.maneuver == ManeuverType.ARRIVE ||
            step.maneuver == ManeuverType.START
        ) {
            return ThrottleDecision(
                action = ThrottleAction.ALLOW,
                reason = "Sự kiện ưu tiên (${step.maneuver.name})"
            )
        }

        val bucket = matchThreshold(step.distanceMeters, settings)

        // Ignore only genuine non-navigation junk (no maneuver, no distance, AND no arrival ETA)
        val hasEta = step.etaText.isNotBlank() && step.etaText != "Đang cập nhật"
        if (step.maneuver == ManeuverType.UNKNOWN && step.distanceMeters == null && !hasEta) {
            return ThrottleDecision(
                action = ThrottleAction.FILTERED,
                reason = "Bỏ qua thông báo không phải chỉ đường"
            )
        }

        val sameTurn = lastManeuver == step.maneuver &&
            lastStreet.equals(step.streetName, ignoreCase = true)

        if (!sameTurn) {
            return ThrottleDecision(
                action = ThrottleAction.ALLOW,
                reason = "Ngã rẽ hoặc tên đường mới",
                matchedThresholdMeters = bucket
            )
        }

        val elapsedMs = nowMs - lastDispatchedAtMs
        val currentDist = step.distanceMeters

        // PASS_THROUGH mode (default for Google Maps Sync):
        // Forward every genuine change immediately, plus keep Band 6 awake in approach zone (<=150m)
        // and refresh if the same turn sits unchanged for >= 30s.
        // Always guard against millisecond backlog dumps (< 1s) so Huawei Health never chokes.
        if (settings.alertPacing == AlertPacing.PASS_THROUGH) {
            if (currentDist != null && currentDist != lastDispatchedDistanceMeters) {
                if (!bypassCooldown && lastDispatchedAtMs > 0L && elapsedMs < PASS_THROUGH_GUARD_MS) {
                    return ThrottleDecision(
                        action = ThrottleAction.FILTERED,
                        reason = "Chống burst Google Maps (${elapsedMs}ms)",
                        matchedThresholdMeters = bucket
                    )
                }
                val prev = lastDispatchedDistanceMeters?.let { "${it}m → " }.orEmpty()
                return ThrottleDecision(
                    action = ThrottleAction.ALLOW,
                    reason = "Đẩy ngay ($prev${currentDist}m)",
                    matchedThresholdMeters = bucket
                )
            }
            if (
                currentDist != null &&
                currentDist <= WAKE_ZONE_METERS &&
                elapsedMs >= WAKE_INTERVAL_MS &&
                sameBucketRepeatCount < PASS_THROUGH_MAX_WAKE_REPEATS
            ) {
                return ThrottleDecision(
                    action = ThrottleAction.ALLOW,
                    reason = "Nhắc sáng Band 6 (${currentDist}m, lần ${sameBucketRepeatCount + 1}/$PASS_THROUGH_MAX_WAKE_REPEATS)",
                    matchedThresholdMeters = bucket
                )
            }
            if (lastDispatchedAtMs > 0L && elapsedMs >= STALE_REFRESH_MS) {
                return ThrottleDecision(
                    action = ThrottleAction.ALLOW,
                    reason = "Cập nhật lại sau ${elapsedMs / 1000}s im lặng",
                    matchedThresholdMeters = bucket
                )
            }
            return ThrottleDecision(
                action = ThrottleAction.FILTERED,
                reason = "Trùng lặp cùng khoảng cách (${currentDist ?: "—"}m)",
                matchedThresholdMeters = bucket
            )
        }

        // Straight segments in bucketed modes: notify once when entering, never spam countdowns
        if (step.maneuver == ManeuverType.STRAIGHT) {
            return ThrottleDecision(
                action = ThrottleAction.FILTERED,
                reason = "Đang đi thẳng (không đếm lùi liên tục)",
                matchedThresholdMeters = bucket
            )
        }

        val elapsedSec = elapsedMs / 1000.0
        val crossedLowerBucket = currentDist != null && lastThresholdMeters != null &&
            bucket != null && bucket < lastThresholdMeters!!

        if (crossedLowerBucket) {
            val isCriticalApproach = currentDist <= 100
            if (!bypassCooldown && !isCriticalApproach && lastDispatchedAtMs > 0L && elapsedSec < settings.minCooldownSeconds) {
                val formatted = String.format(Locale.US, "%.1f", elapsedSec)
                return ThrottleDecision(
                    action = ThrottleAction.FILTERED,
                    reason = "Chống rung liên tục: mới đẩy ${formatted}s trước (< ${settings.minCooldownSeconds}s)",
                    matchedThresholdMeters = bucket
                )
            }
            return ThrottleDecision(
                action = ThrottleAction.ALLOW,
                reason = if (currentDist <= 50) "Sắp rẽ ngay (${currentDist}m)" else "Chạm mốc cảnh báo (${bucket}m)",
                matchedThresholdMeters = bucket
            )
        }

        val maxRepeats = settings.alertPacing.maxWakeRepeats
        if (
            maxRepeats > 0 &&
            currentDist != null &&
            currentDist <= WAKE_ZONE_METERS &&
            elapsedMs >= WAKE_INTERVAL_MS &&
            sameBucketRepeatCount < maxRepeats
        ) {
            return ThrottleDecision(
                action = ThrottleAction.ALLOW,
                reason = "Nhắc sáng Band 6 (${currentDist}m, lần ${sameBucketRepeatCount + 1}/$maxRepeats)",
                matchedThresholdMeters = bucket
            )
        }

        return ThrottleDecision(
            action = ThrottleAction.FILTERED,
            reason = "Giữ im lặng: ${currentDist ?: "—"}m vẫn thuộc mốc ${lastThresholdMeters ?: "—"}m",
            matchedThresholdMeters = bucket
        )
    }

    fun markDispatched(
        step: ParsedNavigationStep,
        settings: BridgeSettings,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val currentBucket = matchThreshold(step.distanceMeters, settings)
        val isSameTurnAndBucket = lastManeuver == step.maneuver &&
            lastStreet.equals(step.streetName, ignoreCase = true) &&
            currentBucket == lastThresholdMeters

        sameBucketRepeatCount = if (isSameTurnAndBucket) sameBucketRepeatCount + 1 else 0
        lastManeuver = step.maneuver
        lastStreet = step.streetName
        lastThresholdMeters = currentBucket
        lastDispatchedDistanceMeters = step.distanceMeters
        lastDispatchedAtMs = nowMs
    }

    fun reset() {
        lastManeuver = null
        lastStreet = null
        lastThresholdMeters = null
        lastDispatchedDistanceMeters = null
        lastDispatchedAtMs = 0L
        sameBucketRepeatCount = 0
    }
}
