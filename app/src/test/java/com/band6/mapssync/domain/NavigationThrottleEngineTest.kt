package com.band6.mapssync.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationThrottleEngineTest {

    private val balancedSettings = BridgeSettings(alertPacing = AlertPacing.BALANCED, minCooldownSeconds = 6)
    private val minimalSettings = BridgeSettings(alertPacing = AlertPacing.MINIMAL, minCooldownSeconds = 6)
    private val frequentSettings = BridgeSettings(alertPacing = AlertPacing.FREQUENT, minCooldownSeconds = 4)
    private val customSettings = BridgeSettings(alertPacing = AlertPacing.CUSTOM, minCooldownSeconds = 3)

    @Test
    fun blockWhenMissingPermissions() {
        val engine = NavigationThrottleEngine()
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        val decision = engine.evaluate(
            step = step,
            settings = balancedSettings,
            syncRunning = true,
            syncPaused = false,
            hasRequiredPermissions = false
        )
        assertEquals(ThrottleAction.BLOCKED, decision.action)
    }

    @Test
    fun balancedPacingAlertsCleanlyAt200_90_35WithoutRedLightSpam() {
        val engine = NavigationThrottleEngine()
        val step220 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 220, "Mễ Trì", "5p", "TEXT")
        val step140 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 140, "Mễ Trì", "5p", "TEXT")
        val step85 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 85, "Mễ Trì", "4p", "TEXT")
        val step82 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 82, "Mễ Trì", "4p", "TEXT")
        val step30 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 30, "Mễ Trì", "4p", "TEXT")

        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step220, balancedSettings, true, false, true, nowMs = 1_000L).action)
        engine.markDispatched(step220, balancedSettings, nowMs = 1_000L)

        // Intermediate 140m (still bucket 200) -> filtered
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(step140, balancedSettings, true, false, true, nowMs = 11_000L).action)

        // Crossed 90m bucket within cooldown (< 6s) -> filtered
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(step85, balancedSettings, true, false, true, nowMs = 4_000L).action)

        // Crossed 90m bucket after cooldown -> allowed
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step85, balancedSettings, true, false, true, nowMs = 8_000L).action)
        engine.markDispatched(step85, balancedSettings, nowMs = 8_000L)

        // Waiting at red light in BALANCED -> no repeat
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(step82, balancedSettings, true, false, true, nowMs = 26_000L).action)

        // Crossed 35m bucket -> allowed
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step30, balancedSettings, true, false, true, nowMs = 31_000L).action)
    }

    @Test
    fun minimalPacingSkips90m() {
        val engine = NavigationThrottleEngine()
        val step160 = ParsedNavigationStep(ManeuverType.TURN_LEFT, 160, "Láng", "5p", "TEXT")
        val step90 = ParsedNavigationStep(ManeuverType.TURN_LEFT, 90, "Láng", "5p", "TEXT")
        val step35 = ParsedNavigationStep(ManeuverType.TURN_LEFT, 35, "Láng", "4p", "TEXT")

        engine.markDispatched(step160, minimalSettings, nowMs = 0L)
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(step90, minimalSettings, true, false, true, nowMs = 15_000L).action)
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step35, minimalSettings, true, false, true, nowMs = 25_000L).action)
    }

    @Test
    fun straightSegmentAlertsOnlyOnce() {
        val engine = NavigationThrottleEngine()
        val s600 = ParsedNavigationStep(ManeuverType.STRAIGHT, 600, "Phạm Hùng", "8p", "TEXT")
        val s300 = ParsedNavigationStep(ManeuverType.STRAIGHT, 300, "Phạm Hùng", "7p", "TEXT")
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(s600, frequentSettings, true, false, true, nowMs = 0L).action)
        engine.markDispatched(s600, frequentSettings, nowMs = 0L)
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(s300, frequentSettings, true, false, true, nowMs = 15_000L).action)
    }

    @Test
    fun frequentPacingAllowsOneWakeRepeatInside120m() {
        val engine = NavigationThrottleEngine()
        val step95 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 95, "Mễ Trì", "5p", "TEXT")

        engine.markDispatched(step95, frequentSettings, nowMs = 0L)
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step95, frequentSettings, true, false, true, nowMs = 11_000L).action)
        engine.markDispatched(step95, frequentSettings, nowMs = 11_000L)
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(step95, frequentSettings, true, false, true, nowMs = 25_000L).action)
    }

    @Test
    fun customModeFiltersWithinSameThresholdBucket() {
        val engine = NavigationThrottleEngine()
        val step200 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        val step185 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 185, "Nguyễn Trãi", "8p", "TEXT")
        val step150 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 150, "Nguyễn Trãi", "7p", "TEXT")

        engine.markDispatched(step200, customSettings, nowMs = 1_000L)
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(step185, customSettings, true, false, true, nowMs = 5_000L).action)
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step150, customSettings, true, false, true, nowMs = 5_000L).action)
    }

    @Test
    fun alwaysAllowOffRouteAndArrive() {
        val engine = NavigationThrottleEngine()
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        engine.markDispatched(step, balancedSettings, nowMs = 1_000L)

        val offRoute = ParsedNavigationStep(ManeuverType.OFF_ROUTE, 85, "Tìm đường mới", "Lệch 85m", "TEXT")
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(offRoute, balancedSettings, true, false, true, nowMs = 1_200L).action
        )
    }

    @Test
    fun urgentTurnUnder50mBypassesCooldown() {
        val engine = NavigationThrottleEngine()
        val step85 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 85, "Mễ Trì", "4p", "TEXT")
        val step35 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 35, "Mễ Trì", "4p", "TEXT")

        engine.markDispatched(step85, balancedSettings, nowMs = 1_000L)
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step35, balancedSettings, true, false, true, nowMs = 4_000L).action
        )
    }

    @Test
    fun filtersNonNavigationUnknownNotifications() {
        val engine = NavigationThrottleEngine()
        val junk = ParsedNavigationStep(ManeuverType.UNKNOWN, null, "Đang tải", "", "FALLBACK")
        assertEquals(
            ThrottleAction.FILTERED,
            engine.evaluate(junk, balancedSettings, true, false, true, nowMs = 1_000L).action
        )
    }
}
