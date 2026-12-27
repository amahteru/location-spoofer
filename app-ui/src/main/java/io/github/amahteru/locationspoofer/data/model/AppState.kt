package io.github.amahteru.locationspoofer.data.model

import io.github.amahteru.locationspoofer.data.db.CollectionRouteRecord
import io.github.amahteru.locationspoofer.data.db.LocationRecord
import io.github.amahteru.locationspoofer.model.SignalEnvironment
import io.github.amahteru.locationspoofer.utils.AltitudeModel
import io.github.amahteru.locationspoofer.utils.MotionRealism
import io.github.amahteru.locationspoofer.utils.SettingsManager

enum class SimMode(val speedMs: Double) {
    STILL(0.0),
    WALKING(1.4),
    RUNNING(3.0),
    CYCLING(5.5),
    DRIVING(15.0),
    CUSTOM(0.0),
}

enum class RoutePlanStage {
    IDLE,
    SELECTING,
    READY,
    RUNNING,
}

enum class RouteRunMode {
    MANUAL,
    LOOP,
}

enum class AppMapType {
    NORMAL,
    SATELLITE,
    MAP_3D,
}

data class AppState(
    val mapType: AppMapType = AppMapType.NORMAL,
    val mapEngine: MapEngine = MapEngine.AUTO,
    val isInitializing: Boolean = true,
    val isLanguageSet: Boolean = true,
    val isPermissionSetupDone: Boolean = true,
    val hasRootAccess: Boolean = false,
    val isCheckingRoot: Boolean = false,
    val realismLevel: Int = MotionRealism.DEFAULT_LEVEL_ID,
    val speedFluctuationPct: Int = MotionRealism.DEFAULT_SPEED_FLUCTUATION_PCT,
    val stepSimulationEnabled: Boolean = true,
    val keepLastMapPosition: Boolean = true,
    val isTestingRootSetup: Boolean = false,
    val rootSetupTestResult: RootSetupTestResult? = null,
    val isRestartingHookedApps: Boolean = false,
    val hookedAppsToRestart: List<AppInfoItem>? = null,
    val isLSPosedActive: Boolean = false,
    val longitudeInput: String = "",
    val latitudeInput: String = "",
    val showCoordinateError: Boolean = false,
    val isSavingConfig: Boolean = false,
    val isSpoofingActive: Boolean = false,
    val savedLocations: List<SavedLocation> = emptyList(),
    val savedRoutes: List<SavedRoute> = emptyList(),
    val routePoints: List<RoutePoint> = emptyList(),
    val routePlanStage: RoutePlanStage = RoutePlanStage.IDLE,
    val routeRunMode: RouteRunMode = RouteRunMode.LOOP,
    val isRoutePaused: Boolean = false,
    val isRouteArrived: Boolean = false,
    val routeSimMode: SimMode = SimMode.WALKING,
    val customSpeedMs: Double = 3.0,
    val useRealRoute: Boolean = false,
    val followsRealRoute: Boolean = false,
    val stopAtDestination: Boolean = false,
    val isFetchingRoute: Boolean = false,
    val amapApiKey: String = "",
    val baiduApiKey: String = "",
    val googleApiKey: String = "",
    val wigleToken: String = "",
    val opencellidToken: String = "",
    val appSha1: String = "",
    val isContinuousScanning: Boolean = false,
    val isStoppingCollection: Boolean = false,
    val pendingCollectionLocations: List<LocationRecord> = emptyList(),
    val isSavingCollectionInfo: Boolean = false,
    val isRouteCollection: Boolean = false,
    val isDrawingCollectionRoute: Boolean = false,
    val collectionRoutePoints: List<RoutePoint> = emptyList(),
    val pendingCollectionRoute: CollectionRouteRecord? = null,
    val selectedCollectionRouteId: Long? = null,
    val scannedPointCount: Int = 0,
    val collectionIssue: CollectionIssue? = null,
    val scannedWifiCount: Int = 0,
    val scannedCellCount: Int = 0,
    val scannedBluetoothCount: Int = 0,
    val collectedEnvironment: SignalEnvironment = SignalEnvironment(),
    val mockWifi: Boolean = true,
    val mockCell: Boolean = true,
    val mockBluetooth: Boolean = true,
    val enableJitter: Boolean = true,
    val restartAppsOnSpoof: Boolean = false,
    val altitudeInput: String = "0.0",
    val altitudeVariationM: Int = AltitudeModel.DEFAULT_VARIATION_M,
    val satelliteCountInput: String = SettingsManager.DEFAULT_SATELLITE_COUNT,
    val canMockWifi: Boolean = false,
    val canMockCell: Boolean = false,
    val canMockBluetooth: Boolean = false,
    val pinnedCollectedLocationId: Long? = null,
    val pinnedLocationName: String? = null,
)

val AppState.simulatedWifi: Boolean
    get() = mockWifi && canMockWifi

val AppState.simulatedCell: Boolean
    get() = mockCell && canMockCell

val AppState.simulatedBluetooth: Boolean
    get() = mockBluetooth && canMockBluetooth

val AppState.routeSpeedMs: Double
    get() = if (routeSimMode == SimMode.CUSTOM) customSpeedMs else routeSimMode.speedMs

enum class CollectionIssue {
    NO_LOCATION,
    OFF_ROUTE,
}
