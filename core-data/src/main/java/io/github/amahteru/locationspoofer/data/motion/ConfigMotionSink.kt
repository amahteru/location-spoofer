package io.github.amahteru.locationspoofer.data.motion

import io.github.amahteru.locationspoofer.data.model.RoutePoint
import io.github.amahteru.locationspoofer.data.repository.LocationRepository
import io.github.amahteru.locationspoofer.utils.ConfigManager
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng

class ConfigMotionSink(
    private val locationRepository: LocationRepository,
    private val configManager: ConfigManager,
) : MotionController.MotionSink {
    override suspend fun writeManual(
        lat: Double,
        lng: Double,
        bearing: Float,
        speedMs: Double,
        timestamp: Long,
    ) {
        locationRepository.patchConfig { config ->
            configManager
                .withPosition(config, lat, lng)
                .copy(
                    isRouteMode = false,
                    simMode = "JOYSTICK",
                    simBearing = bearing.toDouble(),
                    speedMs = speedMs,
                    startTimestamp = timestamp,
                )
        }
    }

    override suspend fun writeRoute(
        lat: Double,
        lng: Double,
        bearing: Float,
        preset: MotionController.SpeedPreset,
        points: List<RoutePoint>,
        startTimestamp: Long,
        distanceOffset: Double,
        stopAtDestination: Boolean,
    ) {
        val routePoints = points.map { LatLng(it.lat, it.lng) }
        locationRepository.patchConfig { config ->
            configManager
                .withPosition(config, lat, lng)
                .copy(
                    isRouteMode = true,
                    routePoints = routePoints,
                    simMode = preset.name,
                    simBearing = bearing.toDouble(),
                    speedMs = preset.speedMs,
                    startTimestamp = startTimestamp,
                    routeDistanceOffset = distanceOffset,
                    stopAtDestination = stopAtDestination,
                )
        }
    }

    override suspend fun saveRoute(name: String, points: List<RoutePoint>) {
        locationRepository.insertSavedRoute(name, points)
    }
}
