package io.github.amahteru.locationspoofer.viewmodel

import androidx.lifecycle.viewModelScope
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.model.EnvironmentResolver
import io.github.amahteru.locationspoofer.data.model.RoutePlanStage
import io.github.amahteru.locationspoofer.data.model.RoutePoint
import io.github.amahteru.locationspoofer.data.model.geometry
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import io.github.amahteru.locationspoofer.utils.GeoMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun MainViewModel.setRouteCollection(enabled: Boolean) {
    if (mutableUiState.value.isContinuousScanning || mutableUiState.value.isStoppingCollection)
        return
    mutableUiState.update {
        it.copy(
            isRouteCollection = enabled,
            isDrawingCollectionRoute = enabled && it.collectionRoutePoints.size < 2,
        )
    }
}

internal fun MainViewModel.addCollectionRoutePoint(lat: Double, lng: Double) {
    if (mutableUiState.value.isContinuousScanning || mutableUiState.value.isStoppingCollection)
        return
    val previous = mutableUiState.value.collectionRoutePoints.lastOrNull()
    if (
        previous != null &&
            GeoMath.distance(LatLng(previous.lat, previous.lng), LatLng(lat, lng)) < 2.0
    )
        return
    mutableUiState.update {
        it.copy(collectionRoutePoints = it.collectionRoutePoints + RoutePoint(lat, lng))
    }
}

internal fun MainViewModel.undoCollectionRoutePoint() {
    if (!mutableUiState.value.isContinuousScanning && !mutableUiState.value.isStoppingCollection) {
        mutableUiState.update {
            it.copy(collectionRoutePoints = it.collectionRoutePoints.dropLast(1))
        }
    }
}

internal fun MainViewModel.drawCollectionRoute() {
    if (mutableUiState.value.isContinuousScanning || mutableUiState.value.isStoppingCollection)
        return
    mutableUiState.update { it.copy(isRouteCollection = true, isDrawingCollectionRoute = true) }
}

internal fun MainViewModel.finishCollectionRouteDrawing() {
    if (mutableUiState.value.collectionRoutePoints.size >= 2) {
        mutableUiState.update { it.copy(isDrawingCollectionRoute = false) }
    }
}

internal fun MainViewModel.saveCollectionRouteInfo(
    id: Long,
    name: String,
    remark: String,
    closePending: Boolean = true,
    onSaved: () -> Unit = {},
) {
    if (mutableUiState.value.isSavingCollectionInfo || name.isBlank()) return
    mutableUiState.update { it.copy(isSavingCollectionInfo = true) }
    viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) {
                environmentDao.updateCollectionRouteInfo(id, name.trim(), remark.trim())
            }
            mutableUiState.update {
                it.copy(
                    isSavingCollectionInfo = false,
                    pendingCollectionRoute = if (closePending) null else it.pendingCollectionRoute,
                )
            }
            onSaved()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            mutableUiState.update { it.copy(isSavingCollectionInfo = false) }
            AppSnackbar.show(context.getString(R.string.collection_info_save_failed), long = true)
        }
    }
}

internal fun MainViewModel.skipCollectionRouteInfo() {
    if (!mutableUiState.value.isSavingCollectionInfo)
        mutableUiState.update { it.copy(pendingCollectionRoute = null) }
}

internal fun MainViewModel.selectCollectedRoute(id: Long) {
    val route = collectionRoutes.value.firstOrNull { it.route.id == id } ?: return
    val points = route.route.geometry().takeIf { it.isNotEmpty() } ?: return
    if (!canReplaceRoute()) return
    pinnedLocationRecordId = null
    mutableUiState.update {
        it.copy(
            selectedCollectionRouteId = id,
            pinnedCollectedLocationId = null,
            pinnedLocationName = null,
            routePoints = points.map { p -> RoutePoint(p.lat, p.lng) },
            routePlanStage = RoutePlanStage.READY,
            useRealRoute = false,
        )
    }
    evaluateMockCapabilities()
}

internal fun MainViewModel.deleteCollectedRoute(id: Long) {
    viewModelScope.launch(Dispatchers.IO) { environmentDao.deleteCollectionRouteWithDevices(id) }
    mutableUiState.update {
        if (it.selectedCollectionRouteId == id) it.copy(selectedCollectionRouteId = null) else it
    }
}

internal fun MainViewModel.environmentRecordsAt(lat: Double, lng: Double): List<CompleteLocation> =
    EnvironmentResolver.recordsAt(
        environmentLocations.value,
        collectionRoutes.value,
        lat,
        lng,
        mutableUiState.value.selectedCollectionRouteId,
    )

internal fun MainViewModel.prepareRouteSimulationOptions(onReady: () -> Unit) {
    val point = mutableUiState.value.routePoints.firstOrNull() ?: return
    routeOptionsBackup = mutableUiState.value
    viewModelScope.launch {
        mutableUiState.update {
            it.copy(latitudeInput = point.lat.toString(), longitudeInput = point.lng.toString())
        }
        evaluateMockCapabilitiesSuspend(point.lat, point.lng)
        onReady()
    }
}

internal fun MainViewModel.cancelRouteSimulationOptions() {
    val backup = routeOptionsBackup ?: return
    routeOptionsBackup = null
    settingsRepository.mockWifi = backup.mockWifi
    settingsRepository.mockCell = backup.mockCell
    settingsRepository.mockBluetooth = backup.mockBluetooth
    mutableUiState.update {
        it.copy(
            latitudeInput = backup.latitudeInput,
            longitudeInput = backup.longitudeInput,
            mockWifi = backup.mockWifi,
            mockCell = backup.mockCell,
            mockBluetooth = backup.mockBluetooth,
        )
    }
    evaluateMockCapabilities()
}
