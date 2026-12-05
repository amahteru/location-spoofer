package io.github.amahteru.locationspoofer.data.motion

import io.github.amahteru.locationspoofer.data.model.RoutePoint
import io.github.amahteru.locationspoofer.data.repository.LocationRepository
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.ConfigManager
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
        val address = addressAt(lat, lng)
        locationRepository.patchConfig {
            it.copy(
                lat = lat,
                lng = lng,
                address = address,
                isRouteMode = false,
                simMode = SpoofConfig.SIM_MODE_JOYSTICK,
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
        val address = addressAt(lat, lng)
        locationRepository.patchConfig {
            it.copy(
                lat = lat,
                lng = lng,
                address = address,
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

    private suspend fun addressAt(lat: Double, lng: Double) =
        withContext(Dispatchers.IO) { configManager.addressAt(lat, lng) }
}
