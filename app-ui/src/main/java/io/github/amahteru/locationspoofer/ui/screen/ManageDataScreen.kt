package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.db.CollectionRouteRecord
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.db.displayName
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.isAt
import io.github.amahteru.locationspoofer.data.model.routePoints
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.screen.managedata.EditLocationDataDialog
import io.github.amahteru.locationspoofer.ui.screen.managedata.ManageDeleteConfirmDialog
import io.github.amahteru.locationspoofer.ui.screen.tabs.route.fitRoute
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.viewmodel.*
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel

private val PreviewInsets =
    MapCameraInsets(AppSpacing.xl, AppSpacing.xxl * 2, AppSpacing.xl, AppSpacing.xl)

private enum class ManageDataContent {
    Loading,
    Empty,
    Records,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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

    val collectedData by viewModel.collectedData.collectAsStateWithLifecycle()
    val dataList = collectedData.points
    val collectionRoutes = collectedData.routes
    var editingRoute by remember { mutableStateOf<CollectionRouteRecord?>(null) }
    var deletingRoute by remember { mutableStateOf<CollectionRouteRecord?>(null) }

    val favoritedRoutes =
        remember(uiState.savedRoutes) { uiState.savedRoutes.mapTo(HashSet()) { it.points } }

    LaunchedEffect(mapController, uiState.mapType) {
        mapController?.setMapType(uiState.mapType)
    }

    val density = LocalDensity.current
    val palette = rememberMapPalette()
    val drawnRoutes = remember { mutableSetOf<Long>() }
    LaunchedEffect(mapController, dataList, collectionRoutes, palette) {
        val controller = mapController ?: return@LaunchedEffect
        controller.clear()
        val locations = dataList.map { it.location }
        val last = locations.lastOrNull()
        MapCoverageHelper.drawCoverage(controller, locations, palette, last?.lat, last?.lng)
        drawnRoutes.clear()
        collectionRoutes.take(CollectionRouteMapHelper.MAX_ROUTES).forEach { route ->
            CollectionRouteMapHelper.draw(controller, route.route, palette)
            drawnRoutes += route.route.id
        }
        if (collectionRoutes.isNotEmpty()) {
            val points = collectionRoutes.first().route.routePoints()
            points.firstOrNull()?.let { controller.moveCamera(it.lat, it.lng, STREET_ZOOM) }
            delay(300)
            controller.fitRoute(points, density, PreviewInsets)
        } else if (last != null) {
            controller.moveCamera(last.lat, last.lng, STREET_ZOOM)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { AppSnackbar.Host() },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.title_manage_data)) },
                navigationIcon = { BackButton(onClose) },
            )
        },
    ) { innerPadding ->
        val content =
            when {
                collectedData.isLoading -> ManageDataContent.Loading
                dataList.isEmpty() && collectionRoutes.isEmpty() -> ManageDataContent.Empty
                else -> ManageDataContent.Records
            }
        AnimatedContent(
            targetState = content,
            transitionSpec = AppMotion.crossfade(),
            contentAlignment = Alignment.Center,
        ) { shown ->
            when (shown) {
                ManageDataContent.Loading ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(innerPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }

                ManageDataContent.Empty ->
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

                ManageDataContent.Records ->
                    Column(
                        modifier =
                            Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())
                    ) {
                        Card(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .weight(0.36f)
                                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm),
                            shape = MaterialTheme.shapes.extraLarge,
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

                                Card(
                                    shape = CircleShape,
                                    colors = AppDefaults.mapOverlayColors(),
                                    modifier =
                                        Modifier.align(Alignment.TopEnd).padding(AppSpacing.md),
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
                            verticalArrangement =
                                Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                        ) {
                            collectedDataItems(
                                routes = collectionRoutes,
                                locations = dataList,
                                onRouteClick = { route ->
                                    viewModel.selectCollectedRoute(route.route.id)
                                    mapController?.let {
                                        if (drawnRoutes.add(route.route.id))
                                            CollectionRouteMapHelper.draw(it, route.route, palette)
                                        it.fitRoute(
                                            route.route.routePoints(),
                                            density,
                                            PreviewInsets,
                                        )
                                    }
                                },
                                onLocationClick = { item ->
                                    if (viewModel.canReplaceRoute())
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
                                routeTrailing = { route ->
                                    CollectedDataMenu(
                                        favorited = route.route.routePoints() in favoritedRoutes,
                                        onFavorite = {
                                            viewModel.toggleCollectedRouteFavorite(route.route)
                                        },
                                        onEdit = { editingRoute = route.route },
                                        onDelete = { deletingRoute = route.route },
                                    )
                                },
                                locationTrailing = { item ->
                                    CollectedDataMenu(
                                        favorited =
                                            uiState.savedLocations.any {
                                                it.isAt(item.location.lat, item.location.lng)
                                            },
                                        onFavorite = {
                                            viewModel.toggleCollectedLocationFavorite(
                                                item.location.id
                                            )
                                        },
                                        onEdit = { editingItem = item },
                                        onDelete = { itemToDelete = item },
                                    )
                                },
                            )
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
            onSaveWifi = { original, edited ->
                manageDataViewModel.saveLocationWifi(currentItem.location.id, original, edited)
            },
            onDeleteWifi = { bssid ->
                manageDataViewModel.deleteLocationWifi(
                    locationId = currentItem.location.id,
                    bssid = bssid,
                )
            },
            onSaveCell = { original, edited ->
                manageDataViewModel.saveLocationCell(currentItem.location.id, original, edited)
            },
            onDeleteCell = { cellKey ->
                manageDataViewModel.deleteLocationCell(
                    locationId = currentItem.location.id,
                    cellKey = cellKey,
                )
            },
            onSaveBluetooth = { original, edited ->
                manageDataViewModel.saveLocationBluetooth(currentItem.location.id, original, edited)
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
                    onSaved = { if (editingRoute == route) editingRoute = null },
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

@Composable
private fun CollectedDataMenu(
    favorited: Boolean,
    onFavorite: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    MoreActionsButton(
        listOf(
            MenuAction(
                stringResource(
                    if (favorited) R.string.remove_from_favorites else R.string.bookmark
                ),
                if (favorited) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                onClick = onFavorite,
            ),
            MenuAction(stringResource(R.string.edit), Icons.Rounded.Edit, onClick = onEdit),
        ),
        listOf(
            MenuAction(
                stringResource(R.string.delete),
                Icons.Rounded.DeleteOutline,
                destructive = true,
                onClick = onDelete,
            )
        ),
    )
}
