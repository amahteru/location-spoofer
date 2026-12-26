package io.github.amahteru.locationspoofer.ui.screen.tabs.location

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.components.AppMapController
import io.github.amahteru.locationspoofer.ui.components.STREET_ZOOM
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.confirmMapPoint
import io.github.amahteru.locationspoofer.viewmodel.evaluateMockCapabilities
import io.github.amahteru.locationspoofer.viewmodel.setMapType

@Composable
fun LocationMapLayer(viewModel: MainViewModel, uiState: AppState, map: AppMapController?) {
    val lat = uiState.latitudeInput.toDoubleOrNull()
    val lng = uiState.longitudeInput.toDoubleOrNull()

    LaunchedEffect(map, uiState.mapType) {
        map?.clear()
        map?.setMapType(uiState.mapType)
    }

    LaunchedEffect(uiState.isSpoofingActive, uiState.isSavingConfig) {
        if (uiState.isSpoofingActive) {
            if (lat != null && lng != null) map?.animateCamera(lat, lng)
        } else if (uiState.pinnedCollectedLocationId != null) {
            viewModel.evaluateMockCapabilities()
        } else {
            val cameraLat = map?.cameraTargetLat
            val cameraLng = map?.cameraTargetLng
            if (cameraLat != null && cameraLng != null)
                viewModel.confirmMapPoint(cameraLat, cameraLng)
        }
    }

    LaunchedEffect(map, uiState.pinnedCollectedLocationId) {
        if (uiState.pinnedCollectedLocationId != null && lat != null && lng != null)
            map?.animateCamera(lat, lng, STREET_ZOOM)
    }
}
