package com.band6.gnav.domain

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Parses OSRM /route/v1/... JSON responses with `steps=true&overview=full&geometries=geojson`.
 *
 * IMPORTANT OSRM SEMANTIC NOTE:
 * In OSRM, `step[i].maneuver.location` is the maneuver point at the START of `step[i]`,
 * and `step[i].distance` is the road distance traveled along `step[i]` UNTIL `step[i+1].maneuver.location`.
 * Therefore, while the rider is driving on `step[i]`, the UPCOMING turn they must prepare for
 * is `step[i + 1]` (with distance = remaining distance along `step[i]`).
 */
object OsrmRouteParser {

    fun parseRoutes(jsonString: String): List<NavRoute> {
        val root = JSONObject(jsonString)
        val code = root.optString("code", "")
        if (code.isNotEmpty() && !code.equals("Ok", ignoreCase = true)) {
            val msg = root.optString("message", code)
            throw IllegalArgumentException("OSRM error: $msg")
        }

        val routesArr = root.optJSONArray("routes") ?: return emptyList()
        val results = mutableListOf<NavRoute>()

        for (rIdx in 0 until routesArr.length()) {
            val routeObj = routesArr.optJSONObject(rIdx) ?: continue
            val totalDist = routeObj.optDouble("distance", 0.0)
            val totalDur = routeObj.optDouble("duration", 0.0)
            val overviewGeom = parseLineString(routeObj.optJSONObject("geometry"))

            val legsArr = routeObj.optJSONArray("legs")
            val steps = mutableListOf<RouteStep>()
            var globalStepIndex = 0
            var mainSummary = ""

            if (legsArr != null) {
                for (lIdx in 0 until legsArr.length()) {
                    val legObj = legsArr.optJSONObject(lIdx) ?: continue
                    if (mainSummary.isEmpty()) {
                        mainSummary = legObj.optString("summary", "").trim()
                    }
                    val stepsArr = legObj.optJSONArray("steps") ?: continue
                    for (sIdx in 0 until stepsArr.length()) {
                        val stepObj = stepsArr.optJSONObject(sIdx) ?: continue
                        val maneuverObj = stepObj.optJSONObject("maneuver") ?: continue
                        val typeStr = maneuverObj.optString("type", "").lowercase(Locale.ROOT)
                        val modStr = maneuverObj.optString("modifier", "").lowercase(Locale.ROOT)
                        val exitVal = if (maneuverObj.has("exit") && !maneuverObj.isNull("exit")) {
                            maneuverObj.optInt("exit")
                        } else {
                            null
                        }

                        val maneuverLoc = parsePoint(maneuverObj.optJSONArray("location"))
                            ?: overviewGeom.firstOrNull()
                            ?: continue

                        val stepGeom = parseLineString(stepObj.optJSONObject("geometry"))
                            .ifEmpty { listOf(maneuverLoc) }

                        val rawName = stepObj.optString("name", "").trim()
                        val rawRef = stepObj.optString("ref", "").trim()
                        val streetName = when {
                            rawName.isNotEmpty() -> rawName
                            rawRef.isNotEmpty() -> rawRef
                            typeStr == "arrive" -> "Điểm đến"
                            else -> "Đường hiện tại"
                        }

                        steps.add(
                            RouteStep(
                                index = globalStepIndex++,
                                maneuver = mapManeuver(typeStr, modStr),
                                streetName = streetName,
                                distanceMeters = stepObj.optDouble("distance", 0.0),
                                durationSeconds = stepObj.optDouble("duration", 0.0),
                                maneuverLocation = maneuverLoc,
                                geometry = stepGeom,
                                roundaboutExit = exitVal
                            )
                        )
                    }
                }
            }

            if (steps.isEmpty()) continue

            val finalGeometry = overviewGeom.ifEmpty {
                steps.flatMap { it.geometry }
            }

            val summary = mainSummary.ifEmpty {
                steps.firstOrNull { it.streetName != "Đường hiện tại" && it.streetName != "Điểm đến" }?.streetName
                    ?: "Tuyến ${rIdx + 1}"
            }

            results.add(
                NavRoute(
                    id = rIdx,
                    summary = summary,
                    totalDistanceMeters = totalDist,
                    totalDurationSeconds = totalDur,
                    geometry = finalGeometry,
                    steps = steps
                )
            )
        }

        return results
    }

    internal fun mapManeuver(type: String, modifier: String): ManeuverType {
        return when (type) {
            "depart" -> ManeuverType.START
            "arrive" -> ManeuverType.ARRIVE
            "roundabout", "rotary", "exit roundabout", "exit rotary", "roundabout turn" -> ManeuverType.ROUNDABOUT
            else -> when (modifier) {
                "uturn" -> ManeuverType.U_TURN
                "left", "sharp left" -> ManeuverType.TURN_LEFT
                "right", "sharp right" -> ManeuverType.TURN_RIGHT
                "slight left" -> ManeuverType.SLIGHT_LEFT
                "slight right" -> ManeuverType.SLIGHT_RIGHT
                "straight" -> ManeuverType.STRAIGHT
                else -> when (type) {
                    "continue", "new name" -> ManeuverType.STRAIGHT
                    else -> ManeuverType.UNKNOWN
                }
            }
        }
    }

    private fun parseLineString(geomObj: JSONObject?): List<LatLng> {
        val coords = geomObj?.optJSONArray("coordinates") ?: return emptyList()
        val list = ArrayList<LatLng>(coords.length())
        for (i in 0 until coords.length()) {
            parsePoint(coords.optJSONArray(i))?.let { list.add(it) }
        }
        return list
    }

    private fun parsePoint(arr: JSONArray?): LatLng? {
        if (arr == null || arr.length() < 2) return null
        val lng = arr.optDouble(0, Double.NaN)
        val lat = arr.optDouble(1, Double.NaN)
        if (lat.isNaN() || lng.isNaN()) return null
        return LatLng(lat = lat, lng = lng)
    }
}
