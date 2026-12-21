package com.band6.mapssync.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationThrottleEngineTest {

    private val milestoneSettings = BridgeSettings(continuousMode = false, minCooldownSeconds = 3)
    private val continuousSettings = BridgeSettings(continuousMode = true, minCooldownSeconds = 2)

    @Test
    fun blockWhenMissingPermissions() {
        val engine = NavigationThrottleEngine()
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        val decision = engine.evaluate(
            step = step,
            settings = continuousSettings,
            syncRunning = true,
            syncPaused = false,
            hasRequiredPermissions = false
        )
        assertEquals(ThrottleAction.BLOCKED, decision.action)
    }

    @Test
    fun continuousModePushesEveryDistanceChangeAfterCooldown() {
        val engine = NavigationThrottleEngine()
        val step200 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Mễ Trì", "5p", "TEXT")
        val step180 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 180, "Mễ Trì", "5p", "TEXT")
        val step150 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 150, "Mễ Trì", "4p", "TEXT")

        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step200, continuousSettings, true, false, true, nowMs = 1_000L).action
        )
        engine.markDispatched(step200, continuousSettings, nowMs = 1_000L)

        // Too soon (< 2s) -> filtered
        assertEquals(
            ThrottleAction.FILTERED,
            engine.evaluate(step180, continuousSettings, true, false, true, nowMs = 2_000L).action
        )

        // 2.5s later with new distance -> ALLOWED even inside same 200m bucket
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step180, continuousSettings, true, false, true, nowMs = 3_500L).action
        )
        engine.markDispatched(step180, continuousSettings, nowMs = 3_500L)

        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step150, continuousSettings, true, false, true, nowMs = 6_000L).action
        )
    }

    @Test
    fun continuousModeRemindsSameDistanceUpToTwiceInApproachZone() {
        val engine = NavigationThrottleEngine()
        val step150 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 150, "Mễ Trì", "5p", "TEXT")

        engine.markDispatched(step150, continuousSettings, nowMs = 1_000L)

        // Same 150m after 9s -> allowed (repeat 1/2)
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step150, continuousSettings, true, false, true, nowMs = 10_000L).action
        )
        engine.markDispatched(step150, continuousSettings, nowMs = 10_000L)

        // Same 150m after another 9s -> allowed (repeat 2/2)
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step150, continuousSettings, true, false, true, nowMs = 19_000L).action
        )
        engine.markDispatched(step150, continuousSettings, nowMs = 19_000L)

        // 3rd repeat while stopped at red light -> filtered
        assertEquals(
            ThrottleAction.FILTERED,
            engine.evaluate(step150, continuousSettings, true, false, true, nowMs = 30_000L).action
        )
    }

    @Test
    fun milestoneModeFiltersWithinSameThresholdBucket() {
        val engine = NavigationThrottleEngine()
        val step200 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        val step185 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 185, "Nguyễn Trãi", "8p", "TEXT")
        val step150 = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 150, "Nguyễn Trãi", "7p", "TEXT")

        engine.markDispatched(step200, milestoneSettings, nowMs = 1_000L)

        assertEquals(
            ThrottleAction.FILTERED,
            engine.evaluate(step185, milestoneSettings, true, false, true, nowMs = 5_000L).action
        )
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(step150, milestoneSettings, true, false, true, nowMs = 5_000L).action
        )
    }

    @Test
    fun alwaysAllowOffRouteAndArrive() {
        val engine = NavigationThrottleEngine()
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 200, "Nguyễn Trãi", "8p", "TEXT")
        engine.markDispatched(step, continuousSettings, nowMs = 1_000L)

        val offRoute = ParsedNavigationStep(ManeuverType.OFF_ROUTE, 85, "Tìm đường mới", "Lệch 85m", "TEXT")
        assertEquals(
            ThrottleAction.ALLOW,
            engine.evaluate(offRoute, continuousSettings, true, false, true, nowMs = 1_200L).action
        )
    }
}
