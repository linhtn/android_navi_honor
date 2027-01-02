package com.band6.mapssync.domain

import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

object GoogleMapsParser {

    private val KM_REGEX = Regex("""(\d+(?:[.,]\d+)?)\s*km\b""", RegexOption.IGNORE_CASE)
    private val M_REGEX = Regex("""(\d+)\s*m\b""", RegexOption.IGNORE_CASE)
    private val FT_REGEX = Regex("""(\d+)\s*ft\b""", RegexOption.IGNORE_CASE)
    private val EXIT_REGEX = Regex("""(?:loi ra thu|exit)\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val LEADING_DIST_REGEX = Regex("""^\d+(?:[.,]\d+)?\s*(?:m|km|ft)\s*[·\-•:,]?\s*""", RegexOption.IGNORE_CASE)
    private val ARRIVAL_LINE_REGEX = Regex("""(?:đến nơi lúc|arriving at|eta)\s*[^\n]*""", RegexOption.IGNORE_CASE)
    private val LEADING_ACTION_REGEX = Regex(
        """^(?:(?:rẽ\s+(?:sang\s+)?(?:bên\s+)?(?:phải|trái)|ngoặt\s+(?:sang\s+)?(?:bên\s+)?(?:phải|trái)|sang\s+(?:bên\s+)?(?:phải|trái)|chếch\s+(?:sang\s+)?(?:bên\s+)?(?:phải|trái)|giữ\s+bên\s+(?:phải|trái)|đi\s+làn\s+(?:phải|trái)|nhập(?:\s+làn)?|đi\s+thẳng|tiếp\s+tục|chạy\s+thẳng|về\s+hướng|hướng\s+về|đi\s+dọc\s+theo|dọc\s+theo|vòng\s+ngược\s+lại|quay\s+đầu|ra\s+khỏi\s+vòng\s+xuyến,?|turn\s+(?:right|left)|slight\s+(?:right|left)|keep\s+(?:right|left)|head\s+\w+|continue\s+\w+|at the roundabout,?\s*take\s+(?:the\s+)?\d+(?:st|nd|rd|th)?\s+exit|tại\s+vòng\s+xuyến,?\s*đi\s+theo\s+lối\s+ra\s+thứ\s+\d+)\s*(?:để\s+vào|vào|theo|onto|toward|on|tại|,)?\s*)+""",
        RegexOption.IGNORE_CASE
    )

    fun parse(raw: RawMapNotification): ParsedNavigationStep {
        val title = raw.title.trim()
        val body = raw.text.trim().ifEmpty { raw.bigText.trim() }
        val sub = raw.subText.trim()
        val combinedAscii = stripVietnamese("$title $body ${raw.bigText}".lowercase(Locale.ROOT))

        var maneuver = ManeuverType.UNKNOWN
        var source = "FALLBACK"
        var roundaboutExit: Int? = null

        when {
            combinedAscii.containsAny("da den", "dang den", "arrived", "arriving", "diem den o ben", "destination is on") -> {
                maneuver = ManeuverType.ARRIVE
                source = "TEXT"
            }

            combinedAscii.containsAny("chech lo trinh", "dang tim duong", "dang dinh tuyen", "dinh tuyen lai", "rerouting", "off route") -> {
                maneuver = ManeuverType.OFF_ROUTE
                source = "TEXT"
            }

            combinedAscii.containsAny("vong nguoc lai", "quay dau", "u-turn", "u turn") -> {
                maneuver = ManeuverType.U_TURN
                source = "TEXT"
            }

            combinedAscii.containsAny("vong xuyen", "bung binh", "roundabout", "loi ra thu") -> {
                maneuver = ManeuverType.ROUNDABOUT
                source = "TEXT"
                roundaboutExit = EXIT_REGEX.find(combinedAscii)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }

            combinedAscii.containsAny("chech sang ben phai", "chech sang phai", "chech phai", "giu ben phai", "di lan phai", "slight right", "keep right") -> {
                maneuver = ManeuverType.SLIGHT_RIGHT
                source = "TEXT"
            }

            combinedAscii.containsAny("chech sang ben trai", "chech sang trai", "chech trai", "giu ben trai", "di lan trai", "slight left", "keep left") -> {
                maneuver = ManeuverType.SLIGHT_LEFT
                source = "TEXT"
            }

            combinedAscii.containsAny("re phai", "ngoat phai", "ngoat sang phai", "sang phai", "ben phai", "re gat phai", "qua phai", "turn right", "sharp right") -> {
                maneuver = ManeuverType.TURN_RIGHT
                source = "TEXT"
            }

            combinedAscii.containsAny("re trai", "ngoat trai", "ngoat sang trai", "sang trai", "ben trai", "re gat trai", "qua trai", "turn left", "sharp left") -> {
                maneuver = ManeuverType.TURN_LEFT
                source = "TEXT"
            }

            combinedAscii.containsAny("di thang", "chay thang", "tiep tuc", "di ve huong", "huong ve", "huong den", "ve huong", "di doc theo", "doc theo", "nhap vao", "nhap lan", "continue straight", "head ") -> {
                maneuver = ManeuverType.STRAIGHT
                source = "TEXT"
            }

            combinedAscii.contains("bat dau") -> {
                maneuver = ManeuverType.START
                source = "TEXT"
            }
        }

        if (maneuver == ManeuverType.UNKNOWN && raw.iconHint != ManeuverType.UNKNOWN) {
            maneuver = raw.iconHint
            source = "ICON_HINT"
        }

        // Check all fields so we never miss distance when Google Maps places it inside subText/bigText
        val distanceMeters = parseDistanceMeters(title)
            ?: parseDistanceMeters(body)
            ?: parseDistanceMeters(raw.bigText)
            ?: parseDistanceMeters(sub)

        val arrivalLine = ARRIVAL_LINE_REGEX.find("$body\n${raw.bigText}\n$sub")?.value?.trim().orEmpty()
        val hasTimeDigit = Regex("""\d{1,2}:\d{2}|\d+\s*(?:phút|p|min)""", RegexOption.IGNORE_CASE)
            .containsMatchIn("$sub $arrivalLine")
        val resolvedEta = when {
            sub.isNotEmpty() -> sub
            arrivalLine.isNotEmpty() && hasTimeDigit -> arrivalLine
            else -> ""
        }

        // Newer Google Maps Android often puts "150 m · Rẽ phải vào Đ. Mễ Trì" in title
        // and ONLY "Đến nơi lúc 7:58" in text. Prefer whichever field actually holds the street.
        val bodyWithoutEta = body.replace(ARRIVAL_LINE_REGEX, "").trim()
        val titleWithoutEta = title.replace(ARRIVAL_LINE_REGEX, "").trim()
        val rawStreetCandidate = when {
            bodyWithoutEta.isNotEmpty() && !LEADING_DIST_REGEX.replace(bodyWithoutEta, "").isBlank() -> bodyWithoutEta
            titleWithoutEta.isNotEmpty() -> titleWithoutEta
            else -> body.ifEmpty { title }.ifEmpty { "Lộ trình hiện tại" }
        }
        val streetNoEta = rawStreetCandidate.replace(ARRIVAL_LINE_REGEX, "").trim()
        val streetNoDist = streetNoEta.replace(LEADING_DIST_REGEX, "").trim()
        val streetNoAction = streetNoDist.replace(LEADING_ACTION_REGEX, "").trim()
        val cleanedStreet = shortenStreetName(
            streetNoAction.ifEmpty { streetNoDist }.ifEmpty { streetNoEta }.ifEmpty { rawStreetCandidate }
        )

        return ParsedNavigationStep(
            maneuver = maneuver,
            distanceMeters = distanceMeters,
            streetName = cleanedStreet,
            etaText = resolvedEta,
            source = source,
            roundaboutExit = roundaboutExit
        )
    }

    fun parseDistanceMeters(text: String): Int? {
        if (text.isBlank()) return null
        KM_REGEX.find(text)?.let { match ->
            val value = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@let
            return (value * 1000.0).roundToInt()
        }
        M_REGEX.find(text)?.let { match ->
            return match.groupValues[1].toIntOrNull()
        }
        FT_REGEX.find(text)?.let { match ->
            val feet = match.groupValues[1].toDoubleOrNull() ?: return@let
            return (feet * 0.3048).roundToInt()
        }
        return null
    }

    fun shortenStreetName(rawStreet: String): String {
        var s = rawStreet.trim()
            .replace(Regex(",.*$"), "")
            .replace(Regex("""\s*\(test font\)""", RegexOption.IGNORE_CASE), "")
            .trim()

        s = if (Regex("""^đường\s+số\s+\d+""", RegexOption.IGNORE_CASE).containsMatchIn(s)) {
            s.replace(Regex("""^đường\s+""", RegexOption.IGNORE_CASE), "Đ. ")
        } else {
            s.replace(Regex("""^(?:vào|theo|tại|đường)\s+""", RegexOption.IGNORE_CASE), "")
        }.trim()

        if (s.isEmpty()) s = rawStreet.trim()
        return if (s.length > 22) s.take(21).trim() + "…" else s
    }

    fun stripVietnamese(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        return normalized
            .replace(Regex("""[\u0300-\u036f]"""), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
    }

    private fun String.containsAny(vararg keywords: String): Boolean =
        keywords.any { this.contains(it) }
}
