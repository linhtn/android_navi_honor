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

    @Test
    fun extractsRealStreetFromTitleWhenTextIsOnlyArrivalEta() {
        val step = GoogleMapsParser.parse(
            RawMapNotification(
                title = "200 m · Rẽ phải vào Đ. Mễ Trì",
                text = "Đến nơi lúc 8:15",
                subText = ""
            )
        )
        assertEquals(ManeuverType.TURN_RIGHT, step.maneuver)
        assertEquals(200, step.distanceMeters)
        assertEquals("Đ. Mễ Trì", step.streetName)
        assertEquals("Đến nơi lúc 8:15", step.etaText)
    }

    @Test
    fun fullTripEndToEndSimulationZeroMissedTurnsZeroSpamAndSafeBand6Layout() {
        val engine = NavigationThrottleEngine()
        val settings = BridgeSettings(alertPacing = AlertPacing.PASS_THROUGH)

        val stream = listOf(
            // (timestampMs, notification, expectedAction)
            1_000L to RawMapNotification("Bắt đầu", "Đi thẳng theo Đ. Phạm Hùng", "12 phút") to ThrottleAction.ALLOW,
            2_000L to RawMapNotification("500 m", "Đi thẳng theo Đ. Phạm Hùng", "12 phút") to ThrottleAction.ALLOW,
            5_000L to RawMapNotification("500 m", "Đi thẳng theo Đ. Phạm Hùng", "12 phút") to ThrottleAction.FILTERED, // red light duplicate
            8_000L to RawMapNotification("200 m · Rẽ phải vào Đ. Mễ Trì", "Đến nơi lúc 8:15") to ThrottleAction.ALLOW,
            11_000L to RawMapNotification("200 m · Rẽ phải vào Đ. Mễ Trì", "Đến nơi lúc 8:15") to ThrottleAction.FILTERED, // duplicate
            14_000L to RawMapNotification("150 m · Rẽ phải vào Đ. Mễ Trì", "Đến nơi lúc 8:15") to ThrottleAction.ALLOW,
            17_000L to RawMapNotification("100 m · Rẽ phải vào Đ. Mễ Trì", "Đến nơi lúc 8:15") to ThrottleAction.ALLOW,
            19_000L to RawMapNotification("50 m · Rẽ phải vào Đ. Mễ Trì", "Đến nơi lúc 8:15") to ThrottleAction.ALLOW,
            23_000L to RawMapNotification("300 m", "Rẽ trái vào Đ. Nguyễn Trãi", "8 phút") to ThrottleAction.ALLOW,
            26_000L to RawMapNotification("150 m · Vòng ngược lại", "Đến nơi lúc 8:15") to ThrottleAction.ALLOW,
            29_000L to RawMapNotification("Đang tìm đường mới...", "Chệch lộ trình") to ThrottleAction.ALLOW,
            34_000L to RawMapNotification("Đã đến nơi", "Điểm đến ở bên phải") to ThrottleAction.ALLOW
        )

        var pushed = 0
        var filtered = 0
        stream.forEach { (pair, expected) ->
            val (ts, raw) = pair
            val parsed = GoogleMapsParser.parse(raw)
            val decision = engine.evaluate(
                step = parsed,
                settings = settings,
                syncRunning = true,
                syncPaused = false,
                hasRequiredPermissions = true,
                nowMs = ts
            )
            assertEquals("Failed at ts=$ts raw=${raw.title}/${raw.text}: ${decision.reason}", expected, decision.action)
            if (decision.action == ThrottleAction.ALLOW) {
                engine.markDispatched(parsed, settings, ts)
                val payload = Band6Formatter.format(parsed, settings)
                assertEquals("Title too long: '${payload.title}'", true, payload.title.length <= 10)
                assertEquals("Broken glyph found in '${payload.body}'", false, payload.body.contains("◄") || payload.body.contains("┏"))
                pushed++
            } else if (decision.action == ThrottleAction.FILTERED) {
                filtered++
            }
        }
        assertEquals(10, pushed)
        assertEquals(2, filtered)
    }

    @Test
    fun regressionTestForRealPhucXaScreenshotLogs() {
        val engine = NavigationThrottleEngine()
        val settings = BridgeSettings(alertPacing = AlertPacing.PASS_THROUGH)

        // 1. "Đang định tuyến lại..." MUST be parsed as OFF_ROUTE and ALLOWED
        val rerouteRaw = RawMapNotification("Đang định tuyến lại...", "Đến nơi lúc", "")
        val rerouteStep = GoogleMapsParser.parse(rerouteRaw)
        assertEquals(ManeuverType.OFF_ROUTE, rerouteStep.maneuver)
        assertEquals("", rerouteStep.etaText)
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(rerouteStep, settings, true, false, true, 1_000L).action)
        engine.markDispatched(rerouteStep, settings, 1_000L)

        // 2. "Hướng về Phúc Xá Mới" MUST be parsed as STRAIGHT and ALLOWED
        val headTowardRaw = RawMapNotification("Hướng về Phúc Xá Mới", "Đến nơi lúc 20:43", "")
        val headStep = GoogleMapsParser.parse(headTowardRaw)
        assertEquals(ManeuverType.STRAIGHT, headStep.maneuver)
        assertEquals("Phúc Xá Mới", headStep.streetName)
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(headStep, settings, true, false, true, 2_000L).action)
        engine.markDispatched(headStep, settings, 2_000L)

        // 3. "57 P. Phúc Xá" with ETA "Đến nơi lúc 20:43" MUST NOT be dropped as non-navigation
        val destAddrRaw = RawMapNotification("57 P. Phúc Xá", "Đến nơi lúc 20:43", "")
        val destStep = GoogleMapsParser.parse(destAddrRaw)
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(destStep, settings, true, false, true, 3_000L).action)
        engine.markDispatched(destStep, settings, 3_000L)

        // 4. Same "về hướng P. Phúc Xá" (null distance) after 35s silence MUST refresh
        val turnRaw = RawMapNotification("Rẽ trái về hướng P. Phúc Xá", "Đến nơi lúc 20:43", "")
        val turnStep = GoogleMapsParser.parse(turnRaw)
        assertEquals(ManeuverType.TURN_LEFT, turnStep.maneuver)
        assertEquals("P. Phúc Xá", turnStep.streetName)
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(turnStep, settings, true, false, true, 4_000L).action)
        engine.markDispatched(turnStep, settings, 4_000L)
        assertEquals(ThrottleAction.ALLOW, engine.evaluate(turnStep, settings, true, false, true, 40_000L).action)
    }

    @Test
    fun parsesNgoacNhapAndRoundaboutExitFromHanoiDebugLog() {
        val ngoat = GoogleMapsParser.parse(RawMapNotification("700 m · Ngoặt phải vào Đội Cấn", "", "Đến nơi lúc 7:35"))
        assertEquals(ManeuverType.TURN_RIGHT, ngoat.maneuver)
        assertEquals(700, ngoat.distanceMeters)
        assertEquals("Đội Cấn", ngoat.streetName)

        val nhap = GoogleMapsParser.parse(RawMapNotification("60 m · Nhập vào Đ. Võ Chí Công", "", "Đến nơi lúc 7:37"))
        assertEquals(ManeuverType.STRAIGHT, nhap.maneuver)
        assertEquals(60, nhap.distanceMeters)
        assertEquals("Đ. Võ Chí Công", nhap.streetName)

        val exitRb = GoogleMapsParser.parse(RawMapNotification("Ra khỏi vòng xuyến, vào Hoàng Quốc Việt", "", "Đến nơi lúc 7:35"))
        assertEquals(ManeuverType.ROUNDABOUT, exitRb.maneuver)
        assertEquals("Hoàng Quốc Việt", exitRb.streetName)
    }

    @Test
    fun parsesDangDenArrivalAndHuongDenFromDec2026HanoiLog() {
        val arriving = GoogleMapsParser.parse(RawMapNotification("Đang đến", "Nhà riêng", ""))
        assertEquals(ManeuverType.ARRIVE, arriving.maneuver)
        assertEquals("Nhà riêng", arriving.streetName)
        assertEquals("TEXT", arriving.source)

        val headTo = GoogleMapsParser.parse(
            RawMapNotification("Ra khỏi bãi đỗ xe và hướng đến P. Nguyễn Khắc Nhu", "", "Đến nơi lúc 20:49")
        )
        assertEquals(ManeuverType.STRAIGHT, headTo.maneuver)
        assertEquals("TEXT", headTo.source)
    }

    @Test
    fun cleansChechSangBenPhaiAndDeVaoPrefixes() {
        val chech = GoogleMapsParser.parse(
            RawMapNotification("240 m · Chếch sang bên phải về hướng Tràng Tiền", "", "Đến nơi lúc 18:17")
        )
        assertEquals(ManeuverType.SLIGHT_RIGHT, chech.maneuver)
        assertEquals("Tràng Tiền", chech.streetName)

        val deVao = GoogleMapsParser.parse(
            RawMapNotification("60 m · Rẽ trái để vào Đ. Trần Khánh Dư", "", "Đến nơi lúc 18:19")
        )
        assertEquals(ManeuverType.TURN_LEFT, deVao.maneuver)
        assertEquals("Đ. Trần Khánh Dư", deVao.streetName)
    }
}
