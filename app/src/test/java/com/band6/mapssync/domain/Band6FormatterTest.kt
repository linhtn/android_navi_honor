package com.band6.mapssync.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Band6FormatterTest {

    @Test
    fun formatPrepareStageWithoutBrokenBoxChars() {
        val step = ParsedNavigationStep(ManeuverType.TURN_LEFT, 150, "Đ. Mễ Trì", "8 phút · 2,4 km", "TEXT")
        val payload = Band6Formatter.format(step, BridgeSettings(displayStyle = DisplayStyle.SIMPLE_CLEAR))

        assertEquals("150m TRÁI", payload.title)
        assertTrue(payload.title.length <= 10)
        assertTrue(payload.body.contains("CHUẨN BỊ"))
        assertTrue(payload.body.contains("RẼ TRÁI"))
        assertTrue(payload.body.contains("Đ. Mễ Trì"))
        assertFalse(payload.body.contains("◄"))
        assertFalse(payload.body.contains("┏"))
    }

    @Test
    fun formatTurnNowStageUnderFiftyMeters() {
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 30, "Đ. Nguyễn Trãi", "4 phút", "TEXT")
        val payload = Band6Formatter.format(step, BridgeSettings(displayStyle = DisplayStyle.SIMPLE_CLEAR))

        assertEquals("30m PHẢI!", payload.title)
        assertTrue(payload.title.length <= 10)
        assertTrue(payload.body.contains("RẼ NGAY!"))
        assertEquals("RẼ NGAY", payload.urgencyBadge)
        assertEquals(UrgencyLevel.URGENT, payload.urgency)
    }

    @Test
    fun formatCompactAsciiAndStripVietnamese() {
        val step = ParsedNavigationStep(ManeuverType.TURN_LEFT, 150, "Đ. Cách Mạng T8", "4 phút", "TEXT")
        val payload = Band6Formatter.format(
            step,
            BridgeSettings(displayStyle = DisplayStyle.COMPACT_ASCII, stripDiacritics = true)
        )

        assertEquals("150m TRAI", payload.title)
        assertTrue(payload.body.contains("<<< CB RE TRAI"))
        assertTrue(payload.body.contains("D. Cach Mang T8"))
    }

    @Test
    fun formatUltraShortStyle() {
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 100, "Nguyễn Huệ", "3 phút", "TEXT")
        val payload = Band6Formatter.format(step, BridgeSettings(displayStyle = DisplayStyle.ULTRA_SHORT))

        assertEquals("100m PHẢI", payload.title)
        assertEquals("→→ RẼ PHẢI\nNguyễn Huệ", payload.body)
    }
}
