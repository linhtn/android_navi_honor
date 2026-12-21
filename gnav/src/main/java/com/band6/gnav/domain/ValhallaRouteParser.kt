package com.band6.gnav.domain

import org.json.JSONArray
import org.json.JSONObject

/**
 * Parses Valhalla /route JSON responses (including Polyline6 shapes & alternate trips).
 *
 * Valhalla uses 6-digit polyline precision (`1e-6`), and each maneuver carries
 * `begin_shape_index` / `end_shape_index` referencing the decoded leg geometry.
 */
object ValhallaRouteParser {

    fun parseRoutes(jsonString: String): List<NavRoute> {
        val root = JSONObject(jsonString)
        val results = mutableListOf<NavRoute>()

        root.optJSONObject("trip")?.let { trip ->
            parseTrip(trip, routeId = 0)?.let { results.add(it) }
        }

        val alternates = root.optJSONArray("alternates")
        if (alternates != null) {
            for (i in 0 until alternates.length()) {
                val altTrip = alternates.optJSONObject(i)?.optJSONObject("trip") ?: continue
                parseTrip(altTrip, routeId = results.size)?.let { results.add(it) }
            }
        }

        return results
    }

    private fun parseTrip(trip: JSONObject, routeId: Int): NavRoute? {
        val summaryObj = trip.optJSONObject("summary")
        val legsArr = trip.optJSONArray("legs") ?: return null
        if (legsArr.length() == 0) return null

        val allGeometry = mutableListOf<LatLng>()
        val steps = mutableListOf<RouteStep>()
        var totalDistMeters = (summaryObj?.optDouble("length", Double.NaN) ?: Double.NaN)
            .let { if (it.isNaN()) 0.0 else it * 1000.0 }
        var totalDurationSec = summaryObj?.optDouble("time", 0.0) ?: 0.0
        var stepIndex = 0

        for (lIdx in 0 until legsArr.length()) {
            val legObj = legsArr.optJSONObject(lIdx) ?: continue
            val shapeEncoded = legObj.optString("shape", "")
            val legPoints = decodePolyline6(shapeEncoded)
            if (legPoints.isEmpty()) continue

            val legOffset = allGeometry.size
            allGeometry.addAll(legPoints)

            val maneuversArr = legObj.optJSONArray("maneuvers") ?: continue
            for (mIdx in 0 until maneuversArr.length()) {
                val mObj = maneuversArr.optJSONObject(mIdx) ?: continue
                val typeCode = mObj.optInt("type", 0)
                val maneuver = mapManeuverType(typeCode)

                val beginRaw = mObj.optInt("begin_shape_index", 0)
                val endRaw = mObj.optInt("end_shape_index", beginRaw)
                val beginClamped = beginRaw.coerceIn(0, legPoints.lastIndex)
                val endClamped = endRaw.coerceIn(beginClamped, legPoints.lastIndex)

                val stepGeom = ArrayList<LatLng>(endClamped - beginClamped + 1)
                for (pIdx in beginClamped..endClamped) {
                    stepGeom.add(legPoints[pIdx])
                }
                val maneuverLocation = legPoints[beginClamped]

                val exitVal = if (mObj.has("roundabout_exit_count") && !mObj.isNull("roundabout_exit_count")) {
                    mObj.optInt("roundabout_exit_count").takeIf { it > 0 }
                } else {
                    null
                }

                val streetName = extractStreetName(mObj, maneuver)
                val lengthMeters = mObj.optDouble("length", 0.0) * 1000.0
                val timeSeconds = mObj.optDouble("time", 0.0)

                steps.add(
                    RouteStep(
                        index = stepIndex++,
                        maneuver = maneuver,
                        streetName = streetName,
                        distanceMeters = lengthMeters,
                        durationSeconds = timeSeconds,
                        maneuverLocation = maneuverLocation,
                        geometry = stepGeom.ifEmpty { listOf(maneuverLocation) },
                        roundaboutExit = exitVal
                    )
                )
            }

            if (legOffset == 0 && totalDistMeters <= 0.0) {
                totalDistMeters = legObj.optJSONObject("summary")?.optDouble("length", 0.0)?.times(1000.0) ?: 0.0
            }
            if (legOffset == 0 && totalDurationSec <= 0.0) {
                totalDurationSec = legObj.optJSONObject("summary")?.optDouble("time", 0.0) ?: 0.0
            }
        }

        if (steps.isEmpty() || allGeometry.isEmpty()) return null

        val routeSummary = steps
            .filter { it.distanceMeters > 100.0 && it.streetName != "Đường hiện tại" && it.streetName != "Điểm đến" }
            .maxByOrNull { it.distanceMeters }
            ?.streetName
            ?: "Tuyến ${routeId + 1}"

        return NavRoute(
            id = routeId,
            summary = routeSummary,
            totalDistanceMeters = totalDistMeters,
            totalDurationSeconds = totalDurationSec,
            geometry = allGeometry,
            steps = steps
        )
    }

    private fun extractStreetName(mObj: JSONObject, maneuver: ManeuverType): String {
        firstNonBlank(mObj.optJSONArray("street_names"))?.let { return it }
        firstNonBlank(mObj.optJSONArray("begin_street_names"))?.let { return it }
        return if (maneuver == ManeuverType.ARRIVE) "Điểm đến" else "Đường hiện tại"
    }

    private fun firstNonBlank(arr: JSONArray?): String? {
        if (arr == null) return null
        for (i in 0 until arr.length()) {
            val v = arr.optString(i, "").trim()
            if (v.isNotEmpty()) return v
        }
        return null
    }

    internal fun mapManeuverType(typeCode: Int): ManeuverType = when (typeCode) {
        1, 2, 3 -> ManeuverType.START
        4, 5, 6 -> ManeuverType.ARRIVE
        7, 8, 17, 22, 25, 28, 29 -> ManeuverType.STRAIGHT
        9, 18, 20, 23, 37 -> ManeuverType.SLIGHT_RIGHT
        10, 11 -> ManeuverType.TURN_RIGHT
        12, 13 -> ManeuverType.U_TURN
        14, 15 -> ManeuverType.TURN_LEFT
        16, 19, 21, 24, 38 -> ManeuverType.SLIGHT_LEFT
        26, 27 -> ManeuverType.ROUNDABOUT
        else -> ManeuverType.UNKNOWN
    }

    fun decodePolyline6(encoded: String): List<LatLng> {
        val points = ArrayList<LatLng>()
        var index = 0
        val len = encoded.length
        var lat = 0
        var lng = 0

        while (index < len) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                if (index >= len) return points
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lat += dLat

            shift = 0
            result = 0
            do {
                if (index >= len) return points
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lng += dLng

            points.add(LatLng(lat = lat / 1_000_000.0, lng = lng / 1_000_000.0))
        }
        return points
    }
}
