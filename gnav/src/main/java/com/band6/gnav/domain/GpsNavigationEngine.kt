package com.band6.gnav.domain

import kotlin.math.roundToInt

/**
 * Stateful GPS progress tracker over an active [NavRoute].
 *
 * Uses OSRM step offset semantics: while the rider travels along `steps[currentSegmentStepIndex]`,
 * the upcoming maneuver to display and push to HONOR Band 6 is `steps[currentSegmentStepIndex + 1]`.
 */
class GpsNavigationEngine(private val route: NavRoute) {

    private var currentSegmentStepIndex: Int = 0
    private var offRouteStrikes: Int = 0

    companion object {
        private const val ADVANCE_TO_MANEUVER_METERS = 22.0
        private const val REMAINING_ADVANCE_METERS = 15.0
        private const val ARRIVAL_RADIUS_METERS = 25.0
        private const val OFF_ROUTE_THRESHOLD_METERS = 30.0
        private const val FAST_OFF_ROUTE_METERS = 60.0
        private const val OFF_ROUTE_STRIKES_REQUIRED = 2

        /**
         * Returns the index of another candidate route if the rider appears to have intentionally
         * turned onto it (within 25m of that route and > 28m away from the current route).
         */
        fun findMatchingAlternativeRouteIndex(
            location: LatLng,
            routes: List<NavRoute>,
            currentIndex: Int
        ): Int? {
            val currentRoute = routes.getOrNull(currentIndex) ?: return null
            val distCurrent = GeoMath.distanceToPolylineMeters(location, currentRoute.geometry)
            if (distCurrent <= 28.0) return null

            var bestIdx: Int? = null
            var bestDist = 25.0
            routes.forEachIndexed { idx, candidate ->
                if (idx == currentIndex || candidate.geometry.size < 2) return@forEachIndexed
                val d = GeoMath.distanceToPolylineMeters(location, candidate.geometry)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = idx
                }
            }
            return bestIdx
        }
    }

    fun update(location: LatLng): ActiveNavProgress {
        val steps = route.steps
        val destination = route.geometry.lastOrNull() ?: steps.last().maneuverLocation
        val directDistToDest = GeoMath.distanceMeters(location, destination)

        // Advance step when arriving at or passing the upcoming maneuver point
        while (currentSegmentStepIndex < steps.lastIndex - 1) {
            val currentStep = steps[currentSegmentStepIndex]
            val nextStep = steps[currentSegmentStepIndex + 1]
            val remCurrent = GeoMath.remainingDistanceAlongStepMeters(location, currentStep)
            val distToNextManeuver = GeoMath.distanceMeters(location, nextStep.maneuverLocation)
            val distToCurrentLine = GeoMath.distanceToPolylineMeters(location, currentStep.geometry)
            val distToNextLine = GeoMath.distanceToPolylineMeters(location, nextStep.geometry)

            val closerToNext = distToNextLine + 15.0 < distToCurrentLine && distToNextLine <= 35.0
            if (distToNextManeuver <= ADVANCE_TO_MANEUVER_METERS || remCurrent <= REMAINING_ADVANCE_METERS || closerToNext) {
                currentSegmentStepIndex++
            } else {
                break
            }
        }

        val currentStep = steps[currentSegmentStepIndex]
        val remainingOnCurrent = GeoMath.remainingDistanceAlongStepMeters(location, currentStep)
        val upcomingStepIndex = (currentSegmentStepIndex + 1).coerceAtMost(steps.lastIndex)
        val upcomingStep = if (steps.size > 1) steps[upcomingStepIndex] else currentStep

        // Compute total remaining distance & proportional duration
        var totalRemaining = remainingOnCurrent
        var remainingSeconds = if (currentStep.distanceMeters > 1.0) {
            currentStep.durationSeconds * (remainingOnCurrent / currentStep.distanceMeters).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        for (i in (currentSegmentStepIndex + 1) until steps.size) {
            totalRemaining += steps[i].distanceMeters
            remainingSeconds += steps[i].durationSeconds
        }

        // Arrival check
        val arrived = directDistToDest <= ARRIVAL_RADIUS_METERS ||
            (currentSegmentStepIndex >= steps.lastIndex - 1 && remainingOnCurrent <= ARRIVAL_RADIUS_METERS)

        // Off-route detection: faster switching on parallel streets (>30m x 2 fixes OR >60m immediately)
        val distToRoute = GeoMath.distanceToPolylineMeters(location, route.geometry)
        if (!arrived && distToRoute > OFF_ROUTE_THRESHOLD_METERS) {
            offRouteStrikes = if (distToRoute >= FAST_OFF_ROUTE_METERS) OFF_ROUTE_STRIKES_REQUIRED else offRouteStrikes + 1
        } else {
            offRouteStrikes = 0
        }
        val offRoute = !arrived && offRouteStrikes >= OFF_ROUTE_STRIKES_REQUIRED

        return ActiveNavProgress(
            currentStepIndex = currentSegmentStepIndex,
            currentStep = currentStep,
            nextStep = if (steps.size > 1) upcomingStep else null,
            distanceToNextManeuverMeters = if (arrived) 0 else remainingOnCurrent.roundToInt().coerceAtLeast(0),
            totalRemainingMeters = if (arrived) 0 else totalRemaining.roundToInt().coerceAtLeast(0),
            totalRemainingSeconds = if (arrived) 0 else remainingSeconds.roundToInt().coerceAtLeast(0),
            offRoute = offRoute,
            arrived = arrived
        )
    }

    fun reset() {
        currentSegmentStepIndex = 0
        offRouteStrikes = 0
    }
}
