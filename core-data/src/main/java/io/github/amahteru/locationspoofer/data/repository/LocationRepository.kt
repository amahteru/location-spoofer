package io.github.amahteru.locationspoofer.data.repository

import android.content.Context
import io.github.amahteru.locationspoofer.data.db.SavedRouteDao
import io.github.amahteru.locationspoofer.data.db.SavedRouteEntity
import io.github.amahteru.locationspoofer.data.model.RootSetupTestResult
import io.github.amahteru.locationspoofer.data.model.RoutePoint
import io.github.amahteru.locationspoofer.data.state.SpoofingState
import io.github.amahteru.locationspoofer.utils.ConfigManager
import io.github.amahteru.locationspoofer.utils.LSPosedManager
import io.github.amahteru.locationspoofer.utils.RootManager
import io.github.amahteru.locationspoofer.utils.SettingsManager
import org.json.JSONArray
import org.json.JSONObject

data class ActiveRoute(
    val points: List<RoutePoint>,
    val simMode: String,
    val speedMs: Double,
    val startTimestamp: Long,
    val distanceOffset: Double,
    val stopAtDestination: Boolean,
    val useRealRoute: Boolean
)

class LocationRepository(
    private val configManager: ConfigManager,
    private val rootManager: RootManager,
    private val lsposedManager: LSPosedManager,
    private val settingsManager: SettingsManager,
    private val savedRouteDao: SavedRouteDao,
    private val spoofingServiceController: SpoofingServiceController
) {
    suspend fun checkRootAccess(): Boolean = rootManager.checkRootAccess()

    suspend fun testRootSetup(): RootSetupTestResult = rootManager.testRootSetup()

    suspend fun forceStopApps(packages: List<String>) = rootManager.forceStopApps(packages)

    suspend fun recoverAfterBoot(context: Context): Boolean {
        val hasRoot = rootManager.checkRootAccess()

        val desired = configManager.desiredConfig()
        val active = desired?.optBoolean("active", false) ?: settingsManager.isSpoofingActive
        if (active && desired != null) {
            restoreSpoofingState(desired)
            spoofingServiceController.startForeground(context, SpoofingState.latitude, SpoofingState.longitude)
        } else if (active) {
            val lastLat = settingsManager.lastSpoofedLat.toDoubleOrNull() ?: 0.0
            val lastLng = settingsManager.lastSpoofedLng.toDoubleOrNull() ?: 0.0
            if (lastLat != 0.0 && lastLng != 0.0) {
                startSpoofing(
                    context, lastLat, lastLng,
                    "STILL", 0f, System.currentTimeMillis(),
                    emptyList(), false,
                    mockWifi = settingsManager.mockWifi,
                    mockCell = settingsManager.mockCell,
                    mockBluetooth = settingsManager.mockBluetooth,
                    enableJitter = settingsManager.enableJitter
                )
            }
        } else if (spoofingServiceController.isRunning) {
            stopSpoofing(context)
        }

        return hasRoot
    }

    private fun restoreSpoofingState(config: JSONObject) {
        SpoofingState.isActive = true
        SpoofingState.latitude = config.optDouble("lat", 0.0)
        SpoofingState.longitude = config.optDouble("lng", 0.0)
        SpoofingState.simMode = config.optString("sim_mode", "STILL")
        SpoofingState.simBearing = config.optDouble("sim_bearing", 0.0).toFloat()
        SpoofingState.startTimestamp = config.optLong("start_timestamp", 0L)
        SpoofingState.routeJson = config.optJSONArray("route_points")?.toString() ?: "[]"
        SpoofingState.isRouteMode = config.optBoolean("is_route_mode", false)
        SpoofingState.routeDistanceOffset = config.optDouble("route_distance_offset", 0.0)
        SpoofingState.wifiJson = config.optJSONObject("wifi_json")?.toString() ?: "{}"
        SpoofingState.cellJson = config.optJSONArray("cell_json")?.toString() ?: "[]"
        SpoofingState.bluetoothJson = config.optJSONArray("bluetooth_json")?.toString() ?: "[]"
        SpoofingState.enableJitter = config.optBoolean("enable_jitter", true)
        SpoofingState.realismLevel = config.optInt("realism_level", -1)
        SpoofingState.speedFluctuationPct = config.optInt("speed_fluctuation_pct", -1)
    }

    fun isModuleActive(): Boolean = lsposedManager.isModuleActive()

    suspend fun startSpoofing(
        context: Context,
        lat: Double,
        lng: Double,
        simMode: String,
        simBearing: Float,
        startTime: Long,
        routePoints: List<RoutePoint>,
        isRouteMode: Boolean,
        wifiJson: String = "{}",
        cellJson: String = "[]",
        bluetoothJson: String = "[]",
        mockWifi: Boolean = true,
        mockCell: Boolean = true,
        mockBluetooth: Boolean = true,
        enableJitter: Boolean = true,
        speedMs: Double = 0.0,
        stopAtDestination: Boolean = false,
        useRealRoute: Boolean = false
    ) {
        SpoofingState.isActive = true
        SpoofingState.latitude = lat
        SpoofingState.longitude = lng
        SpoofingState.startTimestamp = startTime
        SpoofingState.realismLevel = settingsManager.realismLevel
        SpoofingState.speedFluctuationPct = settingsManager.speedFluctuationPct
        SpoofingState.routeDistanceOffset = 0.0
        SpoofingState.simMode = simMode
        SpoofingState.simBearing = simBearing
        SpoofingState.wifiJson = wifiJson
        SpoofingState.cellJson = cellJson
        SpoofingState.bluetoothJson = bluetoothJson
        SpoofingState.routeJson = routePointsToJson(routePoints)
        SpoofingState.isRouteMode = isRouteMode
        SpoofingState.enableJitter = enableJitter

        rootManager.clearMockLocationApp()

        val alt = settingsManager.altitude.toDoubleOrNull() ?: 0.0
        val satCount = settingsManager.satelliteCount.toIntOrNull() ?: 20
        configManager.saveConfig(
            lat,
            lng,
            true,
            simMode,
            simBearing,
            startTime,
            routePoints,
            isRouteMode,
            SpoofingState.wifiJson,
            SpoofingState.cellJson,
            SpoofingState.bluetoothJson,
            mockWifi,
            mockCell,
            mockBluetooth,
            enableJitter,
            alt,
            satCount,
            speedMs,
            stopAtDestination,
            useRealRoute
        )

        spoofingServiceController.startForeground(context, lat, lng)
    }

    fun activeRoute(): ActiveRoute? {
        val config = configManager.desiredConfig() ?: return null
        if (!config.optBoolean("active", false) || !config.optBoolean("is_route_mode", false)) return null
        val array = config.optJSONArray("route_points") ?: return null
        val points = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
            .map { RoutePoint(it.optDouble("lat", 0.0), it.optDouble("lng", 0.0)) }
        if (points.size < 2) return null
        return ActiveRoute(
            points = points,
            simMode = config.optString("sim_mode", "WALKING"),
            speedMs = config.optDouble("speed_m_s", 0.0),
            startTimestamp = config.optLong("start_timestamp", 0L),
            distanceOffset = config.optDouble("route_distance_offset", 0.0),
            stopAtDestination = config.optBoolean("stop_at_destination", false),
            useRealRoute = config.optBoolean("use_real_route", false)
        )
    }

    suspend fun stopSpoofing(context: Context) {
        SpoofingState.isActive = false
        SpoofingState.latitude = 0.0
        SpoofingState.longitude = 0.0
        SpoofingState.wifiJson = "{}"
        SpoofingState.cellJson = "[]"
        SpoofingState.bluetoothJson = "[]"
        SpoofingState.routeJson = "[]"
        SpoofingState.isRouteMode = false
        configManager.saveConfig(0.0, 0.0, false)

        spoofingServiceController.stop(context)
        rootManager.clearMockLocationApp()
    }

    fun startCollectionService(context: Context) = spoofingServiceController.startCollection(context)

    fun stopCollectionService(context: Context) = spoofingServiceController.stopCollection(context)

    val isFloatingJoystickShowing: Boolean get() = spoofingServiceController.isFloatingJoystickShowing

    fun setFloatingJoystickVisible(context: Context, visible: Boolean) =
        spoofingServiceController.setFloatingJoystickVisible(context, visible)

    suspend fun patchConfig(mutate: (JSONObject) -> Unit): Boolean = configManager.patchConfig(mutate)

    val configWriteFailures get() = configManager.writeFailures

    suspend fun updateEnvironment(
        wifiJson: String,
        cellJson: String,
        bluetoothJson: String,
        mockWifi: Boolean,
        mockCell: Boolean,
        mockBluetooth: Boolean
    ) {
        SpoofingState.wifiJson = wifiJson
        SpoofingState.cellJson = cellJson
        SpoofingState.bluetoothJson = bluetoothJson
        configManager.patchConfig {
            configManager.putEnvironment(it, wifiJson, cellJson, bluetoothJson)
            it.put("mock_wifi", mockWifi)
            it.put("mock_cell", mockCell)
            it.put("mock_bluetooth", mockBluetooth)
        }
    }

    suspend fun updateConfig(
        lat: Double,
        lng: Double,
        simMode: String,
        simBearing: Float,
        startTime: Long,
        routePoints: List<RoutePoint>,
        isRouteMode: Boolean,
        wifiJson: String = SpoofingState.wifiJson,
        cellJson: String = SpoofingState.cellJson,
        bluetoothJson: String = SpoofingState.bluetoothJson,
        mockWifi: Boolean = true,
        mockCell: Boolean = true,
        mockBluetooth: Boolean = true,
        enableJitter: Boolean = true,
        speedMs: Double = 0.0,
        stopAtDestination: Boolean = false
    ) {
        SpoofingState.latitude = lat
        SpoofingState.longitude = lng
        SpoofingState.startTimestamp = startTime
        SpoofingState.simMode = simMode
        SpoofingState.simBearing = simBearing
        SpoofingState.routeJson = routePointsToJson(routePoints)
        SpoofingState.isRouteMode = isRouteMode
        SpoofingState.wifiJson = wifiJson
        SpoofingState.cellJson = cellJson
        SpoofingState.bluetoothJson = bluetoothJson
        SpoofingState.enableJitter = enableJitter
        val alt = settingsManager.altitude.toDoubleOrNull() ?: 0.0
        val satCount = settingsManager.satelliteCount.toIntOrNull() ?: 20
        configManager.saveConfig(
            lat,
            lng,
            true,
            simMode,
            simBearing,
            startTime,
            routePoints,
            isRouteMode,
            SpoofingState.wifiJson,
            SpoofingState.cellJson,
            SpoofingState.bluetoothJson,
            mockWifi,
            mockCell,
            mockBluetooth,
            enableJitter,
            alt,
            satCount,
            speedMs,
            stopAtDestination
        )
    }

    private fun routePointsToJson(points: List<RoutePoint>): String {
        val arr = JSONArray()
        points.forEach { p ->
            arr.put(JSONObject().apply {
                put("lat", p.lat)
                put("lng", p.lng)
            })
        }
        return arr.toString()
    }

    fun getSavedRoutes(): kotlinx.coroutines.flow.Flow<List<SavedRouteEntity>> {
        return savedRouteDao.getAllSavedRoutes()
    }

    suspend fun getAllSavedRoutesList(): List<SavedRouteEntity> {
        return savedRouteDao.getAllSavedRoutesList()
    }

    suspend fun insertSavedRoute(name: String, points: List<RoutePoint>) {
        val pointsJson = routePointsToJson(points)
        savedRouteDao.insertSavedRoute(
            SavedRouteEntity(
                name = name,
                pointsJson = pointsJson
            )
        )
    }

    suspend fun insertSavedRouteEntity(route: SavedRouteEntity) {
        savedRouteDao.insertSavedRoute(route)
    }

    suspend fun getSavedRoute(id: Long): SavedRouteEntity? = savedRouteDao.getSavedRoute(id)

    suspend fun renameSavedRoute(id: Long, name: String) {
        savedRouteDao.renameSavedRoute(id, name)
    }

    suspend fun deleteSavedRoute(id: Long) {
        savedRouteDao.deleteSavedRoute(id)
    }
}
