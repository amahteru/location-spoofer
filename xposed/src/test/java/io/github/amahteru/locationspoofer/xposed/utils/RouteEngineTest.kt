package io.github.amahteru.locationspoofer.xposed.utils

import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteEngineTest {

    private fun points(vararg latLng: Pair<Double, Double>): List<LatLng> =
        latLng.map { (lat, lng) ->
            LatLng(lat, lng)
        }

    @Test
    fun `non route mode falls back to the raw config coordinate`() {
        val config = SpoofConfig(isRouteMode = false, lat = 31.5, lng = 120.5, simBearing = 88.0)
        val motion = RouteEngine.calculateCurrentPosition(config, now = 0L)
        assertEquals(31.5, motion.lat, 0.0)
        assertEquals(120.5, motion.lng, 0.0)
        assertEquals(88f, motion.bearing)
        assertEquals(0f, motion.speed)
    }

    @Test
    fun `route mode with fewer than two points falls back to the raw config coordinate`() {
        val config =
            SpoofConfig(
                isRouteMode = true,
                routePoints = points(1.0 to 2.0),
                lat = 31.5,
                lng = 120.5,
            )
        val motion = RouteEngine.calculateCurrentPosition(config, now = 0L)
        assertEquals(31.5, motion.lat, 0.0)
        assertEquals(120.5, motion.lng, 0.0)
    }

    @Test
    fun `straight two-point route starts at the first point`() {
        val start = 10.0 to 100.0
        val end = 10.02 to 100.0
        val config =
            SpoofConfig(
                isRouteMode = true,
                routePoints = points(start, end),
                speedMs = 10.0,
                startTimestamp = 0L,
            )
        val motion = RouteEngine.calculateCurrentPosition(config, now = 0L)
        assertEquals(start.first, motion.lat, 1e-6)
        assertEquals(start.second, motion.lng, 1e-6)
    }

    @Test
    fun `straight two-point route with stop_at_destination stops exactly at the last point`() {
        val start = 10.0 to 100.0
        val end = 10.02 to 100.0
        val config =
            SpoofConfig(
                isRouteMode = true,
                routePoints = points(start, end),
                speedMs = 10.0,
                startTimestamp = 1L,
                stopAtDestination = true,
            )
        val motion = RouteEngine.calculateCurrentPosition(config, now = 10_000_000L)
        assertEquals(end.first, motion.lat, 1e-6)
        assertEquals(end.second, motion.lng, 1e-6)
        assertEquals(0f, motion.speed)
    }

    @Test
    fun `closed loop route treats the near-identical last point as returning to the start`() {
        val a = 20.0 to 110.0
        val b = 20.01 to 110.0
        val c = 20.01 to 110.01
        val closeToA = 20.0 to 110.0
        val config =
            SpoofConfig(
                isRouteMode = true,
                routePoints = points(a, b, c, closeToA),
                speedMs = 5.0,
                startTimestamp = 0L,
            )
        val atStart = RouteEngine.calculateCurrentPosition(config, now = 0L)
        assertEquals(a.first, atStart.lat, 1e-6)
        assertEquals(a.second, atStart.lng, 1e-6)
        assertTrue(atStart.speed > 0f)
    }

    private fun joystickConfig(speed: Double, bearing: Double, startTimestamp: Long) =
        SpoofConfig(
            isRouteMode = false,
            simMode = "JOYSTICK",
            lat = 31.5,
            lng = 120.5,
            simBearing = bearing,
            speedMs = speed,
            startTimestamp = startTimestamp,
        )

    @Test
    fun `joystick mode extrapolates along the bearing between config writes`() {
        val motion =
            RouteEngine.calculateCurrentPosition(joystickConfig(5.0, 0.0, 1_000L), now = 2_000L)
        assertEquals(31.5 + 5.0 / 111_320.0, motion.lat, 1e-6)
        assertEquals(120.5, motion.lng, 1e-9)
        assertEquals(5f, motion.speed)
    }

    @Test
    fun `joystick extrapolation is capped when the app stops writing config`() {
        val capped =
            RouteEngine.calculateCurrentPosition(joystickConfig(5.0, 90.0, 1_000L), now = 61_000L)
        val atCap =
            RouteEngine.calculateCurrentPosition(joystickConfig(5.0, 90.0, 1_000L), now = 4_000L)
        assertEquals(atCap.lng, capped.lng, 1e-12)
        assertTrue(capped.lng > 120.5)
    }

    @Test
    fun `released joystick stays at the written coordinate`() {
        val motion =
            RouteEngine.calculateCurrentPosition(joystickConfig(0.0, 45.0, 1_000L), now = 5_000L)
        assertEquals(31.5, motion.lat, 0.0)
        assertEquals(120.5, motion.lng, 0.0)
        assertEquals(0f, motion.speed)
    }

    @Test
    fun `route resumes from the paused distance offset`() {
        val route = points(0.0 to 0.0, 0.01 to 0.0)
        fun cfg(offset: Double, start: Long) =
            SpoofConfig(
                isRouteMode = true,
                routePoints = route,
                speedMs = 2.0,
                startTimestamp = start,
                routeDistanceOffset = offset,
            )
        val paused = RouteEngine.calculateCurrentPosition(cfg(0.0, 1_000L), now = 101_000L)
        val resumed = RouteEngine.calculateCurrentPosition(cfg(200.0, 500_000L), now = 500_000L)
        assertEquals(paused.lat, resumed.lat, 1e-9)
        val later = RouteEngine.calculateCurrentPosition(cfg(200.0, 500_000L), now = 510_000L)
        assertEquals(220.0 / 111_320.0, later.lat, 2e-6)
    }

    @Test
    fun `route altitude follows the terrain within the configured range`() {
        fun cfg(variation: Double) =
            SpoofConfig(
                isRouteMode = true,
                routePoints = points(40.0 to 116.0, 40.05 to 116.0),
                speedMs = 1.4,
                startTimestamp = 1_000_000L,
                altitude = 80.0,
                realismLevel = 2,
                altitudeVariationM = variation,
            )
        assertEquals(80.0, RouteEngine.realisticAltitude(cfg(0.0), now = 2_000_000L), 0.0)

        val values =
            (0..3600 step 5).map {
                RouteEngine.realisticAltitude(cfg(30.0), now = 1_000_000L + it * 1000L)
            }
        assertTrue(values.all { it in 50.0..110.0 })
        assertTrue(values.max() - values.min() > 5.0)
        assertTrue(values.zipWithNext { a, b -> kotlin.math.abs(b - a) }.max() < 7 * 0.08 + 0.5)
    }
}
