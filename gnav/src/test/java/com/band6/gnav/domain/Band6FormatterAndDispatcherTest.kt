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
    fun balancedPacingAlertsOnlyAtCleanMilestonesAndNoRedLightRepeats() {
        val dispatcher = TurnAlertDispatcher()
        val settings = GNavSettings(alertPacing = AlertPacing.BALANCED, cooldownSeconds = 6)

        // New upcoming turn at 220m (bucket 200) -> allowed
        assertTrue(dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 220, false, false, settings, nowMs = 0L).shouldPush)
        dispatcher.markDispatched(1, 220, false, false, settings, nowMs = 0L)

        // Intermediate distance 140m (still bucket 200) -> skipped
        assertFalse(dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 140, false, false, settings, nowMs = 15_000L).shouldPush)

        // Crossed 90m bucket within cooldown -> blocked
        assertFalse(dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 85, false, false, settings, nowMs = 3_000L).shouldPush)

        // Crossed 90m bucket after cooldown -> allowed
        assertTrue(dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 85, false, false, settings, nowMs = 7_000L).shouldPush)
        dispatcher.markDispatched(1, 85, false, false, settings, nowMs = 7_000L)

        // Red light wait at 82m (even after 20s) -> zero wake repeats in BALANCED
        assertFalse(dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 82, false, false, settings, nowMs = 27_000L).shouldPush)

        // Intermediate 65m -> skipped
        assertFalse(dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 65, false, false, settings, nowMs = 30_000L).shouldPush)

        // Crossed 35m bucket -> allowed
        assertTrue(dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 30, false, false, settings, nowMs = 35_000L).shouldPush)
    }

    @Test
    fun minimalPacingSkips90mAndAlertsOnlyAt150mAnd40m() {
        val dispatcher = TurnAlertDispatcher()
        val settings = GNavSettings(alertPacing = AlertPacing.MINIMAL, cooldownSeconds = 6)

        assertTrue(dispatcher.evaluate(1, ManeuverType.TURN_LEFT, 160, false, false, settings, nowMs = 0L).shouldPush)
        dispatcher.markDispatched(1, 160, false, false, settings, nowMs = 0L)

        // 90m stays inside 150m bucket -> skipped
        assertFalse(dispatcher.evaluate(1, ManeuverType.TURN_LEFT, 90, false, false, settings, nowMs = 15_000L).shouldPush)

        // 35m crosses 40m bucket -> allowed
        assertTrue(dispatcher.evaluate(1, ManeuverType.TURN_LEFT, 35, false, false, settings, nowMs = 25_000L).shouldPush)
    }

    @Test
    fun straightManeuverAlertsOnlyOncePerStep() {
        val dispatcher = TurnAlertDispatcher()
        val settings = GNavSettings(alertPacing = AlertPacing.FREQUENT, cooldownSeconds = 4)

        assertTrue(dispatcher.evaluate(1, ManeuverType.STRAIGHT, 600, false, false, settings, nowMs = 0L).shouldPush)
        dispatcher.markDispatched(1, 600, false, false, settings, nowMs = 0L)

        assertFalse(dispatcher.evaluate(1, ManeuverType.STRAIGHT, 300, false, false, settings, nowMs = 15_000L).shouldPush)
        assertFalse(dispatcher.evaluate(1, ManeuverType.STRAIGHT, 100, false, false, settings, nowMs = 30_000L).shouldPush)
    }

    @Test
    fun frequentPacingAllowsSingleWakeRepeatInside120m() {
        val dispatcher = TurnAlertDispatcher()
        val settings = GNavSettings(alertPacing = AlertPacing.FREQUENT, cooldownSeconds = 4)

        assertTrue(dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 95, false, false, settings, nowMs = 0L).shouldPush)
        dispatcher.markDispatched(1, 95, false, false, settings, nowMs = 0L)

        // After 10s at similar distance <= 120m -> 1st wake repeat allowed
        assertTrue(dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 92, false, false, settings, nowMs = 11_000L).shouldPush)
        dispatcher.markDispatched(1, 92, false, false, settings, nowMs = 11_000L)

        // 2nd wake repeat blocked (maxWakeRepeats = 1)
        assertFalse(dispatcher.evaluate(1, ManeuverType.TURN_RIGHT, 90, false, false, settings, nowMs = 25_000L).shouldPush)
    }
}
