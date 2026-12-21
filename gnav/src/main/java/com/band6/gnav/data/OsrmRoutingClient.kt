package com.band6.gnav.data

import com.band6.gnav.domain.LatLng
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
        mode: TravelMode
    ): Result<List<NavRoute>> = withContext(Dispatchers.IO) {
        // 1. Primary: Valhalla (supports dedicated motor_scooter routing that avoids highways/elevated expressways)
        val valhallaAttempt = runCatching {
            val payload = buildValhallaRequestBody(origin, dest, mode)
            val json = httpPostJson(VALHALLA_URL, payload)
            val routes = ValhallaRouteParser.parseRoutes(json)
            if (routes.isEmpty()) error("Valhalla không trả về lộ trình")
            routes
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

    private fun buildValhallaRequestBody(
        origin: LatLng,
        dest: LatLng,
        mode: TravelMode
    ): String {
        val body = JSONObject().apply {
            put(
                "locations",
                JSONArray().apply {
                    put(JSONObject().apply {
                        put("lat", origin.lat)
                        put("lon", origin.lng)
                    })
                    put(JSONObject().apply {
                        put("lat", dest.lat)
                        put("lon", dest.lng)
                    })
                }
            )
            put("costing", mode.valhallaCosting)
            if (mode == TravelMode.MOTORBIKE) {
                put(
                    "costing_options",
                    JSONObject().apply {
                        put(
                            "motor_scooter",
                            JSONObject().apply {
                                put("use_hills", 0.5)
                                put("use_primary", 0.65)
                                put("top_speed", 60)
                            }
                        )
                    }
                )
            }
            put("alternates", 1)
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
