package com.band6.mapssync.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class Band6FormatterTest {

    @Test
    fun formatCleanWithUrgentTurnNow() {
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 30, "Đ. Nguyễn Trãi", "8 phút · 2,4 km", "TEXT")
        val payload = Band6Formatter.format(step, BridgeSettings(displayStyle = DisplayStyle.CLEAN))

        assertEquals("30 m · Rẽ phải", payload.title)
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

        assertEquals("<<< Re trai 150m", payload.title)
        assertEquals("D. Cach Mang T8 · 4p", payload.body)
    }

    @Test
    fun formatUnicodeStyle() {
        val step = ParsedNavigationStep(ManeuverType.TURN_RIGHT, 100, "Nguyễn Huệ", "3 phút", "TEXT")
        val payload = Band6Formatter.format(step, BridgeSettings(displayStyle = DisplayStyle.UNICODE))

        assertEquals("→ 100m Rẽ phải", payload.title)
    }
}
