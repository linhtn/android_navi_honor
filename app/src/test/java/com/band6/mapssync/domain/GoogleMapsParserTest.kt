package com.band6.mapssync.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class GoogleMapsParserTest {

    @Test
    fun parseVietnameseTurnRight() {
        val step = GoogleMapsParser.parse(
            RawMapNotification(
                title = "150 m",
                text = "Rẽ phải vào Đường Nguyễn Trãi, Phường Bến Thành, Quận 1",
                subText = "8 phút · 2,4 km"
            )
        )
        assertEquals(ManeuverType.TURN_RIGHT, step.maneuver)
        assertEquals(150, step.distanceMeters)
        assertEquals("Nguyễn Trãi", step.streetName)
        assertEquals("TEXT", step.source)
    }

    @Test
    fun parseRealVietnameseUTurnPhrase() {
        val step = GoogleMapsParser.parse(
            RawMapNotification(
                title = "150 m · Vòng ngược lại",
                text = "Đến nơi lúc 7:58",
                subText = ""
            )
        )
        assertEquals(ManeuverType.U_TURN, step.maneuver)
        assertEquals(150, step.distanceMeters)
        assertEquals("Đến nơi lúc 7:58", step.etaText)
        assertEquals("TEXT", step.source)
    }

    @Test
    fun parseVietnameseRoundaboutWithExit() {
        val step = GoogleMapsParser.parse(
            RawMapNotification(
                title = "1,2 km",
                text = "Tại vòng xuyến, đi theo lối ra thứ 2 vào Đ. Lê Duẩn",
                subText = "5 phút"
            )
        )
        assertEquals(ManeuverType.ROUNDABOUT, step.maneuver)
        assertEquals(1200, step.distanceMeters)
        assertEquals(2, step.roundaboutExit)
    }

    @Test
    fun parseEnglishTurnLeftWithFeet() {
        val step = GoogleMapsParser.parse(
            RawMapNotification(
                title = "500 ft",
                text = "Turn left onto Main St",
                subText = "10 min"
            )
        )
        assertEquals(ManeuverType.TURN_LEFT, step.maneuver)
        assertEquals(152, step.distanceMeters)
    }

    @Test
    fun fallbackToIconHintWhenTextHasOnlyStreetName() {
        val step = GoogleMapsParser.parse(
            RawMapNotification(
                title = "200 m",
                text = "Đ. Mễ Trì",
                iconHint = ManeuverType.TURN_LEFT
            )
        )
        assertEquals(ManeuverType.TURN_LEFT, step.maneuver)
        assertEquals(200, step.distanceMeters)
        assertEquals("ICON_HINT", step.source)
    }

    @Test
    fun preserveNumberedStreetPrefix() {
        assertEquals("Đ. số 11", GoogleMapsParser.shortenStreetName("Đường số 11, Q.7"))
    }
}
