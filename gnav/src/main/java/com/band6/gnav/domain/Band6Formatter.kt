package com.band6.gnav.domain

import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

object Band6Formatter {

    fun format(
        maneuver: ManeuverType,
        distanceMeters: Int?,
        streetName: String,
        remainingMinutes: Int?,
        roundaboutExit: Int?,
        settings: GNavSettings
    ): Band6Payload {
        val rawAction = maneuverLabel(maneuver, roundaboutExit)
        val shortStreet = shortenStreetName(streetName)
        val etaShort = if (remainingMinutes != null && maneuver != ManeuverType.ARRIVE) {
            "Còn ${remainingMinutes.coerceAtLeast(1)}p"
        } else {
            ""
        }
        val distText = formatDistance(distanceMeters, maneuver)
        val (urgency, badge) = computeUrgency(distanceMeters, maneuver)

        val strip = settings.stripDiacritics
        val isUrgent = distanceMeters != null && distanceMeters <= 50 &&
            maneuver != ManeuverType.ARRIVE && maneuver != ManeuverType.OFF_ROUTE

        // HONOR Band 6 title fits ~10-11 characters before truncating with "..."
        val baseTitle = buildShortUncutTitle(
            maneuver = maneuver,
            distanceMeters = distanceMeters,
            exit = roundaboutExit,
            isUrgent = isUrgent
        )

        val etaLine = if (maneuver == ManeuverType.ARRIVE || etaShort.isBlank()) "" else "\n$etaShort"

        // Only use ← → ↑ ↩ arrows which are proven sharp on real HONOR Band 6 firmware
        val baseBody = when (settings.displayStyle) {
            DisplayStyle.SIMPLE_CLEAR -> buildSimpleClearBody(
                maneuver = maneuver,
                distanceMeters = distanceMeters,
                exit = roundaboutExit,
                shortStreet = shortStreet,
                etaLine = etaLine
            )

            DisplayStyle.ULTRA_SHORT -> when (maneuver) {
                ManeuverType.OFF_ROUTE -> "ĐI SAI ĐƯỜNG\nTìm đường mới"
                ManeuverType.ARRIVE -> "ĐÃ ĐẾN NƠI\n$shortStreet"
                else -> "${ultraShortHeader(maneuver, roundaboutExit)}\n$shortStreet"
            }

            DisplayStyle.COMPACT_ASCII -> when (maneuver) {
                ManeuverType.OFF_ROUTE -> "(!) SAI DUONG\nDang tim duong moi"
                ManeuverType.ARRIVE -> "[OK] DA DEN NOI\n$shortStreet"
                else -> {
                    val stage = stagePrefixAscii(distanceMeters, maneuver)
                    "${asciiHeader(maneuver, roundaboutExit, stage)}\n$shortStreet$etaLine"
                }
            }
        }

        val title = if (strip) stripVietnamese(baseTitle) else baseTitle
        val body = if (strip) stripVietnamese(baseBody) else baseBody
        val actionLabel = if (strip) stripVietnamese(rawAction) else rawAction
        val streetLabel = if (strip) stripVietnamese(shortStreet) else shortStreet
        val etaLabel = if (strip) stripVietnamese(etaShort) else etaShort
        val badgeLabel = if (strip) stripVietnamese(badge) else badge

        val distanceLabel = when (maneuver) {
            ManeuverType.ARRIVE -> if (strip) "DA DEN" else "ĐÃ ĐẾN"
            ManeuverType.OFF_ROUTE -> if (distanceMeters != null) "${distanceMeters} m" else (if (strip) "LECH" else "LỆCH")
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
            maneuver = maneuver
        )
    }

    fun formatProgress(progress: ActiveNavProgress, settings: GNavSettings): Band6Payload {
        val targetStep = if (progress.arrived || progress.nextStep == null) {
            progress.currentStep
        } else {
            progress.nextStep
        }
        val maneuver = when {
            progress.arrived -> ManeuverType.ARRIVE
            progress.offRoute -> ManeuverType.OFF_ROUTE
            else -> targetStep.maneuver
        }
        val remainingMinutes = if (progress.totalRemainingSeconds > 0) {
            (progress.totalRemainingSeconds / 60.0).roundToInt().coerceAtLeast(1)
        } else {
            null
        }
        return format(
            maneuver = maneuver,
            distanceMeters = if (progress.arrived) 0 else progress.distanceToNextManeuverMeters,
            streetName = targetStep.streetName,
            remainingMinutes = remainingMinutes,
            roundaboutExit = targetStep.roundaboutExit,
            settings = settings
        )
    }

    private fun buildSimpleClearBody(
        maneuver: ManeuverType,
        distanceMeters: Int?,
        exit: Int?,
        shortStreet: String,
        etaLine: String
    ): String {
        if (maneuver == ManeuverType.OFF_ROUTE) return "ĐI SAI ĐƯỜNG\nTìm đường mới..."
        if (maneuver == ManeuverType.ARRIVE) return "ĐÃ ĐẾN NƠI\n$shortStreet"

        return when {
            // Stage 3: <= 50m -> Turn RIGHT NOW (2 lines, super crisp, zero clutter)
            distanceMeters != null && distanceMeters <= 50 -> when (maneuver) {
                ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> "RẼ NGAY! →→→\n$shortStreet"
                ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "←←← RẼ NGAY!\n$shortStreet"
                ManeuverType.U_TURN -> "↩ QUAY NGAY!\n$shortStreet"
                ManeuverType.ROUNDABOUT -> "→ RA VX L${exit ?: 2}!\n$shortStreet"
                else -> "↑ ĐI THẲNG\n$shortStreet"
            }

            // Stage 2: 51m - 250m -> PREPARE to turn
            distanceMeters != null && distanceMeters <= 250 -> when (maneuver) {
                ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT -> "CHUẨN BỊ →→\nRẼ PHẢI\n$shortStreet$etaLine"
                ManeuverType.TURN_LEFT, ManeuverType.SLIGHT_LEFT -> "←← CHUẨN BỊ\nRẼ TRÁI\n$shortStreet$etaLine"
                ManeuverType.U_TURN -> "↩ CHUẨN BỊ\nQUAY ĐẦU\n$shortStreet$etaLine"
                ManeuverType.ROUNDABOUT -> "CHUẨN BỊ VX\nLỐI RA ${exit ?: 2}\n$shortStreet$etaLine"
                else -> "↑↑ ĐI THẲNG\n$shortStreet$etaLine"
            }

            // Stage 1: > 250m or unknown distance -> early heads-up
            else -> when (maneuver) {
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

    fun maneuverLabel(maneuver: ManeuverType, exit: Int?): String = when (maneuver) {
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
        ManeuverType.UNKNOWN -> "Tiếp tục"
    }

    fun formatDistance(distanceMeters: Int?, maneuver: ManeuverType = ManeuverType.STRAIGHT): String {
        if (distanceMeters == null || maneuver == ManeuverType.ARRIVE) return ""
        return if (distanceMeters >= 1000) {
            String.format(Locale.US, "%.1f km", distanceMeters / 1000.0)
        } else {
            "$distanceMeters m"
        }
    }

    fun shortenStreetName(rawStreet: String): String {
        var s = rawStreet.trim()
            .replace(Regex(",.*$"), "")
            .trim()

        s = if (Regex("""^đường\s+số\s+\d+""", RegexOption.IGNORE_CASE).containsMatchIn(s)) {
            s.replace(Regex("""^đường\s+""", RegexOption.IGNORE_CASE), "Đ. ")
        } else {
            s.replace(Regex("""^(?:vào|theo|tại|đường)\s+""", RegexOption.IGNORE_CASE), "")
        }.trim()

        if (s.isEmpty()) s = rawStreet.trim().ifEmpty { "Lộ trình" }
        return if (s.length > 22) s.take(21).trim() + "…" else s
    }

    fun stripVietnamese(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        return normalized
            .replace(Regex("""[\u0300-\u036f]"""), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
    }

    private fun computeUrgency(distanceMeters: Int?, maneuver: ManeuverType): Pair<UrgencyLevel, String> =
        when {
            maneuver == ManeuverType.OFF_ROUTE -> UrgencyLevel.DANGER to "SAI ĐƯỜNG"
            maneuver == ManeuverType.ARRIVE -> UrgencyLevel.ARRIVED to "ĐÃ ĐẾN"
            maneuver == ManeuverType.STRAIGHT || maneuver == ManeuverType.ROUNDABOUT || maneuver == ManeuverType.START ->
                UrgencyLevel.INFO to ""
            distanceMeters != null && distanceMeters <= 50 -> UrgencyLevel.URGENT to "RẼ NGAY"
            distanceMeters != null && distanceMeters <= 250 -> UrgencyLevel.PREPARING to "CHUẨN BỊ"
            else -> UrgencyLevel.NORMAL to ""
        }
}
