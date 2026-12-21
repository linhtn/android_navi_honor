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

        val strip = settings.stripDiacritics
        val isUrgent = step.distanceMeters != null && step.distanceMeters <= 50 &&
            step.maneuver != ManeuverType.ARRIVE && step.maneuver != ManeuverType.OFF_ROUTE

        // HONOR Band 6 title fits ~10-11 characters before truncating with "..."
        val baseTitle = buildShortUncutTitle(
            maneuver = step.maneuver,
            distanceMeters = step.distanceMeters,
            exit = step.roundaboutExit,
            isUrgent = isUrgent
        )

        val etaLine = if (
            step.maneuver == ManeuverType.ARRIVE ||
            etaShort.isBlank() ||
            etaShort == "Đang cập nhật"
        ) "" else "\n$etaShort"

        // Only use ← → ↑ ↩ arrows which are proven sharp on real HONOR Band 6 firmware
        val baseBody = when (settings.displayStyle) {
            DisplayStyle.SIMPLE_CLEAR -> buildSimpleClearBody(step, shortStreet, etaLine)

            DisplayStyle.ULTRA_SHORT -> when (step.maneuver) {
                ManeuverType.OFF_ROUTE -> "ĐI SAI ĐƯỜNG\nTìm đường mới"
                ManeuverType.ARRIVE -> "ĐÃ ĐẾN NƠI\n$shortStreet"
                else -> "${ultraShortHeader(step.maneuver, step.roundaboutExit)}\n$shortStreet"
            }

            DisplayStyle.COMPACT_ASCII -> when (step.maneuver) {
                ManeuverType.OFF_ROUTE -> "(!) SAI DUONG\nDang tim duong moi"
                ManeuverType.ARRIVE -> "[OK] DA DEN NOI\n$shortStreet"
                else -> {
                    val stage = stagePrefixAscii(step.distanceMeters, step.maneuver)
                    "${asciiHeader(step.maneuver, step.roundaboutExit, stage)}\n$shortStreet$etaLine"
                }
            }
        }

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

    private fun buildSimpleClearBody(
        step: ParsedNavigationStep,
        shortStreet: String,
        etaLine: String
    ): String {
        val m = step.maneuver
        val d = step.distanceMeters
        val exit = step.roundaboutExit

        if (m == ManeuverType.OFF_ROUTE) return "ĐI SAI ĐƯỜNG\nTìm đường mới..."
        if (m == ManeuverType.ARRIVE) return "ĐÃ ĐẾN NƠI\n$shortStreet"

        return when {
            // Stage 3: <= 50m -> Turn RIGHT NOW (2 lines, super crisp, zero clutter)
            d != null && d <= 50 -> when (m) {
                ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> "RẼ NGAY! →→→\n$shortStreet"
                ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "←←← RẼ NGAY!\n$shortStreet"
                ManeuverType.U_TURN -> "↩ QUAY NGAY!\n$shortStreet"
                ManeuverType.ROUNDABOUT -> "→ RA VX L${exit ?: 2}!\n$shortStreet"
                else -> "↑ ĐI THẲNG\n$shortStreet"
            }

            // Stage 2: 51m - 250m -> PREPARE to turn (short lines <= 12 chars so nothing wraps awkwardly)
            d != null && d <= 250 -> when (m) {
                ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> "CHUẨN BỊ →→\nRẼ PHẢI\n$shortStreet$etaLine"
                ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "←← CHUẨN BỊ\nRẼ TRÁI\n$shortStreet$etaLine"
                ManeuverType.U_TURN -> "↩ CHUẨN BỊ\nQUAY ĐẦU\n$shortStreet$etaLine"
                ManeuverType.ROUNDABOUT -> "CHUẨN BỊ VX\nLỐI RA ${exit ?: 2}\n$shortStreet$etaLine"
                else -> "↑↑ ĐI THẲNG\n$shortStreet$etaLine"
            }

            // Stage 1: > 250m or unknown distance -> early heads-up
            else -> when (m) {
                ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> "→→ RẼ PHẢI\n$shortStreet$etaLine"
                ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "←← RẼ TRÁI\n$shortStreet$etaLine"
                ManeuverType.U_TURN -> "↩ QUAY ĐẦU\n$shortStreet$etaLine"
                ManeuverType.ROUNDABOUT -> "→ VX LỐI ${exit ?: 2}\n$shortStreet$etaLine"
                ManeuverType.STRAIGHT, ManeuverType.START -> "↑↑ ĐI THẲNG\n$shortStreet$etaLine"
                else -> "↑ TIẾP TỤC\n$shortStreet$etaLine"
            }
        }
    }

    /**
     * Always keep title <= 10 characters so HONOR Band 6 NEVER truncates Left/Right with "...".
     */
    private fun buildShortUncutTitle(
        maneuver: ManeuverType,
        distanceMeters: Int?,
        exit: Int?,
        isUrgent: Boolean
    ): String {
        if (maneuver == ManeuverType.ARRIVE) return "✓ ĐÃ ĐẾN"
        if (maneuver == ManeuverType.OFF_ROUTE) return "!! LỆCH !!"

        val distCompact = when {
            distanceMeters == null -> ""
            distanceMeters >= 1000 -> String.format(Locale.US, "%.1fkm", distanceMeters / 1000.0)
            else -> "${distanceMeters}m"
        }

        val shortDir = when (maneuver) {
            ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> "PHẢI"
            ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "TRÁI"
            ManeuverType.STRAIGHT, ManeuverType.START -> "THẲNG"
            ManeuverType.U_TURN -> "QUAY"
            ManeuverType.ROUNDABOUT -> if (exit != null) "VX L$exit" else "VX"
            else -> "ĐI"
        }

        val bang = if (isUrgent) "!" else ""
        val candidate = if (distCompact.isNotEmpty()) "$distCompact $shortDir$bang" else "$shortDir$bang"
        return if (candidate.length <= 10) candidate else "${distCompact.take(5)} $shortDir".take(10).trim()
    }

    private fun ultraShortHeader(maneuver: ManeuverType, exit: Int?): String = when (maneuver) {
        ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> "→→ RẼ PHẢI"
        ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "←← RẼ TRÁI"
        ManeuverType.U_TURN -> "↩ QUAY ĐẦU"
        ManeuverType.ROUNDABOUT -> "→ VX L${exit ?: 2}"
        ManeuverType.STRAIGHT, ManeuverType.START -> "↑ ĐI THẲNG"
        else -> "↑ TIẾP TỤC"
    }

    private fun stagePrefixAscii(distanceMeters: Int?, maneuver: ManeuverType): String = when {
        maneuver == ManeuverType.STRAIGHT || maneuver == ManeuverType.START -> ""
        distanceMeters != null && distanceMeters <= 50 -> "NGAY! "
        distanceMeters != null && distanceMeters <= 250 -> "CB "
        else -> ""
    }

    private fun asciiHeader(maneuver: ManeuverType, exit: Int?, stage: String): String = when (maneuver) {
        ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> ">>> ${stage}RE PHAI"
        ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "<<< ${stage}RE TRAI"
        ManeuverType.STRAIGHT, ManeuverType.START -> "^^^ DI THANG"
        ManeuverType.U_TURN -> "<<U ${stage}QUAY DAU"
        ManeuverType.ROUNDABOUT -> "(O) ${stage}VX L${exit ?: 2}"
        else -> ">> TIEP TUC"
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
            .replace(Regex("""Đến nơi lúc\s*""", RegexOption.IGNORE_CASE), "Tới ")
            .replace(Regex("""\s*·\s*"""), " · ")
            .replace(Regex("""\s*km\b""", RegexOption.IGNORE_CASE), "km")
            .trim()

    private fun computeUrgency(distanceMeters: Int?, maneuver: ManeuverType): Pair<UrgencyLevel, String> =
        when {
            maneuver == ManeuverType.OFF_ROUTE -> UrgencyLevel.DANGER to "SAI ĐƯỜNG"
            maneuver == ManeuverType.ARRIVE -> UrgencyLevel.ARRIVED to "HOÀN TẤT"
            maneuver == ManeuverType.STRAIGHT || maneuver == ManeuverType.ROUNDABOUT || maneuver == ManeuverType.START ->
                UrgencyLevel.INFO to ""
            distanceMeters != null && distanceMeters <= 50 -> UrgencyLevel.URGENT to "RẼ NGAY"
            distanceMeters != null && distanceMeters <= 250 -> UrgencyLevel.PREPARING to "CHUẨN BỊ"
            else -> UrgencyLevel.NORMAL to ""
        }

    private fun computeProgressPercent(distanceMeters: Int?, maneuver: ManeuverType): Int =
        when {
            maneuver == ManeuverType.ARRIVE || maneuver == ManeuverType.OFF_ROUTE -> 100
            distanceMeters == null -> 25
            distanceMeters >= 300 -> 20
            distanceMeters >= 200 -> 40
            distanceMeters >= 150 -> 58
            distanceMeters >= 100 -> 72
            distanceMeters >= 50 -> 86
            else -> 96
        }
}
