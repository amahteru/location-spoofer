package io.github.amahteru.locationspoofer.xposed.utils

import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.AltitudeModel
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import io.github.amahteru.locationspoofer.utils.GeoMath
import io.github.amahteru.locationspoofer.utils.MotionRealism
import io.github.amahteru.locationspoofer.utils.RoutePath

data class SpoofedMotion(
    val lat: Double,
    val lng: Double,
    val bearing: Float,
    val speed: Float,
)

object RouteEngine {
    private const val JOYSTICK_MAX_EXTRAPOLATION_MS = 3000L

    @Volatile private var cachedPath: RoutePath? = null

    private fun routePath(routePoints: List<LatLng>): RoutePath =
        cachedPath?.takeIf { it.points === routePoints }
            ?: RoutePath(routePoints).also { cachedPath = it }

    private fun extrapolateJoystick(
        config: SpoofConfig,
        now: Long,
        base: LatLng,
        bearing: Float,
    ): SpoofedMotion {
        val speed = config.speedMs
        val startTime = config.startTimestamp
        if (speed <= 0.0 || startTime <= 0L) return SpoofedMotion(base.lat, base.lng, bearing, 0f)

        val elapsedSec = (now - startTime).coerceIn(0L, JOYSTICK_MAX_EXTRAPOLATION_MS) / 1000.0
        val pos = GeoMath.destination(base, bearing.toDouble(), speed * elapsedSec)
        return SpoofedMotion(pos.lat, pos.lng, bearing, speed.toFloat())
    }

    fun calculateCurrentPosition(
        config: SpoofConfig,
        now: Long = System.currentTimeMillis(),
    ): SpoofedMotion {
        val base = LatLng(config.lat, config.lng)
        val baseBearing = config.simBearing.toFloat()
        val routeArray = config.routePoints

        if (!config.isRouteMode || routeArray.size < 2) {
            if (config.simMode == SpoofConfig.SIM_MODE_JOYSTICK) {
                return extrapolateJoystick(config, now, base, baseBearing)
            }
            return SpoofedMotion(base.lat, base.lng, baseBearing, 0f)
        }

        val path = routePath(routeArray)
        if (!path.isValid) return SpoofedMotion(base.lat, base.lng, baseBearing, 0f)

        val speed = config.speedMs.coerceAtLeast(0.1)
        val rawStartTime = config.startTimestamp
        val startTime = if (rawStartTime > 0L) rawStartTime else now
        val elapsedSec = (now - startTime).coerceAtLeast(0L) / 1000.0
        val realism = realismSession(config, startTime)
        val offset = config.routeDistanceOffset.coerceAtLeast(0.0)
        val traveled = offset + realism.distance(speed, elapsedSec)

        val pos = path.positionAt(traveled, config.stopAtDestination)
        val currentSpeed = if (pos.arrived) 0f else realism.speed(speed, elapsedSec).toFloat()
        return SpoofedMotion(pos.lat, pos.lng, pos.bearing, currentSpeed)
    }

    fun movingSeconds(config: SpoofConfig, now: Long): Double {
        val elapsedSec = (now - config.startTimestamp).coerceAtLeast(0L) / 1000.0
        if (!config.isRouteMode || !config.stopAtDestination) return elapsedSec
        val path = routePath(config.routePoints).takeIf { it.isValid } ?: return elapsedSec
        val remaining = (path.totalDistance - config.routeDistanceOffset).coerceAtLeast(0.0)
        val speed = config.speedMs.coerceAtLeast(0.1)
        return minOf(elapsedSec, realismSession(config).timeToTravel(speed, remaining))
    }

    fun realisticAltitude(config: SpoofConfig, now: Long = System.currentTimeMillis()): Double {
        val base = config.altitude
        val drift = MotionRealism.Level.fromId(config.realismLevel).altitudeAmplitudeM
        val variation = config.altitudeVariationM
        if (variation <= 0.0) return base
        val pos = calculateCurrentPosition(config, now)
        return AltitudeModel.altitude(base, variation, drift, pos.lat, pos.lng, now)
    }

    fun realismSession(
        config: SpoofConfig,
        startTimestamp: Long = config.startTimestamp,
    ): MotionRealism.Session =
        MotionRealism.session(
            startTimestamp,
            config.realismLevel,
            config.speedFluctuationPct,
        )
}
