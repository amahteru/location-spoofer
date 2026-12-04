package io.github.amahteru.locationspoofer.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.db.EnvironmentDao
import io.github.amahteru.locationspoofer.data.model.AppMapType
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.MapEngine
import io.github.amahteru.locationspoofer.data.motion.MotionController
import io.github.amahteru.locationspoofer.data.repository.LocationRepository
import io.github.amahteru.locationspoofer.data.repository.SettingsRepository
import io.github.amahteru.locationspoofer.data.repository.WifiRepository
import io.github.amahteru.locationspoofer.ui.screen.spoofing.SpoofingUiState
import io.github.amahteru.locationspoofer.utils.EnvironmentScanner
import io.github.amahteru.locationspoofer.utils.LSPosedManager
import io.github.amahteru.locationspoofer.utils.OpenCellIdClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex

class MainViewModel(
    internal val locationRepository: LocationRepository,
    internal val settingsRepository: SettingsRepository,
    internal val lsposedManager: LSPosedManager,
    internal val environmentScanner: EnvironmentScanner,
    internal val environmentDao: EnvironmentDao,
    internal val wifiRepository: WifiRepository,
    internal val opencellidClient: OpenCellIdClient,
    internal val motionController: MotionController,
    application: Application,
) : AndroidViewModel(application) {
    internal val context: Context
        get() = getApplication()

    internal var lastMapMoveTime = 0L
    internal var mapMoveJob: Job? = null
    internal var mapDragPending = false
    internal var mockCapabilitiesJob: Job? = null
    internal var environmentUpdateJob: Job? = null
    internal var routeFetchJob: Job? = null

    val collectionRoutes =
        environmentDao
            .observeCollectionRoutes()
            .distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val environmentLocations: StateFlow<List<CompleteLocation>> =
        environmentDao
            .observeAllCompleteLocations()
            .distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    internal val mutableUiState =
        MutableStateFlow(
            AppState(
                mapType =
                    try {
                        AppMapType.valueOf(settingsRepository.getMapType())
                    } catch (e: Exception) {
                        AppMapType.NORMAL
                    },
                mapEngine =
                    try {
                        MapEngine.valueOf(settingsRepository.getMapEngine())
                    } catch (e: Exception) {
                        MapEngine.AUTO
                    },
                realismLevel = settingsRepository.realismLevel,
                speedFluctuationPct = settingsRepository.speedFluctuationPct,
                stepSimulationEnabled = settingsRepository.stepSimulationEnabled,
                keepLastMapPosition = settingsRepository.keepLastMapPosition,
                savedLocations = settingsRepository.getSavedLocations(),
                savedRoutes = emptyList(),
                isLanguageSet = settingsRepository.isLanguageSet(),
                isPermissionSetupDone = settingsRepository.isPermissionSetupDone(),
                mockWifi = settingsRepository.mockWifi,
                mockCell = settingsRepository.mockCell,
                mockBluetooth = settingsRepository.mockBluetooth,
                enableJitter = settingsRepository.enableJitter,
                restartAppsOnSpoof = settingsRepository.restartAppsOnSpoof,
                altitudeInput = settingsRepository.altitude,
                altitudeVariationM = settingsRepository.altitudeVariationM,
                satelliteCountInput = settingsRepository.satelliteCount,
                wigleToken = settingsRepository.getWigleApiToken(),
                opencellidToken = settingsRepository.getOpencellidApiToken(),
            )
        )
    val uiState: StateFlow<AppState> = mutableUiState.asStateFlow()

    internal val mutableSpoofingUiState = MutableStateFlow(SpoofingUiState())
    val spoofingUiState: StateFlow<SpoofingUiState> = mutableSpoofingUiState.asStateFlow()

    internal var locationSyncJob: Job? = null
    internal var continuousScanJob: Job? = null

    init {
        initialize()
    }

    internal var pinnedLocationRecordId: Long? = null

    internal val favoriteToggleMutex = Mutex()

    internal var lastEnvironmentRouteId: Long? = null
    internal var lastDbQueryLat: Double = 0.0
    internal var lastDbQueryLng: Double = 0.0

    internal var routeOptionsBackup: AppState? = null
}
