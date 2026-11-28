package io.github.amahteru.locationspoofer.ui.screen.tabs

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.RoutePlanStage
import io.github.amahteru.locationspoofer.data.model.RouteRunMode
import io.github.amahteru.locationspoofer.data.model.routePoints
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.screen.PlaceSearchBar
import io.github.amahteru.locationspoofer.ui.screen.SaveNameDialog
import io.github.amahteru.locationspoofer.ui.screen.tabs.route.*
import io.github.amahteru.locationspoofer.ui.theme.AppElevation
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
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
    manageDataViewModel: ManageDataViewModel = koinViewModel()
) {
    val motionScheme = MaterialTheme.motionScheme
    val collectionRoutes by viewModel.collectionRoutes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showMapTypeDialog by remember { mutableStateOf(false) }
    var showConfigDialog by remember { mutableStateOf(false) }
    var showSaveRouteDialog by remember { mutableStateOf(false) }
    var showSavedRoutesDialog by remember { mutableStateOf(false) }
    var bottomActionHeightPx by remember { mutableIntStateOf(0) }
    var panelTop by remember { mutableFloatStateOf(0f) }
    var tabBottom by remember { mutableFloatStateOf(0f) }
    var tabRight by remember { mutableFloatStateOf(0f) }

    val stage = uiState.routePlanStage
    val routePoints = uiState.routePoints

    val density = LocalDensity.current
    val bottomActionHeightDp = with(density) { bottomActionHeightPx.toDp() }
    AppSnackbar.BottomInset(bottomActionHeightDp + AppSpacing.sm)

    LaunchedEffect(mapController, uiState.mapType, isActive) {
        if (!isActive) return@LaunchedEffect
        mapController?.setMapType(uiState.mapType)
    }

    val manageDataList = manageDataViewModel.uiState.collectAsStateWithLifecycle().value.dataList
    val palette = rememberMapPalette()
    val markerLayer = remember { MapMarkerLayer() }
    var routeLine by remember { mutableStateOf<AppMapOverlay?>(null) }
    var baseLayerVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(mapController, manageDataList, isActive, collectionRoutes, uiState.selectedCollectionRouteId, palette) {
        if (!isActive) return@LaunchedEffect
        val map = mapController ?: return@LaunchedEffect
        map.clear()
        markerLayer.reset()
        routeLine = null
        collectionRoutes.firstOrNull { it.route.id == uiState.selectedCollectionRouteId }?.let {
            CollectionRouteMapHelper.draw(map, it.route, palette)
        }
        MapCoverageHelper.drawCoverage(map, manageDataList.map { it.location }, palette)
        baseLayerVersion++
    }

    LaunchedEffect(routePoints, baseLayerVersion) {
        if (!isActive) return@LaunchedEffect
        val map = mapController ?: return@LaunchedEffect
        routeLine?.remove()
        routeLine = if (routePoints.size >= 2) map.addPolyline(routePoints.map { it.lat to it.lng }, palette.route, MAP_LINE_WIDTH_DP) else null
    }

    val lat = uiState.latitudeInput.toDoubleOrNull()
    val lng = uiState.longitudeInput.toDoubleOrNull()
    LaunchedEffect(routePoints, baseLayerVersion, stage, uiState.useRealRoute, uiState.isSpoofingActive, lat, lng) {
        if (!isActive) return@LaunchedEffect
        val map = mapController ?: return@LaunchedEffect
        val hideWaypoints = uiState.useRealRoute && stage == RoutePlanStage.RUNNING
        markerLayer.update(map, buildMap {
            routePoints.forEachIndexed { index, point ->
                val style = when {
                    index == 0 -> palette.start
                    index == routePoints.lastIndex -> palette.end
                    hideWaypoints -> return@forEachIndexed
                    else -> palette.waypoint(index + 1)
                }
                put(index, MapMarkerSpec(point.lat, point.lng, style))
            }
            if (uiState.isSpoofingActive && lat != null && lng != null) put(CURRENT_MARKER, MapMarkerSpec(lat, lng, palette.current))
        })
    }

    LaunchedEffect(uiState.routePlanStage, routePoints, isActive, mapController, uiState.selectedCollectionRouteId) {
        if (!isActive) return@LaunchedEffect
        if ((uiState.routePlanStage == RoutePlanStage.RUNNING ||
                (uiState.routePlanStage == RoutePlanStage.READY && uiState.selectedCollectionRouteId != null)) && routePoints.size >= 2) {
            mapController?.fitRoute(routePoints, density, bottomActionHeightDp, bottomBarHeight)
        }
    }

    var followArmed by remember(stage) { mutableStateOf(false) }
    LaunchedEffect(lat, lng) {
        if (!isActive || stage != RoutePlanStage.RUNNING || !uiState.isSpoofingActive || lat == null || lng == null) return@LaunchedEffect
        val map = mapController ?: return@LaunchedEffect
        val point = map.screenLocation(lat, lng) ?: return@LaunchedEffect
        val inside = with(density) {
            point.x in RouteCameraLeft.roundToPx()..(tabRight - RouteCameraRight.toPx()).toInt() &&
                point.y in RouteCameraTop.roundToPx()..panelTop.toInt()
        }
        when {
            uiState.routeRunMode == RouteRunMode.MANUAL -> map.moveCamera(lat, lng)
            inside -> followArmed = true
            followArmed -> map.animateCamera(lat, lng)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                coordinates.boundsInRoot().let {
                    tabBottom = it.bottom
                    tabRight = it.right
                }
            }
    ) {
        AnimatedContent(
            targetState = routePoints.size.takeIf { it > 0 && (stage == RoutePlanStage.IDLE || stage == RoutePlanStage.SELECTING) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = AppSpacing.md),
            contentKey = { it != null },
            contentAlignment = Alignment.Center,
            transitionSpec = {
                (fadeIn(motionScheme.defaultEffectsSpec()) + scaleIn(motionScheme.defaultSpatialSpec(), initialScale = 0.8f)) togetherWith
                    (fadeOut(motionScheme.fastEffectsSpec()) + scaleOut(motionScheme.fastSpatialSpec(), targetScale = 0.8f)) using
                    SizeTransform(clip = false) { _, _ -> motionScheme.defaultSpatialSpec() }
            },
            label = "waypoint_count"
        ) { count ->
            if (count == null) return@AnimatedContent
            Surface(
                modifier = Modifier.animateContentSize(motionScheme.defaultSpatialSpec()),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = AppElevation.floating
            ) {
                Row(
                    modifier = Modifier.padding(start = AppSpacing.lg, end = AppSpacing.xs, top = AppSpacing.xs, bottom = AppSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    Text(
                        stringResource(R.string.selected_waypoints_count, count),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    VerticalDivider(modifier = Modifier.height(24.dp))

                    IconButton(onClick = { viewModel.undoLastRoutePoint() }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.undo))
                    }

                    IconButton(onClick = { viewModel.restartSelectingPoints() }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.reselect))
                    }
                }
            }
        }

        MapControlColumn(anchorTop = panelTop, containerBottom = tabBottom) {
            MapControlGroup {
                MapControlGroupItem(
                    icon = Icons.Rounded.Layers,
                    contentDescription = stringResource(R.string.map_layers),
                    onClick = { showMapTypeDialog = true }
                )
                MapControlGroupItem(
                    icon = Icons.Rounded.Star,
                    contentDescription = stringResource(R.string.route_library),
                    onClick = { showSavedRoutesDialog = true }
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

        RouteBottomPanel(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomBarHeight + AppSpacing.sm, start = AppSpacing.lg, end = AppSpacing.lg)
                .onGloballyPositioned { coordinates ->
                    bottomActionHeightPx = coordinates.size.height
                    panelTop = coordinates.boundsInRoot().top
                },
            stage = stage,
            routePoints = routePoints,
            uiState = uiState,
            onConfirmPoint = {
                val tLat = mapController?.cameraTargetLat
                val tLng = mapController?.cameraTargetLng
                if (tLat != null && tLng != null) {
                    viewModel.addRoutePoint(tLat, tLng)
                } else {
                    val fallbackLat = uiState.latitudeInput.toDoubleOrNull()
                    val fallbackLng = uiState.longitudeInput.toDoubleOrNull()
                    if (fallbackLat != null && fallbackLng != null) {
                        viewModel.addRoutePoint(fallbackLat, fallbackLng)
                    }
                }
            },
            onFinishSelecting = {
                viewModel.finishSelectingPoints()
            },
            onRestartSelecting = {
                viewModel.restartSelectingPoints()
            },
            onSaveRoute = { showSaveRouteDialog = true },
            onStartPlanning = { viewModel.prepareRouteSimulationOptions { showConfigDialog = true } },
            onCancelPlanning = { viewModel.cancelRoutePlanning() },
            onStopRoute = {
                viewModel.stopRoutePlanning()
            },
            onPauseRoute = { viewModel.pauseRoute() },
            onResumeRoute = { viewModel.resumeRoute() },
            onHoldPosition = {
                viewModel.holdRouteAtCurrentPosition()
                onNavigateToLocation()
            },
            onReplanRoute = { viewModel.replanRouteFromCurrentPosition() },
            searchBar = { barModifier ->
                PlaceSearchBar(
                    mapEngine = uiState.mapEngine,
                    onResultClick = { poi -> mapController?.animateCamera(poi.lat, poi.lng, STREET_ZOOM) },
                    modifier = barModifier
                )
            }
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
            onSatelliteCountChange = viewModel::setSatelliteCount
        )
    }

    if (showMapTypeDialog) {
        MapTypeSheet(
            currentMapType = uiState.mapType,
            onMapTypeChange = { viewModel.setMapType(it) },
            currentMapEngine = uiState.mapEngine,
            onMapEngineChange = { viewModel.setMapEngine(it) },
            onDismiss = { showMapTypeDialog = false }
        )
    }

    if (showSaveRouteDialog) {
        SaveNameDialog(
            title = stringResource(R.string.bookmark_current_route),
            label = stringResource(R.string.route_name),
            supportingText = stringResource(R.string.selected_waypoints_count, routePoints.size),
            onConfirm = { name ->
                viewModel.saveRoute(name, routePoints)
                showSaveRouteDialog = false
            },
            onDismiss = { showSaveRouteDialog = false }
        )
    }

    if (showSavedRoutesDialog) {
        SavedRoutesSheet(
            uiState = uiState,
            viewModel = viewModel,
            mapController = mapController,
            bottomActionHeightDp = bottomActionHeightDp,
            bottomBarHeight = bottomBarHeight,
            onDismiss = { showSavedRoutesDialog = false }
        )
    }
}

private const val CURRENT_MARKER = "current"
