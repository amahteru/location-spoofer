package io.github.amahteru.locationspoofer.utils

import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import kotlin.math.*

object GeoMath {
    const val EARTH_RADIUS_M = 6378137.0

    fun distance(a: LatLng, b: LatLng): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val h =
            sin(dLat / 2).pow(2) +
                cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).pow(2)
        return 2 * EARTH_RADIUS_M * atan2(sqrt(h), sqrt(1 - h))
    }

    fun bearing(from: LatLng, to: LatLng): Float {
        val lat1 = Math.toRadians(from.lat)
        val lat2 = Math.toRadians(to.lat)
        val dLng = Math.toRadians(to.lng - from.lng)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }

    fun destination(start: LatLng, bearingDeg: Double, meters: Double): LatLng {
        val angular = meters / EARTH_RADIUS_M
        val bearingRad = Math.toRadians(bearingDeg)
        val lat1 = Math.toRadians(start.lat)
        val lng1 = Math.toRadians(start.lng)
        val lat2 = asin(sin(lat1) * cos(angular) + cos(lat1) * sin(angular) * cos(bearingRad))
        val lng2 =
            lng1 +
                atan2(
                    sin(bearingRad) * sin(angular) * cos(lat1),
                    cos(angular) - sin(lat1) * sin(lat2),
                )
        return LatLng(Math.toDegrees(lat2), Math.toDegrees(lng2))
    }
}

class RoutePath(val points: List<LatLng>) {

    data class Position(val lat: Double, val lng: Double, val bearing: Float, val arrived: Boolean)

    private val closingGap: Double =
        if (points.size >= 2) GeoMath.distance(points.first(), points.last()) else 0.0
    val isClosedLoop: Boolean = points.size >= 2 && closingGap <= CLOSED_LOOP_MAX_GAP_M
    private val track: List<LatLng> =
        if (isClosedLoop && closingGap > 0.0) points + points.first() else points

    private val cumulative: DoubleArray =
        DoubleArray(track.size).also { cum ->
            for (i in 1 until track.size) cum[i] =
                cum[i - 1] + GeoMath.distance(track[i - 1], track[i])
        }

    val totalDistance: Double = if (points.isEmpty()) 0.0 else cumulative[points.lastIndex]
    private val loopDistance: Double = if (track.isEmpty()) 0.0 else cumulative.last()
    val isValid: Boolean
        get() = points.size >= 2 && totalDistance > 0.0

    fun positionAt(distanceTraveled: Double, stopAtDestination: Boolean): Position {
        require(isValid) { "route needs at least two distinct points" }
        val traveled = distanceTraveled.coerceAtLeast(0.0)

        if (stopAtDestination && traveled >= totalDistance) {
            val last = points.last()
            return Position(
                last.lat,
                last.lng,
                GeoMath.bearing(points[points.size - 2], last),
                arrived = true,
            )
        }

        val forward: Boolean
        val along: Double
        if (isClosedLoop) {
            forward = true
            along = traveled % loopDistance
        } else {
            val cycle = totalDistance * 2
            val inCycle = traveled % cycle
            forward = inCycle <= totalDistance
            along = if (forward) inCycle else cycle - inCycle
        }

        var seg = 0
        while (seg < track.size - 2 && cumulative[seg + 1] < along) seg++
        val from = track[seg]
        val to = track[seg + 1]
        val segLen = (cumulative[seg + 1] - cumulative[seg]).coerceAtLeast(0.0001)
        val ratio = ((along - cumulative[seg]) / segLen).coerceIn(0.0, 1.0)
        val bearing = if (forward) GeoMath.bearing(from, to) else GeoMath.bearing(to, from)
        return Position(
            from.lat + (to.lat - from.lat) * ratio,
            from.lng + (to.lng - from.lng) * ratio,
            bearing,
            arrived = false,
        )
    }

    companion object {
        const val CLOSED_LOOP_MAX_GAP_M = 15.0
    }
}
