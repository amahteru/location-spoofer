package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.db.CollectionRouteRecord
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.db.displayName
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.geometry
import io.github.amahteru.locationspoofer.data.model.isAt
import io.github.amahteru.locationspoofer.data.model.routePoints
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.screen.managedata.EditLocationDataDialog
import io.github.amahteru.locationspoofer.ui.screen.managedata.ManageDeleteConfirmDialog
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.viewmodel.*
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel

@Composable
fun ManageDataScreen(
    viewModel: MainViewModel,
    uiState: AppState,
    onClose: () -> Unit,
    manageDataViewModel: ManageDataViewModel = koinViewModel(),
) {
    var mapController by remember { mutableStateOf<AppMapController?>(null) }
    var editingItem by remember { mutableStateOf<CompleteLocation?>(null) }
    var itemToDelete by remember { mutableStateOf<CompleteLocation?>(null) }

    val manageDataUiState by manageDataViewModel.uiState.collectAsStateWithLifecycle()
    val dataList = manageDataUiState.dataList
    val collectionRoutes = manageDataUiState.collectionRoutes
    var editingRoute by remember { mutableStateOf<CollectionRouteRecord?>(null) }
    var deletingRoute by remember { mutableStateOf<CollectionRouteRecord?>(null) }

    val favoritedRoutes =
        remember(uiState.savedRoutes) { uiState.savedRoutes.mapTo(HashSet()) { it.points } }

    LaunchedEffect(mapController, uiState.mapType) {
        mapController?.setMapType(uiState.mapType)
    }

    val palette = rememberMapPalette()
    LaunchedEffect(mapController, dataList, collectionRoutes, palette) {
        val controller = mapController ?: return@LaunchedEffect
        controller.clear()
        val locations = dataList.map { it.location }
        val last = locations.lastOrNull()
        MapCoverageHelper.drawCoverage(controller, locations, palette, last?.lat, last?.lng)
        collectionRoutes.take(20).forEach { route ->
            CollectionRouteMapHelper.draw(controller, route.route, palette)
        }
        if (collectionRoutes.isNotEmpty()) {
            val geometry = collectionRoutes.first().route.geometry()
            geometry.firstOrNull()?.let { controller.moveCamera(it.lat, it.lng, STREET_ZOOM) }
            delay(300)
            controller.fitBounds(geometry.map { it.lat to it.lng }, 80, 200, 80, 80)
        } else if (last != null) {
            controller.moveCamera(last.lat, last.lng, STREET_ZOOM)
        }
    }

    SubPageLayout(
        title = stringResource(R.string.title_manage_data),
        onBack = onClose,
        actions = {
            IconButton(
                onClick = { manageDataViewModel.loadManageData() },
                enabled = !manageDataUiState.isLoading,
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.refresh_data),
                )
            }
        },
    ) { innerPadding ->
        if (manageDataUiState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else if (dataList.isEmpty() && collectionRoutes.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Rounded.Storage,
                    title = stringResource(R.string.no_data_collected),
                    description = stringResource(R.string.manage_data_empty_desc),
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())
            ) {
                Card(
                    colors = AppDefaults.cardColors(),
                    modifier =
                        Modifier.fillMaxWidth()
                            .weight(0.36f)
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AppMapView(
                            mapEngine = uiState.mapEngine,
                            modifier = Modifier.fillMaxSize(),
                            onMapReady = { controller ->
                                mapController = controller
                                controller.disableUiControls()
                            },
                        )

                        ElevatedCard(
                            shape = CircleShape,
                            colors = AppDefaults.mapOverlayColors(),
                            modifier = Modifier.align(Alignment.TopEnd).padding(AppSpacing.md),
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        R.string.local_collection_records_count,
                                        pluralStringResource(
                                            R.plurals.local_collection_points_count,
                                            dataList.size,
                                            dataList.size,
                                        ),
                                        pluralStringResource(
                                            R.plurals.local_collection_routes_count,
                                            collectionRoutes.size,
                                            collectionRoutes.size,
                                        ),
                                    ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier =
                                    Modifier.padding(
                                        horizontal = AppSpacing.md,
                                        vertical = AppSpacing.sm,
                                    ),
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(0.64f),
                    contentPadding =
                        PaddingValues(
                            start = AppSpacing.lg,
                            end = AppSpacing.lg,
                            top = AppSpacing.sm,
                            bottom = innerPadding.calculateBottomPadding() + AppSpacing.xl,
                        ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                ) {
                    items(collectionRoutes, key = { "collection-route-${it.route.id}" }) { route ->
                        Box(Modifier.animateItem()) {
                            CollectedRouteCard(
                                route,
                                onClick = {
                                    viewModel.selectCollectedRoute(route.route.id)
                                    mapController?.let {
                                        CollectionRouteMapHelper.show(it, route.route, palette, 120)
                                    }
                                },
                            ) {
                                CollectedDataMenu(
                                    onEdit = { editingRoute = route.route },
                                    onDelete = { deletingRoute = route.route },
                                    favorited = route.route.routePoints() in favoritedRoutes,
                                    onFavorite = {
                                        viewModel.toggleCollectedRouteFavorite(route.route)
                                    },
                                )
                            }
                        }
                    }
                    items(dataList, key = { it.location.id }) { item ->
                        Box(Modifier.animateItem()) {
                            CollectedLocationCard(
                                item,
                                onClick = {
                                    viewModel.selectCollectedLocation(
                                        item.location.id,
                                        announce = true,
                                    )
                                    mapController?.animateCamera(
                                        item.location.lat,
                                        item.location.lng,
                                        STREET_ZOOM,
                                    )
                                },
                            ) {
                                CollectedDataMenu(
                                    onEdit = { editingItem = item },
                                    onDelete = { itemToDelete = item },
                                    favorited =
                                        uiState.savedLocations.any {
                                            it.isAt(item.location.lat, item.location.lng)
                                        },
                                    onFavorite = {
                                        viewModel.toggleCollectedLocationFavorite(item.location.id)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingItem?.let { editing ->
        val currentItem = dataList.find { it.location.id == editing.location.id } ?: editing
        EditLocationDataDialog(
            item = currentItem,
            onDismiss = { editingItem = null },
            onSave = {
                lat,
                lng,
                placeName,
                remark,
                selectedWifiBssid,
                selectedBluetoothAddress,
                selectedCellKey ->
                manageDataViewModel.updateManageDataMetadata(
                    currentItem.location.id,
                    lat,
                    lng,
                    placeName,
                    remark,
                    selectedWifiBssid,
                    selectedBluetoothAddress,
                    selectedCellKey,
                ) {
                    viewModel.syncFavoriteCoordinateIfExists(
                        currentItem.location.lat,
                        currentItem.location.lng,
                        lat,
                        lng,
                    )
                    if (uiState.pinnedCollectedLocationId == currentItem.location.id)
                        viewModel.selectCollectedLocation(currentItem.location.id)
                }
                editingItem = null
            },
            onSaveWifi = { wifi ->
                manageDataViewModel.saveOrUpdateLocationWifi(
                    locationId = currentItem.location.id,
                    bssid = wifi.bssid,
                    ssid = wifi.ssid,
                    frequency = wifi.frequency,
                    level = wifi.level,
                    capabilities = wifi.capabilities,
                    vendor = wifi.vendor,
                    isConnected = wifi.isConnected,
                    isDesignatedSimulation = wifi.isDesignated,
                )
            },
            onDeleteWifi = { bssid ->
                manageDataViewModel.deleteLocationWifi(
                    locationId = currentItem.location.id,
                    bssid = bssid,
                )
            },
            onSaveCell = { cell ->
                manageDataViewModel.saveOrUpdateLocationCell(
                    locationId = currentItem.location.id,
                    cellKey = cell.cellKey,
                    type = cell.type,
                    mcc = cell.mcc,
                    mnc = cell.mnc,
                    tac = cell.tac,
                    ci = cell.ci,
                    pci = cell.pci,
                    lac = cell.lac,
                    cid = cell.cid,
                    psc = cell.psc,
                    nci = cell.nci,
                    networkId = cell.networkId,
                    systemId = cell.systemId,
                    basestationId = cell.basestationId,
                    dbm = cell.dbm,
                    isRegistered = cell.isRegistered,
                    isDesignated = cell.isDesignated,
                )
            },
            onDeleteCell = { cellKey ->
                manageDataViewModel.deleteLocationCell(
                    locationId = currentItem.location.id,
                    cellKey = cellKey,
                )
            },
            onSaveBluetooth = { bt ->
                manageDataViewModel.saveOrUpdateLocationBluetooth(
                    locationId = currentItem.location.id,
                    address = bt.address,
                    name = bt.name,
                    scanRecordHex = bt.scanRecordHex,
                    rssi = bt.rssi,
                    isDesignated = bt.isDesignated,
                )
            },
            onDeleteBluetooth = { address ->
                manageDataViewModel.deleteLocationBluetooth(
                    locationId = currentItem.location.id,
                    address = address,
                )
            },
        )
    }

    editingRoute?.let { route ->
        CollectionRouteInfoDialog(
            route,
            uiState.isSavingCollectionInfo,
            editing = true,
            onDismiss = { editingRoute = null },
            onSave = { name, remark ->
                viewModel.saveCollectionRouteInfo(
                    route.id,
                    name,
                    remark,
                    closePending = false,
                    onSaved = { editingRoute = null },
                )
            },
        )
    }
    deletingRoute?.let { route ->
        ManageDeleteConfirmDialog(
            title = stringResource(R.string.collection_route_delete_title),
            message = stringResource(R.string.collection_route_delete_message, route.name),
            onDismiss = { deletingRoute = null },
            onConfirm = {
                viewModel.deleteCollectedRoute(route.id)
                deletingRoute = null
            },
        )
    }

    itemToDelete?.let { targetItem ->
        ManageDeleteConfirmDialog(
            title = stringResource(R.string.delete_data_title),
            message =
                stringResource(
                    R.string.delete_data_confirm_format,
                    targetItem.location.displayName(),
                ),
            onDismiss = { itemToDelete = null },
            onConfirm = {
                manageDataViewModel.deleteManageDataSingle(targetItem.location.id)
                itemToDelete = null
            },
        )
    }
}
