package io.github.amahteru.locationspoofer.ui.screen.tabs.route

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.RoutePlanStage
import io.github.amahteru.locationspoofer.data.model.RouteRunMode
import io.github.amahteru.locationspoofer.data.model.routePoints
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.ManageDataViewModel
import io.github.amahteru.locationspoofer.viewmodel.setMapType
import org.koin.androidx.compose.koinViewModel

private const val CURRENT_MARKER = "current"

@Composable
fun RouteMapLayer(
    viewModel: MainViewModel,
    uiState: AppState,
    map: AppMapController?,
    cameraInsets: MapCameraInsets,
    waypointsKnown: Boolean,
    followArmed: MutableState<Boolean>,
    manageDataViewModel: ManageDataViewModel = koinViewModel(),
) {
    val collectionRoutes by viewModel.collectionRoutes.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize
    val stage = uiState.routePlanStage
    val routePoints = uiState.routePoints

    LaunchedEffect(map, uiState.mapType) { map?.setMapType(uiState.mapType) }

    val manageDataList = manageDataViewModel.uiState.collectAsStateWithLifecycle().value.dataList
    val palette = rememberMapPalette()
    val routeLayer = remember { MapRouteLayer() }
    var baseLayerVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(
        map,
        manageDataList,
        collectionRoutes,
        uiState.selectedCollectionRouteId,
        palette,
    ) {
        if (map == null) return@LaunchedEffect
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
        if (map == null) return@LaunchedEffect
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
        map,
        uiState.selectedCollectionRouteId,
    ) {
        if (
            (uiState.routePlanStage == RoutePlanStage.RUNNING ||
                (uiState.routePlanStage == RoutePlanStage.READY &&
                    uiState.selectedCollectionRouteId != null)) && routePoints.size >= 2
        ) {
            map?.fitRoute(routePoints, density, cameraInsets)
        }
    }

    LaunchedEffect(lat, lng) {
        if (
            stage != RoutePlanStage.RUNNING ||
                !uiState.isSpoofingActive ||
                lat == null ||
                lng == null
        )
            return@LaunchedEffect
        if (map == null) return@LaunchedEffect
        val point = map.screenLocation(lat, lng) ?: return@LaunchedEffect
        val inside =
            with(density) {
                point.x in
                    cameraInsets.left.roundToPx()..windowSize.width -
                            cameraInsets.right.roundToPx() &&
                    point.y in
                        cameraInsets.top.roundToPx()..windowSize.height -
                                cameraInsets.bottom.roundToPx()
            }
        when {
            uiState.routeRunMode == RouteRunMode.MANUAL -> map.moveCamera(lat, lng)
            inside -> followArmed.value = true
            followArmed.value -> map.animateCamera(lat, lng)
        }
    }
}
