package com.band6.gnav.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

object GeoMath {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun distanceMeters(a: LatLng, b: LatLng): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val sinLat = sin(dLat / 2.0)
        val sinLng = sin(dLng / 2.0)
        val h = sinLat * sinLat + cos(lat1) * cos(lat2) * sinLng * sinLng
        val c = 2.0 * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
        return EARTH_RADIUS_METERS * c
    }

    fun bearingDegrees(from: LatLng, to: LatLng): Float {
        val lat1 = Math.toRadians(from.lat)
        val lat2 = Math.toRadians(to.lat)
        val dLng = Math.toRadians(to.lng - from.lng)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg + 360.0) % 360.0).toFloat()
    }

    fun distanceToSegmentMeters(p: LatLng, a: LatLng, b: LatLng): Double {
        val refLatRad = Math.toRadians((a.lat + b.lat + p.lat) / 3.0)
        val cosLat = cos(refLatRad)
        val metersPerDegLat = Math.toRadians(1.0) * EARTH_RADIUS_METERS
        val metersPerDegLng = metersPerDegLat * cosLat

        val px = (p.lng - a.lng) * metersPerDegLng
        val py = (p.lat - a.lat) * metersPerDegLat
        val bx = (b.lng - a.lng) * metersPerDegLng
        val by = (b.lat - a.lat) * metersPerDegLat

        val lenSq = bx * bx + by * by
        if (lenSq <= 1e-6) {
            return hypot(px, py)
        }
        val t = ((px * bx + py * by) / lenSq).coerceIn(0.0, 1.0)
        val projX = t * bx
        val projY = t * by
        return hypot(px - projX, py - projY)
    }

    fun distanceToPolylineMeters(p: LatLng, line: List<LatLng>): Double {
        if (line.isEmpty()) return Double.MAX_VALUE
        if (line.size == 1) return distanceMeters(p, line[0])
        var best = Double.MAX_VALUE
        for (i in 0 until line.lastIndex) {
            val d = distanceToSegmentMeters(p, line[i], line[i + 1])
            if (d < best) best = d
        }
        return best
    }

    fun polylineLengthMeters(line: List<LatLng>): Double {
        if (line.size < 2) return 0.0
        var sum = 0.0
        for (i in 0 until line.lastIndex) {
            sum += distanceMeters(line[i], line[i + 1])
        }
        return sum
    }

    /**
     * Projects [p] onto the closest segment of [step.geometry] and sums the remaining distance
     * from that projection to the end of the step.
     */
    fun remainingDistanceAlongStepMeters(p: LatLng, step: RouteStep): Double {
        val geom = step.geometry
        if (geom.size < 2) {
            return distanceMeters(p, step.maneuverLocation).coerceAtMost(step.distanceMeters.coerceAtLeast(0.0))
        }

        var bestSegIndex = 0
        var bestT = 0.0
        var bestDist = Double.MAX_VALUE

        for (i in 0 until geom.lastIndex) {
            val a = geom[i]
            val b = geom[i + 1]
            val refLatRad = Math.toRadians((a.lat + b.lat + p.lat) / 3.0)
            val cosLat = cos(refLatRad)
            val metersPerDegLat = Math.toRadians(1.0) * EARTH_RADIUS_METERS
            val metersPerDegLng = metersPerDegLat * cosLat

            val px = (p.lng - a.lng) * metersPerDegLng
            val py = (p.lat - a.lat) * metersPerDegLat
            val bx = (b.lng - a.lng) * metersPerDegLng
            val by = (b.lat - a.lat) * metersPerDegLat

            val lenSq = bx * bx + by * by
            val t = if (lenSq <= 1e-6) 0.0 else ((px * bx + py * by) / lenSq).coerceIn(0.0, 1.0)
            val d = hypot(px - t * bx, py - t * by)
            if (d < bestDist) {
                bestDist = d
                bestSegIndex = i
                bestT = t
            }
        }

        val segStart = geom[bestSegIndex]
        val segEnd = geom[bestSegIndex + 1]
        val proj = LatLng(
            lat = segStart.lat + (segEnd.lat - segStart.lat) * bestT,
            lng = segStart.lng + (segEnd.lng - segStart.lng) * bestT
        )

        var remaining = distanceMeters(proj, segEnd)
        for (i in (bestSegIndex + 1) until geom.lastIndex) {
            remaining += distanceMeters(geom[i], geom[i + 1])
        }
        return remaining.coerceAtLeast(0.0)
    }

    /**
     * Returns (interpolated position, heading bearing in degrees) along [line] at [traveledMeters].
     */
    fun interpolateAlongPolyline(line: List<LatLng>, traveledMeters: Double): Pair<LatLng, Float> {
        if (line.isEmpty()) return LatLng(21.0285, 105.8542) to 0f
        if (line.size == 1) return line[0] to 0f
        if (traveledMeters <= 0.0) {
            return line[0] to bearingDegrees(line[0], line[1])
        }

        var acc = 0.0
        for (i in 0 until line.lastIndex) {
            val a = line[i]
            val b = line[i + 1]
            val segLen = distanceMeters(a, b)
            if (segLen <= 1e-3) continue
            if (acc + segLen >= traveledMeters) {
                val frac = ((traveledMeters - acc) / segLen).coerceIn(0.0, 1.0)
                val pos = LatLng(
                    lat = a.lat + (b.lat - a.lat) * frac,
                    lng = a.lng + (b.lng - a.lng) * frac
                )
                return pos to bearingDegrees(a, b)
            }
            acc += segLen
        }

        val last = line.last()
        val prev = line[line.lastIndex - 1]
        return last to bearingDegrees(prev, last)
    }
}
