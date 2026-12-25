package io.github.amahteru.locationspoofer.ui.screen.tabs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.SavedLocation
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.screen.*
import io.github.amahteru.locationspoofer.ui.screen.spoofing.SpoofingIntent
import io.github.amahteru.locationspoofer.ui.screen.tabs.location.LocationSheetHeader
import io.github.amahteru.locationspoofer.ui.screen.tabs.location.SavedLocationsList
import io.github.amahteru.locationspoofer.viewmodel.*
import org.koin.androidx.compose.koinViewModel

@Composable
fun LocationTab(
    viewModel: MainViewModel,
    uiState: AppState,
    mapController: AppMapController?,
    bottomBarHeight: Dp,
    manageDataViewModel: ManageDataViewModel = koinViewModel(),
    onCollectionRouteSelect: () -> Unit = {},
) {
    val context = LocalContext.current
    val spoofingUiState by viewModel.spoofingUiState.collectAsStateWithLifecycle()
    val onIntent = { intent: SpoofingIntent -> viewModel.handleSpoofingIntent(intent) }
    val goTo = { lat: Double, lng: Double ->
        viewModel.selectPoint(lat, lng)
        mapController?.animateCamera(lat, lng, STREET_ZOOM)
    }
    var showLocalDataDialog by remember { mutableStateOf(false) }
    var renamingLocation by remember { mutableStateOf<SavedLocation?>(null) }

    val importData = rememberDataImporter(viewModel)

    val sheetState = rememberMapSheetState()
    LaunchedEffect(uiState.isSpoofingActive) {
        if (uiState.isSpoofingActive) sheetState.collapse()
    }

    MapSheetScaffold(
        state = sheetState,
        bottomBarHeight = bottomBarHeight,
        searchBar = { barModifier ->
            PlaceSearchBar(
                mapEngine = uiState.mapEngine,
                onResultClick = { poi -> goTo(poi.lat, poi.lng) },
                modifier = barModifier,
            )
        },
        toolbar = {
            MapControlToolbar(
                fabIcon = Icons.Rounded.MyLocation,
                fabContentDescription = stringResource(R.string.current_location),
                onFabClick = {
                    viewModel.fetchCurrentLocation(context) { lat, lng ->
                        mapController?.focusOn(lat, lng)
                    }
                },
            ) {
                MapControlGroupItem(
                    icon = Icons.Rounded.Layers,
                    contentDescription = stringResource(R.string.map_layers),
                    onClick = { onIntent(SpoofingIntent.SetMapTypeDialogVisible(true)) },
                )
                MapControlGroupItem(
                    icon = Icons.Rounded.Storage,
                    contentDescription = stringResource(R.string.local_collected_datasource),
                    onClick = { showLocalDataDialog = true },
                )
            }
        },
        header = {
            LocationSheetHeader(
                uiState = uiState,
                onCustomClick = { onIntent(SpoofingIntent.SetCustomCoordDialogVisible(true)) },
                onSaveClick = { onIntent(SpoofingIntent.SetSaveDialogVisible(true)) },
                onRemoveSavedLocation = viewModel::removeSavedLocation,
                onClearPinnedLocation = { viewModel.clearPinnedCollectedLocation() },
                onStartFixedSpoofing = {
                    onIntent(SpoofingIntent.SetStartSpoofingDialogVisible(true))
                },
                onStopSpoofing = { viewModel.stopSpoofing() },
            )
        },
        list = { listModifier ->
            SavedLocationsList(
                savedLocations = uiState.savedLocations,
                onSelect = { location ->
                    goTo(location.lat, location.lng)
                    sheetState.collapse()
                },
                onRename = { renamingLocation = it },
                onDelete = viewModel::removeSavedLocation,
                modifier = listModifier,
            )
        },
    )

    LaunchedEffect(mapController, uiState.pinnedCollectedLocationId) {
        if (uiState.pinnedCollectedLocationId == null) return@LaunchedEffect
        val lat = uiState.latitudeInput.toDoubleOrNull() ?: return@LaunchedEffect
        val lng = uiState.longitudeInput.toDoubleOrNull() ?: return@LaunchedEffect
        mapController?.animateCamera(lat, lng, STREET_ZOOM)
    }

    if (showLocalDataDialog) {
        val manageDataUiState by manageDataViewModel.uiState.collectAsStateWithLifecycle()
        LocalEnvironmentDataSheet(
            dataList = manageDataUiState.dataList,
            collectionRoutes = manageDataUiState.collectionRoutes,
            onSelectRoute = { route ->
                viewModel.selectCollectedRoute(route.route.id)
                onCollectionRouteSelect()
                showLocalDataDialog = false
            },
            isLoading = manageDataUiState.isLoading,
            savedLocations = uiState.savedLocations,
            onSelectPoint = { item ->
                viewModel.selectCollectedLocation(item.location.id, announce = true)
                mapController?.animateCamera(item.location.lat, item.location.lng, STREET_ZOOM)
            },
            onFavorite = { item -> viewModel.toggleCollectedLocationFavorite(item.location.id) },
            savedRoutes = uiState.savedRoutes,
            onFavoriteRoute = { route -> viewModel.toggleCollectedRouteFavorite(route.route) },
            onImportClick = importData,
            onDismiss = { showLocalDataDialog = false },
        )
    }

    renamingLocation?.let { target ->
        RenameDialog(
            initialName = target.name,
            onConfirm = { name ->
                viewModel.renameSavedLocation(target, name)
                renamingLocation = null
            },
            onDismiss = { renamingLocation = null },
        )
    }

    if (spoofingUiState.showSaveDialog) {
        SaveNameDialog(
            title = stringResource(R.string.save_current_location),
            onConfirm = { name ->
                viewModel.saveCurrentLocation(name)
                onIntent(SpoofingIntent.SetSaveDialogVisible(false))
            },
            onDismiss = { onIntent(SpoofingIntent.SetSaveDialogVisible(false)) },
        )
    }

    if (spoofingUiState.showStartSpoofingDialog) {
        StartSpoofingSheet(
            uiState = uiState,
            onDismiss = { onIntent(SpoofingIntent.SetStartSpoofingDialogVisible(false)) },
            onConfirm = {
                viewModel.startSpoofing()
                onIntent(SpoofingIntent.SetStartSpoofingDialogVisible(false))
            },
            onToggleWifi = viewModel::toggleMockWifi,
            onToggleCell = viewModel::toggleMockCell,
            onToggleBluetooth = viewModel::toggleMockBluetooth,
            onToggleJitter = viewModel::toggleEnableJitter,
            onToggleRestartApps = viewModel::toggleRestartAppsOnSpoof,
            onAltitudeChange = viewModel::setAltitude,
            onAltitudeVariationChange = viewModel::setAltitudeVariation,
            onSatelliteCountChange = viewModel::setSatelliteCount,
        )
    }

    if (spoofingUiState.showCustomCoordDialog) {
        CustomCoordinateDialog(
            initialLat = uiState.latitudeInput,
            initialLng = uiState.longitudeInput,
            onDismiss = { onIntent(SpoofingIntent.SetCustomCoordDialogVisible(false)) },
            onConfirm = { lat, lng ->
                goTo(lat, lng)
                onIntent(SpoofingIntent.SetCustomCoordDialogVisible(false))
            },
        )
    }

    if (spoofingUiState.showMapTypeDialog) {
        MapTypeSheet(
            currentMapType = uiState.mapType,
            onMapTypeChange = viewModel::setMapType,
            currentMapEngine = uiState.mapEngine,
            onMapEngineChange = viewModel::setMapEngine,
            onDismiss = { onIntent(SpoofingIntent.SetMapTypeDialogVisible(false)) },
        )
    }
}
