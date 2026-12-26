package com.band6.gnav.data

import com.band6.gnav.domain.GeoMath
import com.band6.gnav.domain.LatLng
import com.band6.gnav.domain.MotorbikeRouteStyle
import com.band6.gnav.domain.NavRoute
import com.band6.gnav.domain.OsrmRouteParser
import com.band6.gnav.domain.TravelMode
import com.band6.gnav.domain.ValhallaRouteParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object OsrmRoutingClient {

    private const val VALHALLA_URL = "https://valhalla1.openstreetmap.de/route"
    private const val USER_AGENT = "Band6GNav/1.0 (Android; motorbike navigation companion)"
    private const val TIMEOUT_MS = 12_000

    suspend fun fetchRoutes(
        origin: LatLng,
        dest: LatLng,
        mode: TravelMode,
        originHeadingDegrees: Float? = null,
        motorbikeStyle: MotorbikeRouteStyle = MotorbikeRouteStyle.BALANCED_MAIN,
        isReroute: Boolean = false
    ): Result<List<NavRoute>> = withContext(Dispatchers.IO) {
        // 1. Primary: Valhalla (supports dedicated motorbike routing + heading-aware rerouting)
        val preferMainPrimary = mode == TravelMode.MOTORBIKE &&
            (motorbikeStyle == MotorbikeRouteStyle.BALANCED_MAIN || isReroute)

        val valhallaAttempt = runCatching {
            val payload = buildValhallaRequestBody(
                origin = origin,
                dest = dest,
                mode = mode,
                alternatesCount = 2,
                preferMainRoadsForMotorbike = preferMainPrimary,
                originHeadingDegrees = originHeadingDegrees
            )
            val json = httpPostJson(VALHALLA_URL, payload)
            val routes = ValhallaRouteParser.parseRoutes(json).toMutableList()
            if (routes.isEmpty()) error("Valhalla không trả về lộ trình")

            // For motorbike mode, pair the primary style with the complementary style
            // (smooth main-road scooter vs shortcut/alley motorcycle) so riders get real choices.
            val primary = routes[0]
            if (mode == TravelMode.MOTORBIKE && routes.size < 2) {
                val complementaryPayload = buildValhallaRequestBody(
                    origin = origin,
                    dest = dest,
                    mode = mode,
                    alternatesCount = 0,
                    preferMainRoadsForMotorbike = !preferMainPrimary,
                    originHeadingDegrees = originHeadingDegrees
                )
                runCatching {
                    val altStyleJson = httpPostJson(VALHALLA_URL, complementaryPayload)
                    val altStyleCandidate = ValhallaRouteParser.parseRoutes(altStyleJson).firstOrNull()
                    if (altStyleCandidate != null && isMeaningfulAlternate(primary, altStyleCandidate)) {
                        routes.add(altStyleCandidate.copy(id = routes.size))
                    }
                }
            }

            // Valhalla often returns 0 built-in alternates on shorter urban trips (~2-4 km).
            // Generate a real alternate by excluding the primary route midpoint.
            if (routes.size == 1 && primary.geometry.size >= 6 && primary.totalDistanceMeters >= 500.0) {
                val midpoint = primary.geometry[primary.geometry.size / 2]
                val altPayload = buildValhallaRequestBody(
                    origin = origin,
                    dest = dest,
                    mode = mode,
                    alternatesCount = 0,
                    excludeLocation = midpoint,
                    preferMainRoadsForMotorbike = preferMainPrimary,
                    originHeadingDegrees = originHeadingDegrees
                )
                runCatching {
                    val altJson = httpPostJson(VALHALLA_URL, altPayload)
                    val altCandidate = ValhallaRouteParser.parseRoutes(altJson).firstOrNull()
                    if (altCandidate != null && isMeaningfulAlternate(primary, altCandidate)) {
                        routes.add(altCandidate.copy(id = routes.size))
                    }
                }
            }

            routes.take(3)
        }
        if (valhallaAttempt.isSuccess) return@withContext valhallaAttempt

        // 2. Fallback: OSRM public servers if Valhalla is unreachable
        val coords = "${origin.lng},${origin.lat};${dest.lng},${dest.lat}"
        val query = "steps=true&overview=full&geometries=geojson&alternatives=true"

        val candidates = when (mode) {
            TravelMode.MOTORBIKE -> listOf(
                "https://routing.openstreetmap.de/routed-bike/route/v1/driving/$coords?$query",
                "https://router.project-osrm.org/route/v1/driving/$coords?$query"
            )
            TravelMode.CAR -> listOf(
                "https://router.project-osrm.org/route/v1/driving/$coords?$query",
                "https://routing.openstreetmap.de/routed-car/route/v1/driving/$coords?$query"
            )
            TravelMode.BICYCLE -> listOf(
                "https://routing.openstreetmap.de/routed-bike/route/v1/driving/$coords?$query",
                "https://router.project-osrm.org/route/v1/driving/$coords?$query"
            )
            TravelMode.WALK -> listOf(
                "https://routing.openstreetmap.de/routed-foot/route/v1/driving/$coords?$query",
                "https://router.project-osrm.org/route/v1/driving/$coords?$query"
            )
        }

        var lastError: Throwable? = valhallaAttempt.exceptionOrNull()
        for (urlStr in candidates) {
            val attempt = runCatching {
                val json = httpGet(urlStr)
                val routes = OsrmRouteParser.parseRoutes(json)
                if (routes.isEmpty()) error("Không tìm thấy lộ trình phù hợp")
                routes
            }
            if (attempt.isSuccess) return@withContext attempt
            lastError = attempt.exceptionOrNull()
        }

        Result.failure(lastError ?: IllegalStateException("Không thể kết nối máy chủ chỉ đường"))
    }

    internal fun isMeaningfulAlternate(primary: NavRoute, candidate: NavRoute): Boolean {
        if (candidate.geometry.size < 3 || primary.geometry.size < 2) return false
        if (primary.totalDistanceMeters <= 0.0) return false
        if (candidate.totalDistanceMeters > primary.totalDistanceMeters * 1.45) return false

        val geom = candidate.geometry
        val p33 = geom[(geom.size * 33) / 100]
        val p50 = geom[geom.size / 2]
        val p66 = geom[(geom.size * 66) / 100]
        val d33 = GeoMath.distanceToPolylineMeters(p33, primary.geometry)
        val d50 = GeoMath.distanceToPolylineMeters(p50, primary.geometry)
        val d66 = GeoMath.distanceToPolylineMeters(p66, primary.geometry)
        return maxOf(d33, d50, d66) >= 60.0
    }

    private fun buildValhallaRequestBody(
        origin: LatLng,
        dest: LatLng,
        mode: TravelMode,
        alternatesCount: Int = 2,
        excludeLocation: LatLng? = null,
        preferMainRoadsForMotorbike: Boolean = false,
        originHeadingDegrees: Float? = null
    ): String {
        val costing = if (mode == TravelMode.MOTORBIKE && preferMainRoadsForMotorbike) {
            "motor_scooter"
        } else {
            mode.valhallaCosting
        }
        val body = JSONObject().apply {
            put(
                "locations",
                JSONArray().apply {
                    put(JSONObject().apply {
                        put("lat", origin.lat)
                        put("lon", origin.lng)
                        if (originHeadingDegrees != null && originHeadingDegrees > 0f) {
                            put("heading", ((originHeadingDegrees % 360f) + 360f) % 360f)
                            put("heading_tolerance", 75)
                        }
                    })
                    put(JSONObject().apply {
                        put("lat", dest.lat)
                        put("lon", dest.lng)
                    })
                }
            )
            put("costing", costing)
            if (mode == TravelMode.MOTORBIKE) {
                val options = if (preferMainRoadsForMotorbike) {
                    JSONObject().apply {
                        put(
                            "motor_scooter",
                            JSONObject().apply {
                                put("use_highways", 0.0)
                                put("use_tolls", 0.0)
                                put("use_hills", 0.5)
                                put("use_primary", 0.75)
                                put("top_speed", 60)
                            }
                        )
                    }
                } else {
                    JSONObject().apply {
                        put(
                            "motorcycle",
                            JSONObject().apply {
                                put("use_highways", 0.0)
                                put("use_tolls", 0.0)
                                put("use_trails", 0.6)
                                put("shortest", true)
                                put("alley_factor", 0.5)
                                put("service_penalty", 0)
                            }
                        )
                    }
                }
                put("costing_options", options)
            }
            if (excludeLocation != null) {
                put(
                    "exclude_locations",
                    JSONArray().apply {
                        put(JSONObject().apply {
                            put("lat", excludeLocation.lat)
                            put("lon", excludeLocation.lng)
                        })
                    }
                )
            }
            if (alternatesCount > 0) {
                put("alternates", alternatesCount)
            }
            put("units", "kilometers")
            put("language", "vi-VN")
        }
        return body.toString()
    }

    private fun httpPostJson(urlStr: String, jsonBody: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            conn.outputStream.use { os ->
                os.write(jsonBody.toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Valhalla HTTP $code")
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code khi tìm đường")
            }
            body
        } finally {
            conn.disconnect()
        }
    }
}
