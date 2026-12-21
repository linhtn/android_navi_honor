package com.band6.gnav.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Band6FormatterAndDispatcherTest {

    @Test
    fun titleNeverExceedsTenCharsAndUsesCrispArrows() {
        val settings = GNavSettings(displayStyle = DisplayStyle.SIMPLE_CLEAR)
        val prepare = Band6Formatter.format(ManeuverType.TURN_RIGHT, 150, "Đường Nguyễn Trãi", 8, null, settings)
        assertTrue("Title too long: ${prepare.title}", prepare.title.length <= 10)
        assertTrue(prepare.body.contains("CHUẨN BỊ"))
        assertFalse(prepare.body.contains("◄"))

        val urgent = Band6Formatter.format(ManeuverType.TURN_LEFT, 35, "Đường số 11", 5, null, settings)
        assertTrue("Title too long: ${urgent.title}", urgent.title.length <= 10)
        assertTrue(urgent.body.contains("RẼ NGAY!"))
        assertTrue(urgent.body.contains("Đ. số 11"))
    }

    @Test
    fun stripDiacriticsWorksWhenEnabled() {
        val settings = GNavSettings(stripDiacritics = true)
        val payload = Band6Formatter.format(ManeuverType.TURN_LEFT, 120, "Đường Mễ Trì", 4, null, settings)
        assertFalse(payload.body.contains("Đ"))
        assertFalse(payload.body.contains("Ễ"))
        assertTrue(payload.body.contains("Me Tri"))
    }

    @Test
    fun continuousDispatcherPushesStepsAndRespectsCooldown() {
        val dispatcher = TurnAlertDispatcher()
        val settings = GNavSettings(continuousMode = true, cooldownSeconds = 4)

        val d1 = dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 220, false, false, settings, nowMs = 0L)
        assertTrue(d1.shouldPush)
        dispatcher.markDispatched(1, 220, false, false, settings, nowMs = 0L)

        // Within cooldown -> filtered
        val d2 = dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 195, false, false, settings, nowMs = 2_000L)
        assertFalse(d2.shouldPush)

        // After cooldown & crossed bucket -> allowed
        val d3 = dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 195, false, false, settings, nowMs = 5_000L)
        assertTrue(d3.shouldPush)
        dispatcher.markDispatched(1, 195, false, false, settings, nowMs = 5_000L)

        // Same distance wake-up after 8s inside <=150m
        val d4 = dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 120, false, false, settings, nowMs = 10_000L)
        assertTrue(d4.shouldPush)
        dispatcher.markDispatched(1, 120, false, false, settings, nowMs = 10_000L)

        val d5 = dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 118, false, false, settings, nowMs = 19_000L)
        assertTrue(d5.shouldPush)
    }

    @Test
    fun milestoneModeSkipsNonMilestoneDistances() {
        val dispatcher = TurnAlertDispatcher()
        val settings = GNavSettings(
            continuousMode = false,
            cooldownSeconds = 3,
            milestonesMeters = listOf(300, 100, 50)
        )

        val d1 = dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 280, false, false, settings, nowMs = 0L)
        assertTrue(d1.shouldPush)
        dispatcher.markDispatched(1, 280, false, false, settings, nowMs = 0L)

        val d2 = dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 180, false, false, settings, nowMs = 10_000L)
        assertFalse(d2.shouldPush)

        val d3 = dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 95, false, false, settings, nowMs = 15_000L)
        assertTrue(d3.shouldPush)
    }
}
