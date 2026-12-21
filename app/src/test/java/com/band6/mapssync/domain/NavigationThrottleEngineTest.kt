package com.band6.mapssync.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationThrottleEngineTest {

    private val settings = BridgeSettings()

    @Test
    fun blockWhenMissingPermissions() {
        val engine = NavigationThrottleEngine()
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        val decision = engine.evaluate(
            step = step,
            settings = settings,
            syncRunning = true,
            syncPaused = false,
            hasRequiredPermissions = false
        )
        assertEquals(ThrottleAction.BLOCKED, decision.action)
    }

    @Test
    fun filterWhenStoppedAtSameDistanceAndAllowWhenCrossingThreshold() {
        val engine = NavigationThrottleEngine()
        val step200 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        val step200Again = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        val step185 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 185, "Nguyễn Trãi", "8p", "TEXT")
        val step150 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 150, "Nguyễn Trãi", "7p", "TEXT")

        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step200, settings, true, false, true, nowMs = 1_000L).action
        )
        engine.markDispatched(step200, settings, nowMs = 1_000L)

        // Same distance (stopped at red light) -> always filtered
        assertEquals(
            ThrottleAction.FILTERED,
            engine.evaluate(step200Again, settings, true, false, true, nowMs = 20_000L).action
        )

        // Small drop inside same 200m bucket before 12s -> filtered
        assertEquals(
            ThrottleAction.FILTERED,
            engine.evaluate(step185, settings, true, false, true, nowMs = 5_000L).action
        )

        // 150m crosses into the new 150m bucket after cooldown -> allowed
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step150, settings, true, false, true, nowMs = 5_000L).action
        )
    }

    @Test
    fun remindWhenActivelyMovingCloserAfterTwelveSeconds() {
        val engine = NavigationThrottleEngine()
        val step150 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 150, "Mễ Trì", "5p", "TEXT")
        val step120 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 120, "Mễ Trì", "5p", "TEXT")

        engine.markDispatched(step150, settings, nowMs = 1_000L)
        // After 13s and moving closer (150m -> 120m) inside approach zone -> allowed to wake Band 6
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step120, settings, true, false, true, nowMs = 14_000L).action
        )
    }

    @Test
    fun alwaysAllowOffRouteAndArrive() {
        val engine = NavigationThrottleEngine()
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        engine.markDispatched(step, settings, nowMs = 1_000L)

        val offRoute = ParsedNavigationStep(ManeuverType.OFF_ROUTE, 85, "Tìm đường mới", "Lệch 85m", "TEXT")
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(offRoute, settings, true, false, true, nowMs = 1_500L).action
        )
    }
}
