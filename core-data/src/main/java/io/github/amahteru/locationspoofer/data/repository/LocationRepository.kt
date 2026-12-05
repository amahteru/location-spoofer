package io.github.amahteru.locationspoofer.data.repository

import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.util.Log
import io.github.amahteru.locationspoofer.data.db.SavedRouteDao
import io.github.amahteru.locationspoofer.data.db.SavedRouteEntity
import io.github.amahteru.locationspoofer.data.model.RootSetupTestResult
import io.github.amahteru.locationspoofer.data.model.RoutePoint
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
        val active = activeConfig()
        if (active != null) {
            spoofingServiceController.startForeground(context, active.lat, active.lng)
        } else if (desired == null && settingsManager.isSpoofingActive) {
            val lastLat = settingsManager.lastSpoofedLat.toDoubleOrNull() ?: 0.0
            val lastLng = settingsManager.lastSpoofedLng.toDoubleOrNull() ?: 0.0
            if (lastLat != 0.0 && lastLng != 0.0) {
                startSpoofing(
                    context,
                    SpoofConfig(
                        lat = lastLat,
                        lng = lastLng,
                        startTimestamp = System.currentTimeMillis(),
                        mockWifi = settingsManager.mockWifi,
                        mockCell = settingsManager.mockCell,
                        mockBluetooth = settingsManager.mockBluetooth,
                        enableJitter = settingsManager.enableJitter,
                    ),
                )
            }
        } else if (spoofingServiceController.isRunning) {
            stopSpoofing(context)
        }

        return hasRoot
    }

    fun activeConfig(): SpoofConfig? = configManager.desiredConfig()?.takeIf { it.active }

    suspend fun startSpoofing(context: Context, config: SpoofConfig): Boolean {
        rootManager.clearMockLocationApp()
        save(config, settingsManager.realismLevel to settingsManager.speedFluctuationPct)

        return try {
            spoofingServiceController.startForeground(context, config.lat, config.lng)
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
        configManager.saveConfig(SpoofConfig())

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
        configManager.patchConfig {
            it.copy(
                environment = environment,
                mockWifi = mockWifi,
                mockCell = mockCell,
                mockBluetooth = mockBluetooth,
            )
        }
    }

    suspend fun moveStatic(
        lat: Double,
        lng: Double,
        mockWifi: Boolean,
        mockCell: Boolean,
        mockBluetooth: Boolean,
        enableJitter: Boolean,
        environment: SignalEnvironment? = null,
    ) {
        val session = activeConfig()
        save(
            SpoofConfig(
                lat = lat,
                lng = lng,
                startTimestamp = session?.startTimestamp ?: System.currentTimeMillis(),
                environment = environment ?: session?.environment ?: SignalEnvironment(),
                mockWifi = mockWifi,
                mockCell = mockCell,
                mockBluetooth = mockBluetooth,
                enableJitter = enableJitter,
            ),
            configManager.realismParams(),
        )
    }

    private suspend fun save(config: SpoofConfig, realism: Pair<Int, Int>) =
        configManager.saveConfig(
            config.copy(
                active = true,
                altitude = settingsManager.altitude.toDoubleOrNull() ?: 0.0,
                satelliteCount = settingsManager.satelliteCount.toIntOrNull() ?: 20,
                realismLevel = realism.first,
                speedFluctuationPct = realism.second,
            )
        )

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
