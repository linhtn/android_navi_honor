package com.band6.gnav.domain

import com.band6.gnav.data.OsrmRoutingClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValhallaRouteParserTest {

    private val samplePoly6 = "_imbg@_hq{hE?_|Bo}@?g^?g^?"

    @Test
    fun decodesPolyline6CoordinatesAccurately() {
        val pts = ValhallaRouteParser.decodePolyline6(samplePoly6)
        assertEquals(5, pts.size)
        assertEquals(21.0280, pts[0].lat, 0.00001)
        assertEquals(105.8500, pts[0].lng, 0.00001)
        assertEquals(21.0280, pts[1].lat, 0.00001)
        assertEquals(105.8520, pts[1].lng, 0.00001)
        assertEquals(21.0300, pts[4].lat, 0.00001)
        assertEquals(105.8520, pts[4].lng, 0.00001)
    }

    @Test
    fun parsesPrimaryAndAlternateTripsWithVietnameseStreets() {
        val json = """
        {
          "trip": {
            "summary": { "length": 0.43, "time": 65.0 },
            "legs": [
              {
                "shape": "$samplePoly6",
                "maneuvers": [
                  {
                    "type": 1,
                    "length": 0.207,
                    "time": 30.0,
                    "street_names": ["Đường Lê Thái Tổ"],
                    "begin_shape_index": 0,
                    "end_shape_index": 1
                  },
                  {
                    "type": 10,
                    "length": 0.111,
                    "time": 18.0,
                    "street_names": ["Đường Đinh Tiên Hoàng"],
                    "begin_shape_index": 1,
                    "end_shape_index": 2
                  },
                  {
                    "type": 26,
                    "length": 0.056,
                    "time": 8.0,
                    "roundabout_exit_count": 2,
                    "street_names": ["Quảng trường Đông Kinh Nghĩa Thục"],
                    "begin_shape_index": 2,
                    "end_shape_index": 3
                  },
                  {
                    "type": 13,
                    "length": 0.056,
                    "time": 9.0,
                    "begin_street_names": ["Đường Cầu Gỗ"],
                    "begin_shape_index": 3,
                    "end_shape_index": 4
                  },
                  {
                    "type": 16,
                    "length": 0.0,
                    "time": 0.0,
                    "street_names": ["Hàng Bè"],
                    "begin_shape_index": 4,
                    "end_shape_index": 4
                  },
                  {
                    "type": 4,
                    "length": 0.0,
                    "time": 0.0,
                    "begin_shape_index": 4,
                    "end_shape_index": 4
                  }
                ]
              }
            ]
          },
          "alternates": [
            {
              "trip": {
                "summary": { "length": 0.52, "time": 78.0 },
                "legs": [
                  {
                    "shape": "$samplePoly6",
                    "maneuvers": [
                      {
                        "type": 1,
                        "length": 0.52,
                        "time": 78.0,
                        "street_names": ["Đường Hàng Đào"],
                        "begin_shape_index": 0,
                        "end_shape_index": 4
                      },
                      {
                        "type": 4,
                        "length": 0.0,
                        "time": 0.0,
                        "begin_shape_index": 4,
                        "end_shape_index": 4
                      }
                    ]
                  }
                ]
              }
            }
          ]
        }
        """.trimIndent()

        val routes = ValhallaRouteParser.parseRoutes(json)
        assertEquals(2, routes.size)

        val primary = routes[0]
        assertEquals(430.0, primary.totalDistanceMeters, 0.5)
        assertEquals(6, primary.steps.size)
        assertEquals(ManeuverType.START, primary.steps[0].maneuver)
        assertEquals(ManeuverType.TURN_RIGHT, primary.steps[1].maneuver)
        assertEquals("Đường Đinh Tiên Hoàng", primary.steps[1].streetName)
        assertEquals(ManeuverType.ROUNDABOUT, primary.steps[2].maneuver)
        assertEquals(2, primary.steps[2].roundaboutExit)
        assertEquals(ManeuverType.U_TURN, primary.steps[3].maneuver)
        assertEquals("Đường Cầu Gỗ", primary.steps[3].streetName)
        assertEquals(ManeuverType.SLIGHT_LEFT, primary.steps[4].maneuver)
        assertEquals(ManeuverType.ARRIVE, primary.steps[5].maneuver)
        assertEquals("Điểm đến", primary.steps[5].streetName)

        // Ensure GpsNavigationEngine tracks upcoming turn on a Valhalla route properly
        val engine = GpsNavigationEngine(primary)
        val progress = engine.update(LatLng(21.0280, 105.8510))
        assertEquals(0, progress.currentStepIndex)
        assertEquals(ManeuverType.TURN_RIGHT, progress.nextStep?.maneuver)
        assertEquals("Đường Đinh Tiên Hoàng", progress.nextStep?.streetName)
        assertTrue("Expected ~104m remaining, got ${progress.distanceToNextManeuverMeters}", progress.distanceToNextManeuverMeters in 95..115)
        assertFalse(progress.arrived)
    }

    @Test
    fun meaningfulAlternateFilterAcceptsDivergingRouteAndRejectsDuplicatesOrHugeDetours() {
        val primary = NavRoute(
            id = 0,
            summary = "Đường A",
            totalDistanceMeters = 3000.0,
            totalDurationSeconds = 540.0,
            geometry = listOf(
                LatLng(21.0280, 105.8500),
                LatLng(21.0280, 105.8600),
                LatLng(21.0280, 105.8700)
            ),
            steps = emptyList()
        )
        val sameRoute = primary.copy(id = 1)
        val divergingAlt = primary.copy(
            id = 1,
            summary = "Đường B",
            totalDistanceMeters = 3400.0,
            geometry = listOf(
                LatLng(21.0280, 105.8500),
                LatLng(21.0295, 105.8600), // ~167m north
                LatLng(21.0280, 105.8700)
            )
        )
        val hugeDetour = divergingAlt.copy(totalDistanceMeters = 4800.0) // > 1.45x

        assertFalse(OsrmRoutingClient.isMeaningfulAlternate(primary, sameRoute))
        assertTrue(OsrmRoutingClient.isMeaningfulAlternate(primary, divergingAlt))
        assertFalse(OsrmRoutingClient.isMeaningfulAlternate(primary, hugeDetour))
    }
}
