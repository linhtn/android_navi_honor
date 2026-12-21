package com.band6.gnav.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class OsrmRouteParserTest {

    @Test
    fun parsesMultiStepRouteAndManeuvers() {
        val json = """
        {
          "code": "Ok",
          "routes": [
            {
              "distance": 1200.5,
              "duration": 240.0,
              "geometry": {
                "type": "LineString",
                "coordinates": [[105.8500, 21.0280], [105.8520, 21.0280], [105.8520, 21.0300]]
              },
              "legs": [
                {
                  "summary": "Đường Lê Thái Tổ",
                  "steps": [
                    {
                      "name": "Lê Thái Tổ",
                      "distance": 220.0,
                      "duration": 40.0,
                      "maneuver": { "type": "depart", "location": [105.8500, 21.0280] },
                      "geometry": { "type": "LineString", "coordinates": [[105.8500, 21.0280], [105.8520, 21.0280]] }
                    },
                    {
                      "name": "Đinh Tiên Hoàng",
                      "distance": 300.0,
                      "duration": 60.0,
                      "maneuver": { "type": "turn", "modifier": "right", "location": [105.8520, 21.0280] },
                      "geometry": { "type": "LineString", "coordinates": [[105.8520, 21.0280], [105.8520, 21.0290]] }
                    },
                    {
                      "name": "Ngã tư Tràng Tiền",
                      "distance": 200.0,
                      "duration": 45.0,
                      "maneuver": { "type": "roundabout", "exit": 2, "location": [105.8520, 21.0290] },
                      "geometry": { "type": "LineString", "coordinates": [[105.8520, 21.0290], [105.8520, 21.0295]] }
                    },
                    {
                      "name": "Quay đầu Mễ Trì",
                      "distance": 180.0,
                      "duration": 45.0,
                      "maneuver": { "type": "turn", "modifier": "uturn", "location": [105.8520, 21.0295] },
                      "geometry": { "type": "LineString", "coordinates": [[105.8520, 21.0295], [105.8520, 21.0298]] }
                    },
                    {
                      "name": "Lê Lợi",
                      "distance": 300.5,
                      "duration": 50.0,
                      "maneuver": { "type": "turn", "modifier": "slight left", "location": [105.8520, 21.0298] },
                      "geometry": { "type": "LineString", "coordinates": [[105.8520, 21.0298], [105.8520, 21.0300]] }
                    },
                    {
                      "name": "",
                      "distance": 0.0,
                      "duration": 0.0,
                      "maneuver": { "type": "arrive", "location": [105.8520, 21.0300] },
                      "geometry": { "type": "LineString", "coordinates": [[105.8520, 21.0300]] }
                    }
                  ]
                }
              ]
            }
          ]
        }
        """.trimIndent()

        val routes = OsrmRouteParser.parseRoutes(json)
        assertEquals(1, routes.size)
        val steps = routes[0].steps
        assertEquals(6, steps.size)
        assertEquals(ManeuverType.START, steps[0].maneuver)
        assertEquals(ManeuverType.TURN_RIGHT, steps[1].maneuver)
        assertEquals("Đinh Tiên Hoàng", steps[1].streetName)
        assertEquals(ManeuverType.ROUNDABOUT, steps[2].maneuver)
        assertEquals(2, steps[2].roundaboutExit)
        assertEquals(ManeuverType.U_TURN, steps[3].maneuver)
        assertEquals(ManeuverType.SLIGHT_LEFT, steps[4].maneuver)
        assertEquals(ManeuverType.ARRIVE, steps[5].maneuver)
        assertEquals("Điểm đến", steps[5].streetName)
    }

    @Test(expected = IllegalArgumentException::class)
    fun throwsOnOsrmErrorCode() {
        OsrmRouteParser.parseRoutes("""{"code":"NoRoute","message":"Impossible route"}""")
    }
}
