package com.band6.gnav.data

import com.band6.gnav.domain.LatLng
import com.band6.gnav.domain.NavRoute
import com.band6.gnav.domain.OsrmRouteParser
import com.band6.gnav.domain.TravelMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object OsrmRoutingClient {

    private const val USER_AGENT = "Band6GNav/1.0 (Android; personal navigation companion)"
    private const val TIMEOUT_MS = 12_000

    suspend fun fetchRoutes(
        origin: LatLng,
        dest: LatLng,
        mode: TravelMode
    ): Result<List<NavRoute>> = withContext(Dispatchers.IO) {
        val coords = "${origin.lng},${origin.lat};${dest.lng},${dest.lat}"
        val query = "steps=true&overview=full&geometries=geojson&alternatives=true"

        val candidates = when (mode) {
            TravelMode.MOTORBIKE_CAR -> listOf(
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

        var lastError: Throwable? = null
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

        Result.failure(lastError ?: IllegalStateException("Không thể kết nối máy chủ chỉ đường OSRM"))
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
