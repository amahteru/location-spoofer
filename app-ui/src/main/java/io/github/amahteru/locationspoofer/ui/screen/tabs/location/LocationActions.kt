package io.github.amahteru.locationspoofer.ui.screen.tabs.location

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.screen.CustomCoordinateDialog
import io.github.amahteru.locationspoofer.ui.screen.SaveNameDialog
import io.github.amahteru.locationspoofer.ui.screen.StartSpoofingSheet
import io.github.amahteru.locationspoofer.ui.screen.tabs.rememberDataImporter
import io.github.amahteru.locationspoofer.viewmodel.*
import org.koin.androidx.compose.koinViewModel

private enum class LocationDialog {
    Start,
    Coordinate,
    Save,
}

@Composable
fun LocationActions(
    viewModel: MainViewModel,
    uiState: AppState,
    panelState: MapPanelState,
    onGoTo: (Double, Double) -> Unit,
) {
    var dialog by rememberSaveable { mutableStateOf<LocationDialog?>(null) }
    val dismiss = { dialog = null }

    LocationPanelActions(
        state = panelState,
        uiState = uiState,
        onCustomClick = { dialog = LocationDialog.Coordinate },
        onSaveClick = { dialog = LocationDialog.Save },
        onRemoveSavedLocation = viewModel::removeSavedLocation,
        onStartFixedSpoofing = { dialog = LocationDialog.Start },
        onStopSpoofing = { viewModel.stopSpoofing() },
    )

    when (dialog) {
        LocationDialog.Start ->
            StartSpoofingSheet(
                uiState = uiState,
                onDismiss = dismiss,
                onConfirm = {
                    viewModel.startSpoofing()
                    dismiss()
                },
                onWifiChange = viewModel::setMockWifi,
                onCellChange = viewModel::setMockCell,
                onBluetoothChange = viewModel::setMockBluetooth,
                onJitterChange = viewModel::setEnableJitter,
                onRestartAppsChange = viewModel::setRestartAppsOnSpoof,
                onAltitudeChange = viewModel::setAltitude,
                onAltitudeVariationChange = viewModel::setAltitudeVariation,
                onSatelliteCountChange = viewModel::setSatelliteCount,
            )

        LocationDialog.Coordinate ->
            CustomCoordinateDialog(
                initialLat = uiState.latitudeInput,
                initialLng = uiState.longitudeInput,
                onDismiss = dismiss,
                onConfirm = { lat, lng ->
                    onGoTo(lat, lng)
                    dismiss()
                },
            )

        LocationDialog.Save ->
            SaveNameDialog(
                title = stringResource(R.string.save_current_location),
                onConfirm = { name ->
                    viewModel.saveCurrentLocation(name)
                    dismiss()
                },
                onDismiss = dismiss,
            )

        null -> Unit
    }
}

@Composable
fun LocalDataButton(
    viewModel: MainViewModel,
    uiState: AppState,
    mapController: AppMapController?,
    onSelectRoute: () -> Unit,
    manageDataViewModel: ManageDataViewModel = koinViewModel(),
) {
    var showSheet by rememberSaveable { mutableStateOf(false) }
    val importData = rememberDataImporter(viewModel)

    AppIconButton(
        icon = Icons.Rounded.Storage,
        contentDescription = stringResource(R.string.local_collected_datasource),
        onClick = { showSheet = true },
    )

    if (showSheet) {
        val dataState by manageDataViewModel.uiState.collectAsStateWithLifecycle()
        LocalEnvironmentDataSheet(
            dataList = dataState.dataList,
            collectionRoutes = dataState.collectionRoutes,
            onSelectRoute = { route ->
                showSheet = false
                viewModel.selectCollectedRoute(route.route.id)
                onSelectRoute()
            },
            isLoading = dataState.isLoading,
            savedLocations = uiState.savedLocations,
            onSelectPoint = { item ->
                if (viewModel.canReplaceRoute()) {
                    viewModel.selectCollectedLocation(item.location.id, announce = true)
                    mapController?.animateCamera(item.location.lat, item.location.lng, STREET_ZOOM)
                }
            },
            onFavorite = { item -> viewModel.toggleCollectedLocationFavorite(item.location.id) },
            savedRoutes = uiState.savedRoutes,
            onFavoriteRoute = { route -> viewModel.toggleCollectedRouteFavorite(route.route) },
            onImportClick = importData,
            onDismiss = { showSheet = false },
        )
    }
}
