package com.band6.mapssync.domain

import java.util.Locale

object Band6Formatter {

    fun format(step: ParsedNavigationStep, settings: BridgeSettings): Band6Payload {
        val rawAction = maneuverLabel(step.maneuver, step.roundaboutExit)
        val shortStreet = GoogleMapsParser.shortenStreetName(step.streetName)
        val etaShort = compactEta(step.etaText)
        val distText = formatDistance(step.distanceMeters, step.maneuver)
        val (urgency, badge) = computeUrgency(step.distanceMeters, step.maneuver)
        val progress = computeProgressPercent(step.distanceMeters, step.maneuver)

        val baseTitle = when (settings.displayStyle) {
            DisplayStyle.CLEAN -> when (step.maneuver) {
                ManeuverType.ARRIVE -> "Đã đến nơi"
                ManeuverType.OFF_ROUTE -> "Lệch tuyến"
                else -> if (distText.isNotEmpty()) "$distText · $rawAction" else rawAction
            }

            DisplayStyle.COMPACT_ASCII -> {
                val prefix = asciiPrefix(step.maneuver, step.roundaboutExit)
                "$prefix $rawAction${if (distText.isNotEmpty()) " ${distText.replace(" ", "")}" else ""}".trim()
            }

            DisplayStyle.UNICODE -> {
                val prefix = unicodePrefix(step.maneuver, step.roundaboutExit)
                "$prefix ${if (distText.isNotEmpty()) "${distText.replace(" ", "")} " else ""}$rawAction".trim()
            }
        }

        val baseBody = if (step.maneuver == ManeuverType.ARRIVE) {
            shortStreet
        } else if (etaShort.isNotEmpty() && etaShort != "Đang cập nhật") {
            "$shortStreet · $etaShort"
        } else {
            shortStreet
        }

        val strip = settings.stripDiacritics
        val title = if (strip) GoogleMapsParser.stripVietnamese(baseTitle) else baseTitle
        val body = if (strip) GoogleMapsParser.stripVietnamese(baseBody) else baseBody
        val actionLabel = if (strip) GoogleMapsParser.stripVietnamese(rawAction) else rawAction
        val streetLabel = if (strip) GoogleMapsParser.stripVietnamese(shortStreet) else shortStreet
        val etaLabel = if (strip) GoogleMapsParser.stripVietnamese(etaShort) else etaShort
        val badgeLabel = if (strip) GoogleMapsParser.stripVietnamese(badge) else badge

        val distanceLabel = when (step.maneuver) {
            ManeuverType.ARRIVE -> if (strip) "DA DEN" else "ĐÃ ĐẾN"
            ManeuverType.OFF_ROUTE -> if (step.distanceMeters != null) "${step.distanceMeters} m" else (if (strip) "LECH" else "LỆCH")
            else -> distText.ifEmpty { "—" }
        }

        return Band6Payload(
            title = title,
            body = body,
            distanceLabel = distanceLabel,
            actionLabel = actionLabel,
            streetLabel = streetLabel,
            etaLabel = etaLabel,
            urgency = urgency,
            urgencyBadge = badgeLabel,
            progressPercent = progress,
            maneuver = step.maneuver
        )
    }

    private fun maneuverLabel(maneuver: ManeuverType, exit: Int?): String = when (maneuver) {
        ManeuverType.START -> "Bắt đầu"
        ManeuverType.STRAIGHT -> "Đi thẳng"
        ManeuverType.TURN_LEFT -> "Rẽ trái"
        ManeuverType.TURN_RIGHT -> "Rẽ phải"
        ManeuverType.SLIGHT_LEFT -> "Chếch trái"
        ManeuverType.SLIGHT_RIGHT -> "Chếch phải"
        ManeuverType.U_TURN -> "Quay đầu"
        ManeuverType.ROUNDABOUT -> if (exit != null) "Vòng xuyến L$exit" else "Vòng xuyến"
        ManeuverType.OFF_ROUTE -> "Tìm đường mới"
        ManeuverType.ARRIVE -> "Đã đến nơi"
        ManeuverType.UNKNOWN -> "Chỉ dẫn"
    }

    private fun asciiPrefix(maneuver: ManeuverType, exit: Int?): String = when (maneuver) {
        ManeuverType.START -> ">>"
        ManeuverType.STRAIGHT -> "^^^"
        ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "<<<"
        ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> ">>>"
        ManeuverType.U_TURN -> "<<U"
        ManeuverType.ROUNDABOUT -> if (exit != null) "(O)L$exit" else "(O)"
        ManeuverType.OFF_ROUTE -> "(!)"
        ManeuverType.ARRIVE -> "[OK]"
        ManeuverType.UNKNOWN -> ">>"
    }

    private fun unicodePrefix(maneuver: ManeuverType, exit: Int?): String = when (maneuver) {
        ManeuverType.START -> "▸"
        ManeuverType.STRAIGHT -> "↑"
        ManeuverType.TURN_LEFT -> "←"
        ManeuverType.TURN_RIGHT -> "→"
        ManeuverType.SLIGHT_LEFT -> "↖"
        ManeuverType.SLIGHT_RIGHT -> "↗"
        ManeuverType.U_TURN -> "↩"
        ManeuverType.ROUNDABOUT -> if (exit != null) "↻L$exit" else "↻"
        ManeuverType.OFF_ROUTE -> "!"
        ManeuverType.ARRIVE -> "✓"
        ManeuverType.UNKNOWN -> "•"
    }

    private fun formatDistance(distanceMeters: Int?, maneuver: ManeuverType): String {
        if (distanceMeters == null || maneuver == ManeuverType.ARRIVE || maneuver == ManeuverType.OFF_ROUTE) {
            return ""
        }
        return if (distanceMeters >= 1000) {
            String.format(Locale.US, "%.1f km", distanceMeters / 1000.0)
        } else {
            "$distanceMeters m"
        }
    }

    private fun compactEta(rawEta: String): String =
        rawEta.replace(Regex("""\s*phút\s*""", RegexOption.IGNORE_CASE), "p")
            .replace(Regex("""\s*·\s*"""), " ")
            .replace(Regex("""\s*km\b""", RegexOption.IGNORE_CASE), "km")
            .trim()

    private fun computeUrgency(distanceMeters: Int?, maneuver: ManeuverType): Pair<UrgencyLevel, String> =
        when {
            maneuver == ManeuverType.OFF_ROUTE -> UrgencyLevel.DANGER to "SAI ĐƯỜNG"
            maneuver == ManeuverType.ARRIVE -> UrgencyLevel.ARRIVED to "HOÀN TẤT"
            maneuver == ManeuverType.STRAIGHT || maneuver == ManeuverType.ROUNDABOUT || maneuver == ManeuverType.START ->
                UrgencyLevel.INFO to ""
            distanceMeters != null && distanceMeters <= 50 -> UrgencyLevel.URGENT to "RẼ NGAY"
            distanceMeters != null && distanceMeters <= 150 -> UrgencyLevel.PREPARING to "CHUẨN BỊ"
            else -> UrgencyLevel.NORMAL to ""
        }

    private fun computeProgressPercent(distanceMeters: Int?, maneuver: ManeuverType): Int =
        when {
            maneuver == ManeuverType.ARRIVE || maneuver == ManeuverType.OFF_ROUTE -> 100
            distanceMeters == null -> 25
            distanceMeters >= 500 -> 18
            distanceMeters >= 200 -> 42
            distanceMeters >= 100 -> 68
            distanceMeters >= 50 -> 85
            else -> 96
        }
}
