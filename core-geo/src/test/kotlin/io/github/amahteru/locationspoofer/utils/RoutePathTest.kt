package io.github.amahteru.locationspoofer.utils

import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePathTest {

    private val a = LatLng(30.0, 120.0)
    private val b = GeoMath.destination(a, 90.0, 1000.0)

    @Test
    fun `destination and distance are consistent`() {
        assertEquals(1000.0, GeoMath.distance(a, b), 0.01)
        assertEquals(90.0, GeoMath.bearing(a, b).toDouble(), 0.01)
    }

    @Test
    fun `open route goes back and forth`() {
        val path = RoutePath(listOf(a, b))
        assertFalse(path.isClosedLoop)
        val out = path.positionAt(400.0, stopAtDestination = false)
        assertEquals(400.0, GeoMath.distance(a, LatLng(out.lat, out.lng)), 0.5)
        assertEquals(90.0, out.bearing.toDouble(), 0.5)
        val back = path.positionAt(1600.0, stopAtDestination = false)
        assertEquals(400.0, GeoMath.distance(a, LatLng(back.lat, back.lng)), 0.5)
        assertEquals(270.0, back.bearing.toDouble(), 0.5)
    }

    @Test
    fun `closed loop keeps going forward`() {
        val c = GeoMath.destination(b, 0.0, 1000.0)
        val path = RoutePath(listOf(a, b, c, a))
        assertTrue(path.isClosedLoop)
        val lap = path.positionAt(path.totalDistance + 300.0, stopAtDestination = false)
        assertEquals(300.0, GeoMath.distance(a, LatLng(lap.lat, lap.lng)), 0.5)
    }

    @Test
    fun `near-closed loop walks the closing gap instead of jumping`() {
        val c = GeoMath.destination(b, 0.0, 1000.0)
        val nearA = GeoMath.destination(a, 0.0, 12.0)
        val path = RoutePath(listOf(a, b, c, nearA))
        assertTrue(path.isClosedLoop)
        val inGap = path.positionAt(path.totalDistance + 6.0, stopAtDestination = false)
        assertEquals(6.0, GeoMath.distance(a, LatLng(inGap.lat, inGap.lng)), 0.5)
        assertEquals(180.0, inGap.bearing.toDouble(), 0.5)
        val lap = path.positionAt(path.totalDistance + 12.0 + 300.0, stopAtDestination = false)
        assertEquals(300.0, GeoMath.distance(a, LatLng(lap.lat, lap.lng)), 0.5)
    }

    @Test
    fun `gap beyond the threshold is not a loop`() {
        val c = GeoMath.destination(b, 0.0, 1000.0)
        val farFromA = GeoMath.destination(a, 0.0, RoutePath.CLOSED_LOOP_MAX_GAP_M + 1.0)
        assertFalse(RoutePath(listOf(a, b, c, farFromA)).isClosedLoop)
    }

    @Test
    fun `stops at the destination when requested`() {
        val path = RoutePath(listOf(a, b))
        val end = path.positionAt(5000.0, stopAtDestination = true)
        assertTrue(end.arrived)
        assertEquals(b.lat, end.lat, 1e-9)
        assertEquals(b.lng, end.lng, 1e-9)
    }
}
