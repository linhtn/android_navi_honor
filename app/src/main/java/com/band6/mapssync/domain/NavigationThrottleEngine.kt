package com.band6.mapssync.domain

import java.util.Locale

class NavigationThrottleEngine {

    private var lastManeuver: ManeuverType? = null
    private var lastStreet: String? = null
    private var lastThresholdMeters: Int? = null
    private var lastDispatchedDistanceMeters: Int? = null
    private var lastDispatchedAtMs: Long = 0L
    private var sameDistanceRepeatCount: Int = 0

    companion object {
        private const val CONTINUOUS_SAME_DIST_REMINDER_MS = 8_000L
        private const val MAX_SAME_DIST_REPEATS = 2
        private const val MILESTONE_REMINDER_MS = 12_000L
        private const val REPEAT_PROGRESS_DELTA_METERS = 40
        private const val APPROACH_ZONE_METERS = 250
    }

    fun matchThreshold(distanceMeters: Int?, settings: BridgeSettings): Int? {
        if (distanceMeters == null) return null
        val enabledAsc = settings.enabledThresholdsAsc
        if (enabledAsc.isEmpty()) return null
        return enabledAsc.firstOrNull { distanceMeters <= it } ?: enabledAsc.last()
    }

    fun nextThresholdAfterLast(settings: BridgeSettings): Int? {
        val enabledDesc = settings.enabledThresholdsDesc
        if (enabledDesc.isEmpty()) return null
        val current = lastThresholdMeters ?: return enabledDesc.first()
        return enabledDesc.firstOrNull { it < current }
    }

    fun evaluate(
        step: ParsedNavigationStep,
        settings: BridgeSettings,
        syncRunning: Boolean,
        syncPaused: Boolean,
        hasRequiredPermissions: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        bypassCooldown: Boolean = false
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
        val elapsedSec = elapsedMs / 1000.0
        val currentDist = step.distanceMeters
        val prevDist = lastDispatchedDistanceMeters

        // Continuous mode: push every real distance change (subject to cooldown) so Band 6 updates smoothly
        if (settings.continuousMode) {
            if (currentDist != null && prevDist != null && currentDist != prevDist) {
                if (!bypassCooldown && lastDispatchedAtMs > 0L && elapsedSec < settings.minCooldownSeconds) {
                    val formatted = String.format(Locale.US, "%.1f", elapsedSec)
                    return ThrottleDecision(
                        action = ThrottleAction.FILTERED,
                        reason = "Chống nghẽn Bluetooth: mới đẩy ${formatted}s trước (< ${settings.minCooldownSeconds}s)",
                        matchedThresholdMeters = bucket
                    )
                }
                return ThrottleDecision(
                    action = ThrottleAction.ALLOW,
                    reason = "Cập nhật liên tục (${prevDist}m → ${currentDist}m)",
                    matchedThresholdMeters = bucket
                )
            }

            // Same distance: Google Maps often rounds (e.g. holds "150 m") while Band 6 screen turns off after ~6-8s.
            // Wake Band 6 up to MAX_SAME_DIST_REPEATS times in approach zone without spamming forever at red lights.
            if (
                currentDist != null &&
                currentDist <= APPROACH_ZONE_METERS &&
                elapsedMs >= CONTINUOUS_SAME_DIST_REMINDER_MS &&
                sameDistanceRepeatCount < MAX_SAME_DIST_REPEATS
            ) {
                return ThrottleDecision(
                    action = ThrottleAction.ALLOW,
                    reason = "Nhắc sáng màn hình (${currentDist}m, lần ${sameDistanceRepeatCount + 1}/$MAX_SAME_DIST_REPEATS)",
                    matchedThresholdMeters = bucket
                )
            }

            return ThrottleDecision(
                action = ThrottleAction.FILTERED,
                reason = "Giữ nguyên ${currentDist}m (tránh spam khi dừng đèn đỏ)",
                matchedThresholdMeters = bucket
            )
        }

        // Milestone mode (power-saving): only push when crossing a configured threshold or big progress
        if (currentDist != null && prevDist != null && currentDist == prevDist) {
            return ThrottleDecision(
                action = ThrottleAction.FILTERED,
                reason = "Đang đứng yên tại ${currentDist}m (chống spam)",
                matchedThresholdMeters = bucket
            )
        }

        val crossedLowerBucket = currentDist != null && lastThresholdMeters != null &&
            bucket != null && bucket < lastThresholdMeters!!

        val movedCloserInApproach = currentDist != null && prevDist != null &&
            currentDist < prevDist && currentDist <= APPROACH_ZONE_METERS &&
            (elapsedMs >= MILESTONE_REMINDER_MS || (prevDist - currentDist) >= REPEAT_PROGRESS_DELTA_METERS)

        if (crossedLowerBucket || movedCloserInApproach) {
            if (!bypassCooldown && lastDispatchedAtMs > 0L && elapsedSec < settings.minCooldownSeconds) {
                val formatted = String.format(Locale.US, "%.1f", elapsedSec)
                return ThrottleDecision(
                    action = ThrottleAction.FILTERED,
                    reason = "Chống spam (Cooldown): mới đẩy ${formatted}s trước (< ${settings.minCooldownSeconds}s)",
                    matchedThresholdMeters = bucket
                )
            }
            val reason = if (crossedLowerBucket) {
                "Chạm mốc cảnh báo mới (${bucket}m)"
            } else {
                "Nhắc lại khi đang tiến gần (${currentDist}m)"
            }
            return ThrottleDecision(
                action = ThrottleAction.ALLOW,
                reason = reason,
                matchedThresholdMeters = bucket
            )
        }

        return ThrottleDecision(
            action = ThrottleAction.FILTERED,
            reason = "Chống spam: ${currentDist}m vẫn thuộc mốc ${lastThresholdMeters}m",
            matchedThresholdMeters = bucket
        )
    }

    fun markDispatched(
        step: ParsedNavigationStep,
        settings: BridgeSettings,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val isSameTurnAndDist = lastManeuver == step.maneuver &&
            lastStreet.equals(step.streetName, ignoreCase = true) &&
            lastDispatchedDistanceMeters == step.distanceMeters

        sameDistanceRepeatCount = if (isSameTurnAndDist) sameDistanceRepeatCount + 1 else 0
        lastManeuver = step.maneuver
        lastStreet = step.streetName
        lastThresholdMeters = matchThreshold(step.distanceMeters, settings)
        lastDispatchedDistanceMeters = step.distanceMeters
        lastDispatchedAtMs = nowMs
    }

    fun reset() {
        lastManeuver = null
        lastStreet = null
        lastThresholdMeters = null
        lastDispatchedDistanceMeters = null
        lastDispatchedAtMs = 0L
        sameDistanceRepeatCount = 0
    }
}
