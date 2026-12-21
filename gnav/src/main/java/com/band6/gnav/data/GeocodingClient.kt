package com.band6.gnav.data

import com.band6.gnav.domain.LatLng
import com.band6.gnav.domain.PlaceResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

object GeocodingClient {

    private const val USER_AGENT = "Band6GNav/1.0 (Android; personal navigation companion)"
    private const val TIMEOUT_MS = 8_000

    suspend fun searchPlaces(query: String, biasLocation: LatLng? = null): List<PlaceResult> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()

            val photonResults = runCatching { searchPhoton(trimmed, biasLocation) }.getOrDefault(emptyList())
            if (photonResults.isNotEmpty()) return@withContext photonResults

            runCatching { searchNominatim(trimmed) }.getOrDefault(emptyList())
        }

    suspend fun reverseGeocode(loc: LatLng): String = withContext(Dispatchers.IO) {
        val fallback = String.format(Locale.US, "%.5f, %.5f", loc.lat, loc.lng)
        runCatching {
            val urlStr = "https://nominatim.openstreetmap.org/reverse?lat=${loc.lat}&lon=${loc.lng}&format=jsonv2&accept-language=vi"
            val body = httpGet(urlStr) ?: return@runCatching fallback
            val obj = JSONObject(body)
            val name = obj.optString("name", "").trim()
            val display = obj.optString("display_name", "").trim()
            when {
                name.isNotEmpty() -> name
                display.isNotEmpty() -> display.substringBefore(",").trim()
                else -> fallback
            }
        }.getOrDefault(fallback)
    }

    private fun searchPhoton(query: String, biasLocation: LatLng?): List<PlaceResult> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val biasParams = if (biasLocation != null) {
            "&lat=${biasLocation.lat}&lon=${biasLocation.lng}"
        } else {
            ""
        }
        val urlStr = "https://photon.komoot.io/api/?q=$encoded&limit=6$biasParams"
        val body = httpGet(urlStr) ?: return emptyList()
        val root = JSONObject(body)
        val features = root.optJSONArray("features") ?: return emptyList()
        val results = mutableListOf<PlaceResult>()

        for (i in 0 until features.length()) {
            val feat = features.optJSONObject(i) ?: continue
            val geom = feat.optJSONObject("geometry") ?: continue
            val coords = geom.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val lng = coords.optDouble(0, Double.NaN)
            val lat = coords.optDouble(1, Double.NaN)
            if (lat.isNaN() || lng.isNaN()) continue

            val props = feat.optJSONObject("properties") ?: JSONObject()
            val name = props.optString("name", "").trim()
                .ifEmpty { props.optString("street", "").trim() }
                .ifEmpty { query }
            val subtitleParts = listOfNotNull(
                props.optString("street", "").trim().takeIf { it.isNotEmpty() && it != name },
                props.optString("district", "").trim().takeIf { it.isNotEmpty() },
                props.optString("city", "").trim().takeIf { it.isNotEmpty() },
                props.optString("state", "").trim().takeIf { it.isNotEmpty() }
            ).distinct()

            results.add(
                PlaceResult(
                    name = name,
                    subtitle = subtitleParts.joinToString(", "),
                    location = LatLng(lat = lat, lng = lng)
                )
            )
        }
        return results
    }

    private fun searchNominatim(query: String): List<PlaceResult> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val urlStr = "https://nominatim.openstreetmap.org/search?q=$encoded&format=jsonv2&limit=6&countrycodes=vn&accept-language=vi"
        val body = httpGet(urlStr) ?: return emptyList()
        val arr = JSONArray(body)
        val results = mutableListOf<PlaceResult>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val lat = obj.optString("lat").toDoubleOrNull() ?: continue
            val lng = obj.optString("lon").toDoubleOrNull() ?: continue
            val display = obj.optString("display_name", "").trim()
            val name = obj.optString("name", "").trim()
                .ifEmpty { display.substringBefore(",").trim() }
                .ifEmpty { query }
            val subtitle = display.substringAfter(",", "").trim()
            results.add(
                PlaceResult(
                    name = name,
                    subtitle = subtitle,
                    location = LatLng(lat = lat, lng = lng)
                )
            )
        }
        return results
    }

    private fun httpGet(urlStr: String): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
