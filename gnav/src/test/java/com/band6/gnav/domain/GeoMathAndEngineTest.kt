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
        val parallelStreet = LatLng(21.02836, 105.8500) // ~40m away (30m < 40m < 60m)
        val first = engine.update(parallelStreet)
        assertFalse(first.offRoute)
        val second = engine.update(parallelStreet)
        assertTrue(second.offRoute)
    }

    @Test
    fun engineDetectsArrivalWithinRadius() {
        val engine = GpsNavigationEngine(sampleRoute())
        val progress = engine.update(LatLng(21.0299, 105.8520)) // ~11m from destination
        assertTrue(progress.arrived)
        assertEquals(0, progress.distanceToNextManeuverMeters)
    }

    @Test
    fun engineDetectsSharpOffRouteImmediately() {
        val engine = GpsNavigationEngine(sampleRoute())
        val veryFar = LatLng(21.0290, 105.8500) // ~111m away (> 60m)
        val first = engine.update(veryFar)
        assertTrue(first.offRoute)
    }

    @Test
    fun findMatchingAlternativeRouteSnapsToSecondRoute() {
        val r1 = sampleRoute()
        val altP0 = LatLng(21.0280, 105.8500)
        val altP1 = LatLng(21.0295, 105.8500)
        val altP2 = LatLng(21.0300, 105.8520)
        val r2 = NavRoute(
            id = 1,
            summary = "Đường song song",
            totalDistanceMeters = 450.0,
            totalDurationSeconds = 70.0,
            geometry = listOf(altP0, altP1, altP2),
            steps = emptyList()
        )
        val riderOnAlt = LatLng(21.0295, 105.8501) // ~10m from r2, >150m from r1
        val matched = GpsNavigationEngine.findMatchingAlternativeRouteIndex(riderOnAlt, listOf(r1, r2), 0)
        assertEquals(1, matched)
    }

    @Test
    fun findMatchingAlternativeRouteSnapsWithin35mUrbanRadius() {
        val r1 = sampleRoute()
        val altP0 = LatLng(21.0280, 105.8500)
        val altP1 = LatLng(21.0295, 105.8500)
        val altP2 = LatLng(21.0300, 105.8520)
        val r2 = NavRoute(
            id = 1,
            summary = "Đường song song",
            totalDistanceMeters = 450.0,
            totalDurationSeconds = 70.0,
            geometry = listOf(altP0, altP1, altP2),
            steps = emptyList()
        )
        val riderSlightlyOffAlt = LatLng(21.0295, 105.8503) // ~31m from r2 (<35m), ~160m from r1
        val matched = GpsNavigationEngine.findMatchingAlternativeRouteIndex(riderSlightlyOffAlt, listOf(r1, r2), 0)
        assertEquals(1, matched)
    }

    @Test
    fun engineSkipsAheadWhenRiderTakesShortcutToLaterStep() {
        val p0 = LatLng(21.0280, 105.8500)
        val p1 = LatLng(21.0280, 105.8520)
        val p2 = LatLng(21.0290, 105.8520)
        val p3 = LatLng(21.0290, 105.8540)
        val p4 = LatLng(21.0310, 105.8540)
        val steps = listOf(
            RouteStep(0, ManeuverType.START, "Đường A", 207.0, 30.0, p0, listOf(p0, p1)),
            RouteStep(1, ManeuverType.TURN_LEFT, "Đường B", 111.0, 18.0, p1, listOf(p1, p2)),
            RouteStep(2, ManeuverType.TURN_RIGHT, "Đường C", 207.0, 30.0, p2, listOf(p2, p3)),
            RouteStep(3, ManeuverType.TURN_LEFT, "Đường D", 222.0, 35.0, p3, listOf(p3, p4)),
            RouteStep(4, ManeuverType.ARRIVE, "Đích", 0.0, 0.0, p4, listOf(p4))
        )
        val route = NavRoute(0, "Đường A", 747.0, 113.0, listOf(p0, p1, p2, p3, p4), steps)
        val engine = GpsNavigationEngine(route)

        // Rider cuts diagonally straight onto Đường C (step 2), skipping step 1
        val progress = engine.update(LatLng(21.0290, 105.8530))
        assertEquals(2, progress.currentStepIndex)
        assertEquals("Đường D", progress.nextStep?.streetName)
        assertFalse(progress.offRoute)
    }
}
