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
    fun filterSpamWithinSameThresholdBucket() {
        val engine = NavigationThrottleEngine()
        val step200 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        val step185 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 185, "Nguyễn Trãi", "8p", "TEXT")
        val step100 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 100, "Nguyễn Trãi", "7p", "TEXT")

        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step200, settings, true, false, true, nowMs = 1_000L).action
        )
        engine.markDispatched(step200, settings, nowMs = 1_000L)

        // 185m is still in the 200m bucket -> filtered
        assertEquals(
            ThrottleAction.FILTERED,
            engine.evaluate(step185, settings, true, false, true, nowMs = 5_000L).action
        )

        // 100m crosses into the next bucket after cooldown -> allowed
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step100, settings, true, false, true, nowMs = 5_000L).action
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
