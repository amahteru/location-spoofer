package io.github.amahteru.locationspoofer.ui.screen.tabs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.RoutePlanStage
import io.github.amahteru.locationspoofer.data.model.RouteRunMode
import io.github.amahteru.locationspoofer.data.model.SavedRoute
import io.github.amahteru.locationspoofer.data.model.routePoints
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.screen.PlaceSearchBar
import io.github.amahteru.locationspoofer.ui.screen.RenameDialog
import io.github.amahteru.locationspoofer.ui.screen.SaveNameDialog
import io.github.amahteru.locationspoofer.ui.screen.tabs.route.*
import io.github.amahteru.locationspoofer.viewmodel.*
import org.koin.androidx.compose.koinViewModel

@Composable
fun RouteTab(
    viewModel: MainViewModel,
    uiState: AppState,
    mapController: AppMapController?,
    bottomBarHeight: Dp,
    onNavigateToLocation: () -> Unit,
    isActive: Boolean = true,
    manageDataViewModel: ManageDataViewModel = koinViewModel(),
) {
    val collectionRoutes by viewModel.collectionRoutes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showMapTypeDialog by remember { mutableStateOf(false) }
    var showConfigDialog by remember { mutableStateOf(false) }
    var showSaveRouteDialog by remember { mutableStateOf(false) }
    var renamingRoute by remember { mutableStateOf<SavedRoute?>(null) }
    var tabSize by remember { mutableStateOf(IntSize.Zero) }
    val panelState = rememberMapPanelState()

    val stage = uiState.routePlanStage
    val routePoints = uiState.routePoints
    val waypointsKnown = !(uiState.useRealRoute && stage == RoutePlanStage.RUNNING)

    val density = LocalDensity.current
    val cameraInsets = mapPanelCameraInsets(panelState, bottomBarHeight)

    LaunchedEffect(stage, uiState.isFetchingRoute) {
        if (stage == RoutePlanStage.RUNNING || uiState.isFetchingRoute) panelState.collapse()
    }

    LaunchedEffect(mapController, uiState.mapType, isActive) {
        if (!isActive) return@LaunchedEffect
        mapController?.setMapType(uiState.mapType)
    }

    val manageDataList = manageDataViewModel.uiState.collectAsStateWithLifecycle().value.dataList
    val palette = rememberMapPalette()
    val routeLayer = remember { MapRouteLayer() }
    var baseLayerVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(
        mapController,
        manageDataList,
        isActive,
        collectionRoutes,
        uiState.selectedCollectionRouteId,
        palette,
    ) {
        if (!isActive) return@LaunchedEffect
        val map = mapController ?: return@LaunchedEffect
        map.clear()
        routeLayer.reset()
        collectionRoutes
            .firstOrNull { it.route.id == uiState.selectedCollectionRouteId }
            ?.let {
                CollectionRouteMapHelper.draw(map, it.route, palette)
            }
        MapCoverageHelper.drawCoverage(map, manageDataList.map { it.location }, palette)
        baseLayerVersion++
    }

    val lat = uiState.latitudeInput.toDoubleOrNull()
    val lng = uiState.longitudeInput.toDoubleOrNull()
    LaunchedEffect(
        routePoints,
        baseLayerVersion,
        stage,
        uiState.useRealRoute,
        uiState.isSpoofingActive,
        lat,
        lng,
    ) {
        if (!isActive) return@LaunchedEffect
        val map = mapController ?: return@LaunchedEffect
        routeLayer.update(
            map,
            routePoints,
            palette,
            showWaypoints = waypointsKnown,
            extraMarkers =
                if (uiState.isSpoofingActive && lat != null && lng != null) {
                    mapOf(CURRENT_MARKER to MapMarkerSpec(lat, lng, palette.current))
                } else emptyMap(),
        )
    }

    LaunchedEffect(
        uiState.routePlanStage,
        routePoints,
        isActive,
        mapController,
        uiState.selectedCollectionRouteId,
    ) {
        if (!isActive) return@LaunchedEffect
        if (
            (uiState.routePlanStage == RoutePlanStage.RUNNING ||
                (uiState.routePlanStage == RoutePlanStage.READY &&
                    uiState.selectedCollectionRouteId != null)) && routePoints.size >= 2
        ) {
            mapController?.fitRoute(routePoints, density, cameraInsets)
        }
    }

    var followArmed by remember(stage) { mutableStateOf(false) }
    LaunchedEffect(lat, lng) {
        if (
            !isActive ||
                stage != RoutePlanStage.RUNNING ||
                !uiState.isSpoofingActive ||
                lat == null ||
                lng == null
        )
            return@LaunchedEffect
        val map = mapController ?: return@LaunchedEffect
        val point = map.screenLocation(lat, lng) ?: return@LaunchedEffect
        val inside =
            with(density) {
                point.x in
                    cameraInsets.left.roundToPx()..tabSize.width -
                            cameraInsets.right.roundToPx() &&
                    point.y in
                        cameraInsets.top.roundToPx()..tabSize.height -
                                cameraInsets.bottom.roundToPx()
            }
        when {
            uiState.routeRunMode == RouteRunMode.MANUAL -> map.moveCamera(lat, lng)
            inside -> followArmed = true
            followArmed -> map.animateCamera(lat, lng)
        }
    }

    val confirmPoint = {
        val lat = mapController?.cameraTargetLat ?: uiState.latitudeInput.toDoubleOrNull()
        val lng = mapController?.cameraTargetLng ?: uiState.longitudeInput.toDoubleOrNull()
        if (lat != null && lng != null) viewModel.addRoutePoint(lat, lng)
    }
    val openSavedRoute = { route: SavedRoute ->
        val loaded = viewModel.loadSavedRoute(route)
        if (loaded && route.points.size >= 2) {
            mapController?.fitRoute(route.points, density, cameraInsets)
        } else {
            route.points.firstOrNull()?.let {
                mapController?.animateCamera(it.lat, it.lng, STREET_ZOOM)
            }
        }
        panelState.collapse()
    }

    Box(Modifier.fillMaxSize().onSizeChanged { tabSize = it }) {
        MapPanelScaffold(
            state = panelState,
            bottomBarHeight = bottomBarHeight,
            expandable = !uiState.isFetchingRoute,
            searchBar = { barModifier ->
                PlaceSearchBar(
                    mapEngine = uiState.mapEngine,
                    onResultClick = { poi ->
                        followArmed = false
                        mapController?.animateCamera(poi.lat, poi.lng, STREET_ZOOM)
                    },
                    onLayersClick = { showMapTypeDialog = true },
                    modifier = barModifier,
                )
            },
            toolbar = {
                MapControlToolbar(
                    onLocateClick = {
                        viewModel.fetchCurrentLocation(context) { lat, lng ->
                            mapController?.focusOn(lat, lng)
                        }
                    }
                )
            },
            header = {
                RoutePanelHeader(
                    uiState = uiState,
                    stage = stage,
                    pointCount = routePoints.size,
                    waypointsKnown = waypointsKnown,
                )
            },
            actions = {
                RoutePanelActions(
                    state = panelState,
                    uiState = uiState,
                    stage = stage,
                    pointCount = routePoints.size,
                    onAddPoint = confirmPoint,
                    onUndoPoint = { viewModel.undoLastRoutePoint() },
                    onFinishSelecting = { viewModel.finishSelectingPoints() },
                    onRestartSelecting = { viewModel.restartSelectingPoints() },
                    onSaveRoute = { showSaveRouteDialog = true },
                    onStartPlanning = {
                        viewModel.prepareRouteSimulationOptions { showConfigDialog = true }
                    },
                    onCancelPlanning = { viewModel.cancelRoutePlanning() },
                    onPauseRoute = { viewModel.pauseRoute() },
                    onResumeRoute = { viewModel.resumeRoute() },
                    onHoldPosition = {
                        viewModel.holdRouteAtCurrentPosition()
                        onNavigateToLocation()
                    },
                    onReplanRoute = { viewModel.replanRouteFromCurrentPosition() },
                    onStopRoute = { viewModel.stopRoutePlanning() },
                )
            },
            list = { listModifier ->
                if (routePoints.isEmpty()) {
                    SavedRoutesList(
                        savedRoutes = uiState.savedRoutes,
                        onSelect = openSavedRoute,
                        onRename = { renamingRoute = it },
                        onDelete = { viewModel.deleteSavedRoute(it) },
                        modifier = listModifier,
                    )
                } else {
                    WaypointList(
                        points = routePoints,
                        palette = palette,
                        showWaypoints = waypointsKnown,
                        onRestartSelecting =
                            if (stage == RoutePlanStage.SELECTING) {
                                {
                                    viewModel.restartSelectingPoints()
                                    panelState.collapse()
                                }
                            } else null,
                        modifier = listModifier,
                    )
                }
            },
        )
    }

    if (showConfigDialog) {
        RouteConfigSheet(
            uiState = uiState,
            onDismiss = {
                showConfigDialog = false
                viewModel.cancelRouteSimulationOptions()
            },
            onStartRoute = {
                showConfigDialog = false
                viewModel.startRoutePlanning()
            },
            onRunModeChange = viewModel::setRouteRunMode,
            onSpeedChange = viewModel::setRouteSimMode,
            onCustomSpeedChange = viewModel::setCustomSpeedMs,
            onUseRealRouteChange = viewModel::setUseRealRoute,
            onStopAtDestinationChange = viewModel::setStopAtDestination,
            onToggleWifi = viewModel::toggleMockWifi,
            onToggleCell = viewModel::toggleMockCell,
            onToggleBluetooth = viewModel::toggleMockBluetooth,
            onToggleJitter = viewModel::toggleEnableJitter,
            onAltitudeChange = viewModel::setAltitude,
            onAltitudeVariationChange = viewModel::setAltitudeVariation,
            onSatelliteCountChange = viewModel::setSatelliteCount,
        )
    }

    if (showMapTypeDialog) {
        MapTypeSheet(
            currentMapType = uiState.mapType,
            onMapTypeChange = { viewModel.setMapType(it) },
            currentMapEngine = uiState.mapEngine,
            onMapEngineChange = { viewModel.setMapEngine(it) },
            onDismiss = { showMapTypeDialog = false },
        )
    }

    if (showSaveRouteDialog) {
        SaveNameDialog(
            title = stringResource(R.string.bookmark_current_route),
            label = stringResource(R.string.route_name),
            supportingText =
                pluralStringResource(
                    R.plurals.selected_waypoints_count,
                    routePoints.size,
                    routePoints.size,
                ),
            onConfirm = { name ->
                viewModel.saveRoute(name, routePoints)
                showSaveRouteDialog = false
            },
            onDismiss = { showSaveRouteDialog = false },
        )
    }

    renamingRoute?.let { target ->
        RenameDialog(
            initialName = target.name,
            onConfirm = { name ->
                viewModel.renameSavedRoute(target, name)
                renamingRoute = null
            },
            onDismiss = { renamingRoute = null },
        )
    }
}

private const val CURRENT_MARKER = "current"
