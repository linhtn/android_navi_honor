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

        // CRITICAL: Real HONOR Band 6 title fits only ~10-11 characters before truncating with "..."
        val baseTitle = buildShortUncutTitle(
            maneuver = step.maneuver,
            distanceMeters = step.distanceMeters,
            exit = step.roundaboutExit,
            isUrgent = isUrgent
        )

        val footerEta = if (step.maneuver == ManeuverType.ARRIVE || etaShort.isBlank() || etaShort == "Đang cập nhật") {
            ""
        } else {
            "\n$etaShort"
        }

        val baseBody = when (settings.displayStyle) {
            DisplayStyle.MAP_ARROW_BIG -> when (step.maneuver) {
                ManeuverType.OFF_ROUTE -> "ĐI SAI ĐƯỜNG\nĐang tìm đường\nmới..."
                ManeuverType.ARRIVE -> "BẠN ĐÃ ĐẾN NƠI\n$shortStreet"
                else -> buildString {
                    appendLine(bigDirectionHeader(step.maneuver, step.roundaboutExit))
                    appendLine(bigBoxArrowDiagram(step.maneuver, step.roundaboutExit))
                    append(shortStreet)
                    append(footerEta)
                }
            }

            DisplayStyle.UNICODE_BOLD -> when (step.maneuver) {
                ManeuverType.OFF_ROUTE -> "!!! ĐI SAI ĐƯỜNG\nĐang tìm đường mới"
                ManeuverType.ARRIVE -> "✓ BẠN ĐÃ ĐẾN NƠI\n$shortStreet"
                else -> "${unicodeBoldHeader(step.maneuver, step.roundaboutExit)}\n$shortStreet$footerEta"
            }

            DisplayStyle.COMPACT_ASCII -> when (step.maneuver) {
                ManeuverType.OFF_ROUTE -> "(!) SAI DUONG\nDang tim duong moi"
                ManeuverType.ARRIVE -> "[OK] DA DEN NOI\n$shortStreet"
                else -> "${asciiBoldHeader(step.maneuver, step.roundaboutExit)}\n$shortStreet$footerEta"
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

    /**
     * Always keep title <= 10 characters so HONOR Band 6 NEVER cuts off Left/Right with "...".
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

    private fun bigDirectionHeader(maneuver: ManeuverType, exit: Int?): String = when (maneuver) {
        ManeuverType.TURN_RIGHT -> "RẼ PHẢI →→→"
        ManeuverType.SLIGHT_RIGHT -> "CHẾCH PHẢI →"
        ManeuverType.TURN_LEFT -> "←←← RẼ TRÁI"
        ManeuverType.SLIGHT_LEFT -> "← CHẾCH TRÁI"
        ManeuverType.STRAIGHT, ManeuverType.START -> "↑↑↑ ĐI THẲNG"
        ManeuverType.U_TURN -> "↩ QUAY ĐẦU"
        ManeuverType.ROUNDABOUT -> if (exit != null) "VÒNG XUYẾN L$exit" else "VÒNG XUYẾN"
        else -> "CHỈ DẪN"
    }

    private fun bigBoxArrowDiagram(maneuver: ManeuverType, exit: Int?): String = when (maneuver) {
        ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> "   ┏━━━►\n   ┃\n   ┃"
        ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "◄━━━┓\n    ┃\n    ┃"
        ManeuverType.STRAIGHT, ManeuverType.START -> "    ▲\n    ┃\n    ┃"
        ManeuverType.ROUNDABOUT -> "  ╭──► ${exit ?: 2}\n  ( O )\n    ┃"
        ManeuverType.U_TURN -> "  ┏━━┓\n  ▼  ┃\n     ┃"
        else -> "    ▲\n    ┃"
    }

    private fun unicodeBoldHeader(maneuver: ManeuverType, exit: Int?): String = when (maneuver) {
        ManeuverType.TURN_RIGHT -> "→→→ RẼ PHẢI"
        ManeuverType.SLIGHT_RIGHT -> "→→ CHẾCH PHẢI"
        ManeuverType.TURN_LEFT -> "←←← RẼ TRÁI"
        ManeuverType.SLIGHT_LEFT -> "←← CHẾCH TRÁI"
        ManeuverType.STRAIGHT, ManeuverType.START -> "↑↑↑ ĐI THẲNG"
        ManeuverType.U_TURN -> "↩↩ QUAY ĐẦU"
        ManeuverType.ROUNDABOUT -> if (exit != null) "→ VÒNG XUYẾN L$exit" else "→ VÒNG XUYẾN"
        else -> "→ CHỈ DẪN"
    }

    private fun asciiBoldHeader(maneuver: ManeuverType, exit: Int?): String = when (maneuver) {
        ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> ">>> RE PHAI"
        ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "<<< RE TRAI"
        ManeuverType.STRAIGHT, ManeuverType.START -> "^^^ DI THANG"
        ManeuverType.U_TURN -> "<<U QUAY DAU"
        ManeuverType.ROUNDABOUT -> if (exit != null) "(O) VONG XUYEN L$exit" else "(O) VONG XUYEN"
        else -> ">> CHI DAN"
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
