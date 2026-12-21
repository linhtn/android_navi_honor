package com.band6.gnav.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathAndEngineTest {

    private fun sampleRoute(): NavRoute {
        val p0 = LatLng(21.0280, 105.8500)
        val p1 = LatLng(21.0280, 105.8520) // ~207m east
        val p2 = LatLng(21.0300, 105.8520) // ~222m north
        val step0 = RouteStep(0, ManeuverType.START, "Lê Thái Tổ", 207.0, 30.0, p0, listOf(p0, p1))
        val step1 = RouteStep(1, ManeuverType.TURN_RIGHT, "Đinh Tiên Hoàng", 222.0, 35.0, p1, listOf(p1, p2))
        val step2 = RouteStep(2, ManeuverType.ARRIVE, "Điểm đến", 0.0, 0.0, p2, listOf(p2))
        return NavRoute(0, "Lê Thái Tổ", 429.0, 65.0, listOf(p0, p1, p2), listOf(step0, step1, step2))
    }

    @Test
    fun haversineDistanceMatchesExpectedRange() {
        val d = GeoMath.distanceMeters(LatLng(21.0280, 105.8500), LatLng(21.0280, 105.8520))
        assertTrue("Expected ~207m, got $d", d in 200.0..215.0)
    }

    @Test
    fun interpolateMovesAlongPolyline() {
        val line = listOf(LatLng(21.0280, 105.8500), LatLng(21.0280, 105.8520))
        val (mid, bearing) = GeoMath.interpolateAlongPolyline(line, 103.5)
        assertEquals(105.8510, mid.lng, 0.0002)
        assertTrue("Heading east should be ~90deg, got $bearing", bearing in 85f..95f)
    }

    @Test
    fun engineShowsUpcomingTurnBeforeReachingIntersection() {
        val engine = GpsNavigationEngine(sampleRoute())
        val progress = engine.update(LatLng(21.0280, 105.8510))
        assertEquals(0, progress.currentStepIndex)
        assertEquals(ManeuverType.TURN_RIGHT, progress.nextStep?.maneuver)
        assertEquals("Đinh Tiên Hoàng", progress.nextStep?.streetName)
        assertTrue("Expected ~104m remaining, got ${progress.distanceToNextManeuverMeters}", progress.distanceToNextManeuverMeters in 95..115)
        assertFalse(progress.arrived)
        assertFalse(progress.offRoute)
    }

    @Test
    fun engineDetectsOffRouteAfterTwoConsecutiveFixes() {
        val engine = GpsNavigationEngine(sampleRoute())
        val farPoint = LatLng(21.0290, 105.8500) // ~111m away from route
        val first = engine.update(farPoint)
        assertFalse(first.offRoute)
        val second = engine.update(farPoint)
        assertTrue(second.offRoute)
    }

    @Test
    fun engineDetectsArrivalWithinRadius() {
        val engine = GpsNavigationEngine(sampleRoute())
        val progress = engine.update(LatLng(21.0299, 105.8520)) // ~11m from destination
        assertTrue(progress.arrived)
        assertEquals(0, progress.distanceToNextManeuverMeters)
    }
}
