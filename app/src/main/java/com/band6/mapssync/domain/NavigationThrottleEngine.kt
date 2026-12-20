package com.band6.mapssync.domain

import java.util.Locale

class NavigationThrottleEngine {

    private var lastManeuver: ManeuverType? = null
    private var lastStreet: String? = null
    private var lastThresholdMeters: Int? = null
    private var lastDispatchedAtMs: Long = 0L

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

        if (step.distanceMeters != null && lastThresholdMeters != null && bucket != null) {
            if (bucket >= lastThresholdMeters!!) {
                return ThrottleDecision(
                    action = ThrottleAction.FILTERED,
                    reason = "Chống spam: ${step.distanceMeters}m vẫn thuộc mốc ${lastThresholdMeters}m",
                    matchedThresholdMeters = bucket
                )
            }
        }

        val elapsedSec = (nowMs - lastDispatchedAtMs) / 1000.0
        if (!bypassCooldown && lastDispatchedAtMs > 0L && elapsedSec < settings.minCooldownSeconds) {
            val formatted = String.format(Locale.US, "%.1f", elapsedSec)
            return ThrottleDecision(
                action = ThrottleAction.FILTERED,
                reason = "Chống spam (Cooldown): mới đẩy ${formatted}s trước (< ${settings.minCooldownSeconds}s)",
                matchedThresholdMeters = bucket
            )
        }

        return ThrottleDecision(
            action = ThrottleAction.ALLOW,
            reason = "Chạm mốc cảnh báo mới (${bucket ?: step.distanceMeters}m)",
            matchedThresholdMeters = bucket
        )
    }

    fun markDispatched(
        step: ParsedNavigationStep,
        settings: BridgeSettings,
        nowMs: Long = System.currentTimeMillis()
    ) {
        lastManeuver = step.maneuver
        lastStreet = step.streetName
        lastThresholdMeters = matchThreshold(step.distanceMeters, settings)
        lastDispatchedAtMs = nowMs
    }

    fun reset() {
        lastManeuver = null
        lastStreet = null
        lastThresholdMeters = null
        lastDispatchedAtMs = 0L
    }
}
