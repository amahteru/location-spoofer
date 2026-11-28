package io.github.amahteru.locationspoofer.ui.screen.tabs

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.SavedLocation
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppMapController
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.ui.components.LocalEnvironmentDataSheet
import io.github.amahteru.locationspoofer.ui.components.MapControlButton
import io.github.amahteru.locationspoofer.ui.components.MapControlColumn
import io.github.amahteru.locationspoofer.ui.components.MapControlGroup
import io.github.amahteru.locationspoofer.ui.components.MapControlGroupItem
import io.github.amahteru.locationspoofer.ui.components.MapTypeSheet
import io.github.amahteru.locationspoofer.ui.components.STREET_ZOOM
import io.github.amahteru.locationspoofer.ui.screen.*
import io.github.amahteru.locationspoofer.ui.screen.RenameDialog
import io.github.amahteru.locationspoofer.ui.screen.spoofing.SpoofingIntent
import io.github.amahteru.locationspoofer.ui.screen.tabs.location.*
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.clearPinnedCollectedLocation
import io.github.amahteru.locationspoofer.viewmodel.ManageDataViewModel
import io.github.amahteru.locationspoofer.viewmodel.fetchCurrentLocation
import io.github.amahteru.locationspoofer.viewmodel.handleSpoofingIntent
import io.github.amahteru.locationspoofer.viewmodel.importEnvironmentData
import io.github.amahteru.locationspoofer.viewmodel.loadSavedLocation
import io.github.amahteru.locationspoofer.viewmodel.removeSavedLocation
import io.github.amahteru.locationspoofer.viewmodel.renameSavedLocation
import io.github.amahteru.locationspoofer.viewmodel.saveCurrentLocation
import io.github.amahteru.locationspoofer.viewmodel.selectCollectedLocation
import io.github.amahteru.locationspoofer.viewmodel.selectCollectedRoute
import io.github.amahteru.locationspoofer.viewmodel.setAltitude
import io.github.amahteru.locationspoofer.viewmodel.setAltitudeVariation
import io.github.amahteru.locationspoofer.viewmodel.setMapEngine
import io.github.amahteru.locationspoofer.viewmodel.setMapType
import io.github.amahteru.locationspoofer.viewmodel.setSatelliteCount
import io.github.amahteru.locationspoofer.viewmodel.startSpoofing
import io.github.amahteru.locationspoofer.viewmodel.stopSpoofing
import io.github.amahteru.locationspoofer.viewmodel.toggleCollectedLocationFavorite
import io.github.amahteru.locationspoofer.viewmodel.toggleCollectedRouteFavorite
import io.github.amahteru.locationspoofer.viewmodel.toggleEnableJitter
import io.github.amahteru.locationspoofer.viewmodel.toggleMockBluetooth
import io.github.amahteru.locationspoofer.viewmodel.toggleMockCell
import io.github.amahteru.locationspoofer.viewmodel.toggleMockWifi
import io.github.amahteru.locationspoofer.viewmodel.toggleRestartAppsOnSpoof
import io.github.amahteru.locationspoofer.viewmodel.updateLatitude
import io.github.amahteru.locationspoofer.viewmodel.updateLongitude
import org.koin.androidx.compose.koinViewModel

@Composable
fun LocationTab(
    viewModel: MainViewModel,
    uiState: AppState,
    mapController: AppMapController?,
    bottomBarHeight: Dp,
    panelState: LocationPanelState,
    onPanelStateChange: (LocationPanelState) -> Unit,
    manageDataViewModel: ManageDataViewModel = koinViewModel(),
    onCollectionRouteSelected: () -> Unit = {}
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val spoofingUiState by viewModel.spoofingUiState.collectAsStateWithLifecycle()
    val onIntent = { intent: SpoofingIntent -> viewModel.handleSpoofingIntent(intent) }
    var showLocalDataDialog by remember { mutableStateOf(false) }
    var renamingLocation by remember { mutableStateOf<SavedLocation?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.importEnvironmentData(it) { message ->
                AppSnackbar.show(resources.getString(message))
            }
        }
    }

    var tabBottom by remember { mutableFloatStateOf(0f) }
    var panelSearchTop by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    if (panelSearchTop > 0f) AppSnackbar.BottomInset(with(density) { (tabBottom - panelSearchTop).toDp() } - bottomBarHeight)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { tabBottom = it.boundsInRoot().bottom }
    ) {
        LocationControlPanel(
            modifier = Modifier.align(Alignment.BottomCenter),
            uiState = uiState,
            panelState = panelState,
            onPanelStateChange = onPanelStateChange,
            bottomBarHeight = bottomBarHeight,
            onSaveClick = { onIntent(SpoofingIntent.SetSaveDialogVisible(true)) },
            onCustomClick = { onIntent(SpoofingIntent.SetCustomCoordDialogVisible(true)) },
            onStartFixedSpoofing = {
                onIntent(SpoofingIntent.SetStartSpoofingDialogVisible(true))
            },
            onStopSpoofing = { viewModel.stopSpoofing() },
            onSelectSavedLocation = { location ->
                viewModel.loadSavedLocation(location)
                mapController?.animateCamera(location.lat, location.lng, STREET_ZOOM)
            },
            onRenameSavedLocation = { renamingLocation = it },
            onDeleteSavedLocation = { location ->
                viewModel.removeSavedLocation(location)
            },
            onClearPinnedLocation = { viewModel.clearPinnedCollectedLocation() },
            searchBar = { slotModifier ->
                PlaceSearchBar(
                    mapEngine = uiState.mapEngine,
                    onResultClick = { poi ->
                        viewModel.updateLatitude(poi.lat.toString())
                        viewModel.updateLongitude(poi.lng.toString())
                        mapController?.animateCamera(poi.lat, poi.lng, STREET_ZOOM)
                    },
                    modifier = slotModifier.onGloballyPositioned {
                        panelSearchTop = it.boundsInRoot().top
                    }
                )
            }
        )

        MapControlColumn(anchorTop = panelSearchTop, containerBottom = tabBottom) {
            MapControlGroup {
                MapControlGroupItem(
                    icon = Icons.Rounded.Layers,
                    contentDescription = stringResource(R.string.map_layers),
                    onClick = { onIntent(SpoofingIntent.SetMapTypeDialogVisible(true)) }
                )
                MapControlGroupItem(
                    icon = Icons.Rounded.Star,
                    contentDescription = stringResource(R.string.saved_locations),
                    onClick = { onIntent(SpoofingIntent.SetSavedLocationsVisible(true)) }
                )
                MapControlGroupItem(
                    icon = Icons.Rounded.Storage,
                    contentDescription = stringResource(R.string.local_collected_datasource),
                    onClick = { showLocalDataDialog = true }
                )
            }
            MapControlButton(
                icon = Icons.Rounded.MyLocation,
                contentDescription = stringResource(R.string.current_location),
                onClick = {
                    viewModel.fetchCurrentLocation(context) { lat, lng ->
                        mapController?.focusOn(lat, lng)
                    }
                }
            )
        }
    }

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
                onCollectionRouteSelected()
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
            onImportClick = {
                importLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onDismiss = { showLocalDataDialog = false }
        )
    }

    if (spoofingUiState.showSavedLocationsDialog) {
        SavedLocationsSheet(
            savedLocations = uiState.savedLocations,
            onDismiss = { onIntent(SpoofingIntent.SetSavedLocationsVisible(false)) },
            onSelect = { location ->
                viewModel.loadSavedLocation(location)
                mapController?.animateCamera(location.lat, location.lng, STREET_ZOOM)
                onIntent(SpoofingIntent.SetSavedLocationsVisible(false))
            },
            onDelete = viewModel::removeSavedLocation,
            onRename = { renamingLocation = it }
        )
    }

    renamingLocation?.let { target ->
        RenameDialog(
            initialName = target.name,
            onConfirm = { name ->
                viewModel.renameSavedLocation(target, name)
                renamingLocation = null
            },
            onDismiss = { renamingLocation = null }
        )
    }

    if (spoofingUiState.showSaveDialog) {
        SaveNameDialog(
            title = stringResource(R.string.save_current_location),
            onConfirm = { name ->
                viewModel.saveCurrentLocation(name)
                onIntent(SpoofingIntent.SetSaveDialogVisible(false))
            },
            onDismiss = { onIntent(SpoofingIntent.SetSaveDialogVisible(false)) }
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
            onSatelliteCountChange = viewModel::setSatelliteCount
        )
    }

    if (spoofingUiState.showCustomCoordDialog) {
        CustomCoordinateDialog(
            initialLat = uiState.latitudeInput,
            initialLng = uiState.longitudeInput,
            onDismiss = { onIntent(SpoofingIntent.SetCustomCoordDialogVisible(false)) },
            onConfirm = { lat, lng ->
                viewModel.updateLatitude(lat)
                viewModel.updateLongitude(lng)
                lat.toDoubleOrNull()?.let { latVal ->
                    lng.toDoubleOrNull()?.let { lngVal ->
                        mapController?.animateCamera(latVal, lngVal, STREET_ZOOM)
                    }
                }
                onIntent(SpoofingIntent.SetCustomCoordDialogVisible(false))
            }
        )
    }

    if (spoofingUiState.showMapTypeDialog) {
        MapTypeSheet(
            currentMapType = uiState.mapType,
            onMapTypeSelected = viewModel::setMapType,
            currentMapEngine = uiState.mapEngine,
            onMapEngineSelected = viewModel::setMapEngine,
            onDismiss = { onIntent(SpoofingIntent.SetMapTypeDialogVisible(false)) }
        )
    }
}
