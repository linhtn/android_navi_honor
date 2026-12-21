package com.band6.gnav.data

import com.band6.gnav.domain.GoogleMapsLinkParser
import com.band6.gnav.domain.LatLng
import com.band6.gnav.domain.PlaceResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object GoogleMapsLinkResolver {

    private const val MAX_REDIRECT_HOPS = 6
    private const val TIMEOUT_MS = 8_000
    private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

    suspend fun resolve(
        rawText: String,
        subject: String? = null,
        biasLocation: LatLng? = null
    ): PlaceResult? = withContext(Dispatchers.IO) {
        val initial = GoogleMapsLinkParser.parseSharedText(rawText, subject)

        // Case 1: Coordinates already extracted directly
        if (initial.coordinates != null) {
            val name = initial.label?.takeIf { it.isNotBlank() }
                ?: GeocodingClient.reverseGeocode(initial.coordinates)
            return@withContext PlaceResult(
                name = name,
                subtitle = "Từ Google Maps",
                location = initial.coordinates
            )
        }

        // Case 2: Shortened Google Maps URL -> follow redirects manually
        val urlToExpand = initial.urlToExpand
        if (!urlToExpand.isNullOrBlank()) {
            val expandedUrl = runCatching { followRedirects(urlToExpand) }.getOrNull()
            if (!expandedUrl.isNullOrBlank()) {
                val parsedExpanded = GoogleMapsLinkParser.parseSharedText(expandedUrl, initial.label ?: subject)
                if (parsedExpanded.coordinates != null) {
                    val name = parsedExpanded.label?.takeIf { it.isNotBlank() }
                        ?: initial.label?.takeIf { it.isNotBlank() }
                        ?: GeocodingClient.reverseGeocode(parsedExpanded.coordinates)
                    return@withContext PlaceResult(
                        name = name,
                        subtitle = "Từ Google Maps",
                        location = parsedExpanded.coordinates
                    )
                }
                val fallbackQuery = parsedExpanded.label ?: parsedExpanded.searchQuery
                if (!fallbackQuery.isNullOrBlank()) {
                    val found = GeocodingClient.searchPlaces(fallbackQuery, biasLocation).firstOrNull()
                    if (found != null) return@withContext found
                }
            }
        }

        // Case 3: Plain text query fallback
        val query = initial.searchQuery ?: initial.label
        if (!query.isNullOrBlank()) {
            return@withContext GeocodingClient.searchPlaces(query, biasLocation).firstOrNull()
        }

        null
    }

    private fun followRedirects(startUrl: String): String {
        var currentUrl = startUrl
        repeat(MAX_REDIRECT_HOPS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", BROWSER_UA)
            }
            try {
                val code = conn.responseCode
                val location = conn.getHeaderField("Location")
                if (code in 300..399 && !location.isNullOrBlank()) {
                    currentUrl = if (location.startsWith("http", ignoreCase = true)) {
                        location
                    } else {
                        URL(URL(currentUrl), location).toString()
                    }
                    // Stop early if coordinates are already present in redirect target
                    if (GoogleMapsLinkParser.parseSharedText(currentUrl).coordinates != null) {
                        return currentUrl
                    }
                } else {
                    return currentUrl
                }
            } finally {
                conn.disconnect()
            }
        }
        return currentUrl
    }
}
