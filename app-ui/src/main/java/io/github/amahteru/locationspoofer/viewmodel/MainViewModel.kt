package io.github.amahteru.locationspoofer.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.amahteru.locationspoofer.data.db.CompleteCollectionRoute
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.db.EnvironmentDao
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.motion.MotionController
import io.github.amahteru.locationspoofer.data.repository.LocationRepository
import io.github.amahteru.locationspoofer.utils.EnvironmentScanner
import io.github.amahteru.locationspoofer.utils.LSPosedManager
import io.github.amahteru.locationspoofer.utils.OpenCellIdClient
import io.github.amahteru.locationspoofer.utils.SettingsManager
import io.github.amahteru.locationspoofer.utils.WigleClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex

data class CollectedData(
    val locations: List<CompleteLocation> = emptyList(),
    val routes: List<CompleteCollectionRoute> = emptyList(),
    val isLoading: Boolean = false,
) {
    val points = locations.filter { it.location.collectionRouteId == null }
}

class MainViewModel(
    internal val locationRepository: LocationRepository,
    internal val settingsManager: SettingsManager,
    internal val lsposedManager: LSPosedManager,
    internal val environmentScanner: EnvironmentScanner,
    internal val environmentDao: EnvironmentDao,
    internal val wigleClient: WigleClient,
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

    val collectedData: StateFlow<CollectedData> =
        combine(
                environmentDao.observeAllCompleteLocations(),
                environmentDao.observeCollectionRoutes(),
            ) { locations, routes ->
                CollectedData(locations, routes)
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, CollectedData(isLoading = true))

    internal val mutableUiState =
        MutableStateFlow(
            AppState(
                    isLanguageSet = settingsManager.isLanguageSet,
                    isPermissionSetupDone = settingsManager.isPermissionSetupDone,
                )
                .withSettings(settingsManager)
        )
    val uiState: StateFlow<AppState> = mutableUiState.asStateFlow()

    internal var continuousScanJob: Job? = null

    init {
        initialize()
    }

    internal var pinnedLocationRecordId: Long? = null

    internal val favoriteToggleMutex = Mutex()

    internal var lastEnvironmentRouteId: Long? = null
    internal var lastDbQueryLat: Double = 0.0
    internal var lastDbQueryLng: Double = 0.0
}
