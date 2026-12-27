package io.github.amahteru.locationspoofer.data.motion

import io.github.amahteru.locationspoofer.data.repository.LocationRepository
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.ConfigManager
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ConfigMotionSink(
    private val locationRepository: LocationRepository,
    private val configManager: ConfigManager,
) {
    suspend fun write(state: MotionController.State, speedMs: Double, timestamp: Long) {
        val address = addressAt(state.lat, state.lng)
        val route = state.route
        val following = state.mode == MotionController.Mode.ROUTE && route != null
        locationRepository.patchConfig {
            it.copy(
                lat = state.lat,
                lng = state.lng,
                address = address,
                simMode = if (following) state.preset.name else SpoofConfig.SIM_MODE_JOYSTICK,
                simBearing = state.bearing.toDouble(),
                speedMs = if (following) state.preset.speedMs else speedMs,
                startTimestamp = if (following) route.startTimestamp else timestamp,
                isRouteMode = following,
                routePoints = route?.path?.points.orEmpty(),
                routeDistanceOffset = route?.offset ?: 0.0,
                routeSimMode = state.preset.name,
                routeSpeedMs = state.preset.speedMs,
                stopAtDestination = route?.stopAtDestination == true,
            )
        }
    }

    suspend fun saveRoute(name: String, points: List<LatLng>) {
        locationRepository.insertSavedRoute(name, points)
    }

    private suspend fun addressAt(lat: Double, lng: Double) =
        withContext(Dispatchers.IO) { configManager.addressAt(lat, lng) }
}
