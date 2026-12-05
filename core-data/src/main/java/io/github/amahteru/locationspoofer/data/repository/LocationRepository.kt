package io.github.amahteru.locationspoofer.data.repository

import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.util.Log
import io.github.amahteru.locationspoofer.data.db.SavedRouteDao
import io.github.amahteru.locationspoofer.data.db.SavedRouteEntity
import io.github.amahteru.locationspoofer.data.model.RootSetupTestResult
import io.github.amahteru.locationspoofer.data.model.RoutePoint
import io.github.amahteru.locationspoofer.data.state.SpoofingState
import io.github.amahteru.locationspoofer.model.SignalEnvironment
import io.github.amahteru.locationspoofer.model.SpoofConfig
import io.github.amahteru.locationspoofer.utils.ConfigManager
import io.github.amahteru.locationspoofer.utils.RootManager
import io.github.amahteru.locationspoofer.utils.SettingsManager
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

data class ActiveRoute(
    val points: List<RoutePoint>,
    val simMode: String,
    val speedMs: Double,
    val startTimestamp: Long,
    val distanceOffset: Double,
    val stopAtDestination: Boolean,
    val useRealRoute: Boolean,
)

class LocationRepository(
    private val configManager: ConfigManager,
    private val rootManager: RootManager,
    private val settingsManager: SettingsManager,
    private val savedRouteDao: SavedRouteDao,
    private val spoofingServiceController: SpoofingServiceController,
) {
    suspend fun checkRootAccess(): Boolean = rootManager.checkRootAccess()

    suspend fun testRootSetup(): RootSetupTestResult = rootManager.testRootSetup()

    suspend fun forceStopApps(packages: List<String>) = rootManager.forceStopApps(packages)

    suspend fun recoverAfterBoot(context: Context): Boolean {
        val hasRoot = rootManager.checkRootAccess()

        val desired = configManager.desiredConfig()
        val restored = restoreActiveConfig()
        if (restored != null) {
            spoofingServiceController.startForeground(context, restored.lat, restored.lng)
        } else if (desired == null && settingsManager.isSpoofingActive) {
            val lastLat = settingsManager.lastSpoofedLat.toDoubleOrNull() ?: 0.0
            val lastLng = settingsManager.lastSpoofedLng.toDoubleOrNull() ?: 0.0
            if (lastLat != 0.0 && lastLng != 0.0) {
                startSpoofing(
                    context,
                    lastLat,
                    lastLng,
                    "STILL",
                    0f,
                    System.currentTimeMillis(),
                    emptyList(),
                    false,
                    mockWifi = settingsManager.mockWifi,
                    mockCell = settingsManager.mockCell,
                    mockBluetooth = settingsManager.mockBluetooth,
                    enableJitter = settingsManager.enableJitter,
                )
            }
        } else if (spoofingServiceController.isRunning) {
            stopSpoofing(context)
        }

        return hasRoot
    }

    fun restoreActiveConfig(): SpoofConfig? =
        configManager.desiredConfig()?.takeIf { it.active }?.also(::restoreSpoofingState)

    private fun restoreSpoofingState(config: SpoofConfig) {
        SpoofingState.isActive = true
        SpoofingState.latitude = config.lat
        SpoofingState.longitude = config.lng
        SpoofingState.startTimestamp = config.startTimestamp
        SpoofingState.isRouteMode = config.isRouteMode
        SpoofingState.routeDistanceOffset = config.routeDistanceOffset
        SpoofingState.environment = config.environment
        SpoofingState.realismLevel = config.realismLevel
        SpoofingState.speedFluctuationPct = config.speedFluctuationPct
    }

    suspend fun startSpoofing(
        context: Context,
        lat: Double,
        lng: Double,
        simMode: String,
        simBearing: Float,
        startTime: Long,
        routePoints: List<RoutePoint>,
        isRouteMode: Boolean,
        environment: SignalEnvironment = SignalEnvironment(),
        mockWifi: Boolean = true,
        mockCell: Boolean = true,
        mockBluetooth: Boolean = true,
        enableJitter: Boolean = true,
        speedMs: Double = 0.0,
        stopAtDestination: Boolean = false,
        useRealRoute: Boolean = false,
    ): Boolean {
        rootManager.clearMockLocationApp()

        SpoofingState.isActive = true
        SpoofingState.realismLevel = settingsManager.realismLevel
        SpoofingState.speedFluctuationPct = settingsManager.speedFluctuationPct
        SpoofingState.routeDistanceOffset = 0.0
        updateConfig(
            lat,
            lng,
            simMode,
            simBearing,
            startTime,
            routePoints,
            isRouteMode,
            environment,
            mockWifi,
            mockCell,
            mockBluetooth,
            enableJitter,
            speedMs,
            stopAtDestination,
            useRealRoute,
        )

        return try {
            spoofingServiceController.startForeground(context, lat, lng)
            true
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Log.w("LocationSpoofer", "Start from background refused, reverting spoofing", e)
            settingsManager.isSpoofingActive = false
            stopSpoofing(context)
            false
        }
    }

    fun activeRoute(): ActiveRoute? {
        val config = configManager.desiredConfig() ?: return null
        if (!config.active || !config.isRouteMode) return null
        val points = config.routePoints.map { RoutePoint(it.lat, it.lng) }
        if (points.size < 2) return null
        return ActiveRoute(
            points = points,
            simMode = config.simMode,
            speedMs = config.speedMs,
            startTimestamp = config.startTimestamp,
            distanceOffset = config.routeDistanceOffset,
            stopAtDestination = config.stopAtDestination,
            useRealRoute = config.useRealRoute,
        )
    }

    suspend fun stopSpoofing(context: Context) {
        SpoofingState.isActive = false
        SpoofingState.latitude = 0.0
        SpoofingState.longitude = 0.0
        SpoofingState.environment = SignalEnvironment()
        SpoofingState.isRouteMode = false
        configManager.saveConfig(0.0, 0.0, false)

        spoofingServiceController.stop(context)
        rootManager.clearMockLocationApp()
    }

    fun startCollectionService(context: Context) =
        spoofingServiceController.startCollection(context)

    fun stopCollectionService(context: Context) = spoofingServiceController.stopCollection(context)

    fun setFloatingJoystickVisible(context: Context, visible: Boolean) =
        spoofingServiceController.setFloatingJoystickVisible(context, visible)

    suspend fun patchConfig(mutate: (SpoofConfig) -> SpoofConfig): Boolean =
        configManager.patchConfig(mutate)

    val configWriteFailures
        get() = configManager.writeFailures

    suspend fun updateEnvironment(
        environment: SignalEnvironment,
        mockWifi: Boolean,
        mockCell: Boolean,
        mockBluetooth: Boolean,
    ) {
        SpoofingState.environment = environment
        configManager.patchConfig {
            it.copy(
                environment = environment,
                mockWifi = mockWifi,
                mockCell = mockCell,
                mockBluetooth = mockBluetooth,
            )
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
        environment: SignalEnvironment = SpoofingState.environment,
        mockWifi: Boolean = true,
        mockCell: Boolean = true,
        mockBluetooth: Boolean = true,
        enableJitter: Boolean = true,
        speedMs: Double = 0.0,
        stopAtDestination: Boolean = false,
        useRealRoute: Boolean = false,
    ) {
        SpoofingState.latitude = lat
        SpoofingState.longitude = lng
        SpoofingState.startTimestamp = startTime
        SpoofingState.isRouteMode = isRouteMode
        SpoofingState.environment = environment
        configManager.saveConfig(
            lat,
            lng,
            true,
            simMode,
            simBearing,
            startTime,
            routePoints,
            isRouteMode,
            environment,
            mockWifi,
            mockCell,
            mockBluetooth,
            enableJitter,
            settingsManager.altitude.toDoubleOrNull() ?: 0.0,
            settingsManager.satelliteCount.toIntOrNull() ?: 20,
            speedMs,
            stopAtDestination,
            useRealRoute,
        )
    }

    fun getSavedRoutes(): Flow<List<SavedRouteEntity>> {
        return savedRouteDao.getAllSavedRoutes()
    }

    suspend fun getAllSavedRoutesList(): List<SavedRouteEntity> {
        return savedRouteDao.getAllSavedRoutesList()
    }

    suspend fun insertSavedRoute(name: String, points: List<RoutePoint>) {
        val pointsJson = Json.encodeToString(points)
        savedRouteDao.insertSavedRoute(
            SavedRouteEntity(
                name = name,
                pointsJson = pointsJson,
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
