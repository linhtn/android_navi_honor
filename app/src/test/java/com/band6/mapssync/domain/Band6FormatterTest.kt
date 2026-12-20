package com.band6.mapssync.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Band6FormatterTest {

    @Test
    fun formatBigMapArrowWithUncutTitle() {
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 150, "Đ. Nguyễn Trãi", "8 phút · 2,4 km", "TEXT")
        val payload = Band6Formatter.format(step, BridgeSettings(displayStyle = DisplayStyle.MAP_ARROW_BIG))

        assertEquals("150m PHẢI", payload.title)
        assertTrue("Title must fit Band 6 without truncation", payload.title.length <= 10)
        assertTrue(payload.body.contains("RẼ PHẢI"))
        assertTrue(payload.body.contains("┏━━━►"))
        assertTrue(payload.body.contains("Đ. Nguyễn Trãi"))
    }

    @Test
    fun formatUrgentTurnLeftWithinTenChars() {
        val step = ParsedNavigationStep(ManeuverType.TURN_LEFT, 30, "Đ. Cách Mạng T8", "4 phút", "TEXT")
        val payload = Band6Formatter.format(step, BridgeSettings(displayStyle = DisplayStyle.MAP_ARROW_BIG))

        assertEquals("30m TRÁI!", payload.title)
        assertTrue(payload.title.length <= 10)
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
        assertTrue(payload.body.contains("<<< RE TRAI"))
        assertTrue(payload.body.contains("D. Cach Mang T8"))
    }

    @Test
    fun formatUnicodeBoldStyle() {
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 100, "Nguyễn Huệ", "3 phút", "TEXT")
        val payload = Band6Formatter.format(step, BridgeSettings(displayStyle = DisplayStyle.UNICODE_BOLD))

        assertEquals("100m PHẢI", payload.title)
        assertTrue(payload.body.contains("→→→ RẼ PHẢI"))
    }
}
