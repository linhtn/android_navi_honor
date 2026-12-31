package com.band6.mapssync.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationThrottleEngineTest {

    private val passThroughSettings = BridgeSettings(alertPacing = AlertPacing.PASS_THROUGH, minCooldownSeconds = 2)
    private val balancedSettings = BridgeSettings(alertPacing = AlertPacing.BALANCED, minCooldownSeconds = 6)
    private val minimalSettings = BridgeSettings(alertPacing = AlertPacing.MINIMAL, minCooldownSeconds = 6)
    private val frequentSettings = BridgeSettings(alertPacing = AlertPacing.FREQUENT, minCooldownSeconds = 4)
    private val customSettings = BridgeSettings(alertPacing = AlertPacing.CUSTOM, minCooldownSeconds = 3)

    @Test
    fun passThroughForwardsSpacedUpdatesAndStopsMillisecondBursts() {
        val engine = NavigationThrottleEngine()
        val s200 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Mễ Trì", "5p", "TEXT")
        val s150 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 150, "Mễ Trì", "5p", "TEXT")
        val s100 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 100, "Mễ Trì", "4p", "TEXT")
        val s90 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 90, "Mễ Trì", "4p", "TEXT")
        val s50 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 50, "Mễ Trì", "4p", "TEXT")

        assertEquals(ThrottleAction.ALLOW, engine.evaluate(s200, passThroughSettings, true, false, true, nowMs = 1_000L).action)
        engine.markDispatched(s200, passThroughSettings, nowMs = 1_000L)

        // Exact duplicate inside 10s -> filtered
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(s200, passThroughSettings, true, false, true, nowMs = 6_000L).action)

        // Google Maps steps to 150m after 3s -> ALLOWED immediately
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(s150, passThroughSettings, true, false, true, nowMs = 4_000L).action)
        engine.markDispatched(s150, passThroughSettings, nowMs = 4_000L)

        // 100m after 2s -> ALLOWED
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(s100, passThroughSettings, true, false, true, nowMs = 6_000L).action)
        engine.markDispatched(s100, passThroughSettings, nowMs = 6_000L)

        // Millisecond backlog burst (100m -> 90m in 5ms!) -> FILTERED so Huawei Health doesn't choke!
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(s90, passThroughSettings, true, false, true, nowMs = 6_005L).action)

        // 50m after 1.5s -> ALLOWED
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(s50, passThroughSettings, true, false, true, nowMs = 7_500L).action)
    }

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
    fun balancedPacingMatchesGoogleMapsRounding200_100_50() {
        val engine = NavigationThrottleEngine()
        val step200 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Mễ Trì", "5p", "TEXT")
        val step150 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 150, "Mễ Trì", "5p", "TEXT")
        val step100 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 100, "Mễ Trì", "4p", "TEXT")
        val step50 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 50, "Mễ Trì", "4p", "TEXT")

        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step200, balancedSettings, true, false, true, nowMs = 1_000L).action)
        engine.markDispatched(step200, balancedSettings, nowMs = 1_000L)

        // 150m is inside 200m bucket -> filtered
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(step150, balancedSettings, true, false, true, nowMs = 5_000L).action)

        // 100m MUST fire even if only 4s elapsed (< 6s cooldown) because <= 100m is critical approach
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step100, balancedSettings, true, false, true, nowMs = 5_000L).action)
        engine.markDispatched(step100, balancedSettings, nowMs = 5_000L)

        // 100m repeat at red light in BALANCED -> filtered
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(step100, balancedSettings, true, false, true, nowMs = 25_000L).action)

        // 50m MUST fire immediately even 3s after 100m
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step50, balancedSettings, true, false, true, nowMs = 8_000L).action)
    }

    @Test
    fun minimalPacingAlertsAt150mAnd50m() {
        val engine = NavigationThrottleEngine()
        val step150 = ParsedNavigationStep(ManeuverType.TURN_LEFT, 150, "Láng", "5p", "TEXT")
        val step100 = ParsedNavigationStep(ManeuverType.TURN_LEFT, 100, "Láng", "5p", "TEXT")
        val step50 = ParsedNavigationStep(ManeuverType.TURN_LEFT, 50, "Láng", "4p", "TEXT")

        engine.markDispatched(step150, minimalSettings, nowMs = 1_000L)
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(step100, minimalSettings, true, false, true, nowMs = 15_000L).action)
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step50, minimalSettings, true, false, true, nowMs = 20_000L).action)
    }

    @Test
    fun straightSegmentAlertsOnlyOnce() {
        val engine = NavigationThrottleEngine()
        val s600 = ParsedNavigationStep(ManeuverType.STRAIGHT, 600, "Phạm Hùng", "8p", "TEXT")
        val s300 = ParsedNavigationStep(ManeuverType.STRAIGHT, 300, "Phạm Hùng", "7p", "TEXT")
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(s600, frequentSettings, true, false, true, nowMs = 1_000L).action)
        engine.markDispatched(s600, frequentSettings, nowMs = 1_000L)
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(s300, frequentSettings, true, false, true, nowMs = 15_000L).action)
    }

    @Test
    fun frequentPacingAllowsOneWakeRepeatInside120m() {
        val engine = NavigationThrottleEngine()
        val step100 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 100, "Mễ Trì", "5p", "TEXT")

        engine.markDispatched(step100, frequentSettings, nowMs = 1_000L)
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(step100, frequentSettings, true, false, true, nowMs = 12_000L).action)
        engine.markDispatched(step100, frequentSettings, nowMs = 12_000L)
        assertEquals(ThrottleAction.FILTERED, engine.evaluate(step100, frequentSettings, true, false, true, nowMs = 26_000L).action)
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
    fun filtersNonNavigationUnknownNotifications() {
        val engine = NavigationThrottleEngine()
        val junk = ParsedNavigationStep(ManeuverType.UNKNOWN, null, "Đang tải", "", "FALLBACK")
        assertEquals(
            ThrottleAction.FILTERED,
            engine.evaluate(junk, balancedSettings, true, false, true, nowMs = 1_000L).action
        )
    }

    @Test
    fun dropsStaleBacklogTurnsButStillAllowsArrive() {
        val engine = NavigationThrottleEngine()
        val staleTurn = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 400, "P. Trấn Vũ", "Tới 18:39", "TEXT")
        val decision = engine.evaluate(
            step = staleTurn,
            settings = passThroughSettings,
            syncRunning = true,
            syncPaused = false,
            hasRequiredPermissions = true,
            nowMs = 100_000L,
            lagMs = 661_075L
        )
        assertEquals(ThrottleAction.FILTERED, decision.action)

        val arrive = ParsedNavigationStep(ManeuverType.ARRIVE, null, "Nhà riêng", "", "TEXT")
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(arrive, passThroughSettings, true, false, true, nowMs = 100_000L, lagMs = 491_755L).action
        )
    }
}
