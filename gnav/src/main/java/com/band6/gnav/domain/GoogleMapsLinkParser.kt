package com.band6.gnav.domain

import java.net.URLDecoder

object GoogleMapsLinkParser {

    // Highest priority: exact place pin coordinates inside Google Maps URL (!3dlat!4dlng)
    private val PIN_3D_4D_REGEX = Regex("""!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)""")

    // geo:lat,lng or geo:lat,lng?q=lat,lng(Label)
    private val GEO_URI_REGEX = Regex("""^geo:(-?\d+(?:\.\d+)?),\s*(-?\d+(?:\.\d+)?)(?:\?.*)?$""", RegexOption.IGNORE_CASE)
    private val GEO_LABEL_REGEX = Regex("""\(([^)]+)\)""")

    // Query params like ?q=lat,lng or &query=lat%2Clng or &ll=lat,lng or &destination=lat,lng
    private val QUERY_COORDS_REGEX = Regex(
        """[?&](?:q|query|ll|destination)=(-?\d+(?:\.\d+)?)(?:%2[Cc]|[,+\s])+(-?\d+(?:\.\d+)?)""",
        RegexOption.IGNORE_CASE
    )

    // Viewport center @lat,lng
    private val AT_COORDS_REGEX = Regex("""@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""")

    // Raw "21.0285, 105.8542"
    private val RAW_COORDS_REGEX = Regex("""^\s*(-?\d{1,2}\.\d+)\s*[,;\s]\s*(-?\d{1,3}\.\d+)\s*$""")

    // Any HTTP(S) URL inside shared text
    private val ANY_URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    // Shortened Google Maps URLs that require redirect expansion
    private val SHORT_URL_REGEX = Regex(
        """https?://(?:maps\.app\.goo\.gl|goo\.gl/maps|g\.co/kgs)/\S+""",
        RegexOption.IGNORE_CASE
    )

    // Place name inside /maps/place/Name/...
    private val PLACE_PATH_REGEX = Regex("""/maps/place/([^/?@]+)""", RegexOption.IGNORE_CASE)

    // Query text param ?q=Something
    private val QUERY_TEXT_REGEX = Regex("""[?&](?:q|query|destination)=([^&#]+)""", RegexOption.IGNORE_CASE)

    fun parseSharedText(rawText: String, subject: String? = null): ParsedShareTarget {
        val text = rawText.trim()
        val cleanSubject = subject?.trim()?.takeIf { it.isNotEmpty() }

        if (text.isEmpty()) {
            return ParsedShareTarget(
                coordinates = null,
                label = cleanSubject,
                urlToExpand = null,
                searchQuery = cleanSubject
            )
        }

        // 1. geo: URI
        GEO_URI_REGEX.matchEntire(text)?.let { match ->
            val lat = match.groupValues[1].toDoubleOrNull()
            val lng = match.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(lat, lng)) {
                val queryLabel = extractQueryLabel(text)
                val parenLabel = GEO_LABEL_REGEX.find(text)?.groupValues?.getOrNull(1)?.let(::decodeSafe)
                val resolvedLabel = parenLabel ?: queryLabel ?: cleanSubject
                return ParsedShareTarget(
                    coordinates = LatLng(lat!!, lng!!),
                    label = resolvedLabel,
                    urlToExpand = null,
                    searchQuery = resolvedLabel
                )
            }
        }

        // 2. Raw coordinates pasted directly
        RAW_COORDS_REGEX.matchEntire(text)?.let { match ->
            val lat = match.groupValues[1].toDoubleOrNull()
            val lng = match.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(lat, lng)) {
                return ParsedShareTarget(
                    coordinates = LatLng(lat!!, lng!!),
                    label = cleanSubject,
                    urlToExpand = null,
                    searchQuery = null
                )
            }
        }

        // Extract place label from URL path or non-URL shared text
        val placeFromUrl = PLACE_PATH_REGEX.find(text)?.groupValues?.getOrNull(1)
            ?.replace('+', ' ')
            ?.let(::decodeSafe)
            ?.takeIf { it.isNotBlank() && !isCoordsOnly(it) }

        val nonUrlText = ANY_URL_REGEX.replace(text, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .takeIf { it.isNotEmpty() }

        val queryTextFromUrl = extractQueryLabel(text)
        val bestLabel = placeFromUrl ?: cleanSubject ?: nonUrlText ?: queryTextFromUrl

        // 3. Exact pin !3dlat!4dlng
        PIN_3D_4D_REGEX.find(text)?.let { match ->
            val lat = match.groupValues[1].toDoubleOrNull()
            val lng = match.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(lat, lng)) {
                return ParsedShareTarget(
                    coordinates = LatLng(lat!!, lng!!),
                    label = bestLabel,
                    urlToExpand = null,
                    searchQuery = bestLabel
                )
            }
        }

        // 4. Query param coordinates
        QUERY_COORDS_REGEX.find(text)?.let { match ->
            val lat = match.groupValues[1].toDoubleOrNull()
            val lng = match.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(lat, lng)) {
                return ParsedShareTarget(
                    coordinates = LatLng(lat!!, lng!!),
                    label = bestLabel,
                    urlToExpand = null,
                    searchQuery = bestLabel
                )
            }
        }

        // 5. @lat,lng viewport coords
        AT_COORDS_REGEX.find(text)?.let { match ->
            val lat = match.groupValues[1].toDoubleOrNull()
            val lng = match.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(lat, lng)) {
                return ParsedShareTarget(
                    coordinates = LatLng(lat!!, lng!!),
                    label = bestLabel,
                    urlToExpand = null,
                    searchQuery = bestLabel
                )
            }
        }

        // 6. Shortened URL needing HTTP redirect resolution
        SHORT_URL_REGEX.find(text)?.value?.let { shortUrl ->
            return ParsedShareTarget(
                coordinates = null,
                label = bestLabel,
                urlToExpand = shortUrl.trimEnd('.', ',', ')', ']'),
                searchQuery = bestLabel
            )
        }

        // 7. Plain text address / query
        return ParsedShareTarget(
            coordinates = null,
            label = bestLabel,
            urlToExpand = ANY_URL_REGEX.find(text)?.value?.trimEnd('.', ',', ')', ']'),
            searchQuery = bestLabel ?: text
        )
    }

    private fun extractQueryLabel(url: String): String? {
        val raw = QUERY_TEXT_REGEX.find(url)?.groupValues?.getOrNull(1) ?: return null
        val decoded = decodeSafe(raw.replace('+', ' ')).trim()
        if (decoded.isEmpty() || isCoordsOnly(decoded)) return null
        // Strip "(Label)" wrapper if present
        return GEO_LABEL_REGEX.find(decoded)?.groupValues?.getOrNull(1)?.trim() ?: decoded
    }

    private fun isCoordsOnly(s: String): Boolean =
        RAW_COORDS_REGEX.matches(s) || Regex("""^-?\d+(?:\.\d+)?,-?\d+(?:\.\d+)?$""").matches(s.trim())

    private fun isValidLatLng(lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null) return false
        return lat in -90.0..90.0 && lng in -180.0..180.0
    }

    private fun decodeSafe(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
