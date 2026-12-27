package io.github.amahteru.locationspoofer.ui.screen.tabs

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.RoutePlanStage
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.screen.BottomTab
import io.github.amahteru.locationspoofer.ui.screen.PlaceSearchBar
import io.github.amahteru.locationspoofer.ui.screen.tabs.location.*
import io.github.amahteru.locationspoofer.ui.screen.tabs.route.*
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import io.github.amahteru.locationspoofer.viewmodel.*

@Composable
fun MapTab(
    tab: BottomTab,
    viewModel: MainViewModel,
    uiState: AppState,
    mapController: AppMapController?,
    bottomBarHeight: Dp,
    backEnabled: Boolean,
    onTabChange: (BottomTab) -> Unit,
) {
    val density = LocalDensity.current
    val motionScheme = MaterialTheme.motionScheme
    val panelState = rememberMapPanelState()
    val cameraInsets = mapPanelCameraInsets(panelState, bottomBarHeight)
    var showMapTypeSheet by rememberSaveable { mutableStateOf(false) }
    val isRoute = tab == BottomTab.Route

    val stage = uiState.routePlanStage
    val waypointsKnown = !(uiState.followsRealRoute && stage == RoutePlanStage.RUNNING)
    val followArmed = remember(stage, tab) { mutableStateOf(false) }
    val running =
        if (isRoute) stage == RoutePlanStage.RUNNING || uiState.isFetchingRoute
        else uiState.isSpoofingActive
    LaunchedEffect(tab) { panelState.collapse() }
    LaunchedEffect(running) { if (running) panelState.collapse() }

    val goTo = { lat: Double, lng: Double ->
        if (isRoute || viewModel.canReplaceRoute()) {
            if (isRoute) followArmed.value = false else viewModel.selectPoint(lat, lng)
            mapController?.animateCamera(lat, lng, STREET_ZOOM)
        }
    }
    val fitRoute = { points: List<LatLng> ->
        mapController?.fitRoute(points, density, cameraInsets)
        Unit
    }

    if (isRoute) {
        RouteMapLayer(
            viewModel = viewModel,
            uiState = uiState,
            map = mapController,
            cameraInsets = cameraInsets,
            waypointsKnown = waypointsKnown,
            followArmed = followArmed,
        )
    } else {
        LocationMapLayer(viewModel, uiState, mapController)
    }

    MapPanelScaffold(
        state = panelState,
        bottomBarHeight = bottomBarHeight,
        expandable = !(isRoute && uiState.isFetchingRoute),
        backEnabled = backEnabled,
        searchBar = { barModifier ->
            PlaceSearchBar(
                mapEngine = uiState.mapEngine,
                googleApiKey = uiState.googleApiKey,
                onResultClick = { poi -> goTo(poi.lat, poi.lng) },
                onLayersClick = { showMapTypeSheet = true },
                modifier = barModifier,
            )
        },
        toolbar = {
            MapControlToolbar(
                onLocateClick = {
                    viewModel.fetchCurrentLocation { lat, lng ->
                        mapController?.focusOn(lat, lng)
                    }
                },
                extraVisible = !isRoute,
            ) {
                LocalDataButton(
                    viewModel = viewModel,
                    uiState = uiState,
                    mapController = mapController,
                    onSelectRoute = { onTabChange(BottomTab.Route) },
                )
            }
        },
        header = {
            MapPanelHeader(
                if (isRoute) routePanelInfo(uiState, waypointsKnown) else locationPanelInfo(uiState)
            )
            PinnedLocation(
                name = uiState.pinnedLocationName,
                visible = !isRoute && uiState.pinnedCollectedLocationId != null,
                onClear = { viewModel.clearPinnedCollectedLocation() },
            )
        },
        actions = {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    fadeIn(motionScheme.defaultEffectsSpec()) togetherWith
                        ExitTransition.KeepUntilTransitionsFinished
                },
                contentAlignment = Alignment.BottomCenter,
            ) { target ->
                Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
                    if (target == BottomTab.Route) {
                        RouteActions(
                            viewModel = viewModel,
                            uiState = uiState,
                            panelState = panelState,
                            mapController = mapController,
                            onHoldPosition = { onTabChange(BottomTab.Location) },
                        )
                    } else {
                        LocationActions(viewModel, uiState, panelState, goTo)
                    }
                }
            }
        },
        list = { listModifier ->
            if (isRoute) {
                RouteList(viewModel, uiState, panelState, waypointsKnown, listModifier) { points ->
                    if (points.size >= 2) fitRoute(points)
                    else points.firstOrNull()?.let { goTo(it.lat, it.lng) }
                }
            } else {
                SavedLocationsList(
                    savedLocations = uiState.savedLocations,
                    onSelect = { location ->
                        goTo(location.lat, location.lng)
                        panelState.collapse()
                    },
                    onRename = viewModel::renameSavedLocation,
                    onDelete = viewModel::removeSavedLocation,
                    modifier = listModifier,
                )
            }
        },
    )

    if (showMapTypeSheet) {
        MapTypeSheet(
            currentMapType = uiState.mapType,
            onMapTypeChange = viewModel::setMapType,
            currentMapEngine = uiState.mapEngine,
            onMapEngineChange = viewModel::setMapEngine,
            onDismiss = { showMapTypeSheet = false },
        )
    }
}
