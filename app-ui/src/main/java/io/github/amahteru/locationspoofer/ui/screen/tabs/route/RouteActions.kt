package io.github.amahteru.locationspoofer.ui.screen.tabs.route

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.RoutePlanStage
import io.github.amahteru.locationspoofer.data.model.RoutePoint
import io.github.amahteru.locationspoofer.data.model.routePoints
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.screen.SaveNameDialog
import io.github.amahteru.locationspoofer.viewmodel.*

private enum class RouteDialog {
    Config,
    Save,
}

@Composable
fun RouteActions(
    viewModel: MainViewModel,
    uiState: AppState,
    panelState: MapPanelState,
    mapController: AppMapController?,
    onHoldPosition: () -> Unit,
) {
    var dialog by rememberSaveable { mutableStateOf<RouteDialog?>(null) }
    val routePoints = uiState.routePoints

    RoutePanelActions(
        state = panelState,
        uiState = uiState,
        onAddPoint = {
            val lat = mapController?.cameraTargetLat ?: uiState.latitudeInput.toDoubleOrNull()
            val lng = mapController?.cameraTargetLng ?: uiState.longitudeInput.toDoubleOrNull()
            if (lat != null && lng != null) viewModel.addRoutePoint(lat, lng)
        },
        onUndoPoint = { viewModel.undoLastRoutePoint() },
        onFinishSelecting = { viewModel.finishSelectingPoints() },
        onRestartSelecting = { viewModel.restartSelectingPoints() },
        onSaveRoute = { dialog = RouteDialog.Save },
        onStartPlanning = { dialog = RouteDialog.Config },
        onCancelPlanning = { viewModel.cancelRoutePlanning() },
        onPauseRoute = { viewModel.pauseRoute() },
        onResumeRoute = { viewModel.resumeRoute() },
        onHoldPosition = {
            viewModel.holdRouteAtCurrentPosition()
            onHoldPosition()
        },
        onReplanRoute = { viewModel.replanRouteFromCurrentPosition() },
        onStopRoute = { viewModel.stopRoutePlanning() },
    )

    when (dialog) {
        RouteDialog.Config -> {
            val startRecords = remember {
                routePoints
                    .firstOrNull()
                    ?.let { viewModel.environmentRecordsAt(it.lat, it.lng) }
                    .orEmpty()
            }
            RouteConfigSheet(
                uiState = uiState.withMockCapabilities(startRecords),
                onDismiss = { dialog = null },
                onStartRoute = {
                    dialog = null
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

        RouteDialog.Save ->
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
                    dialog = null
                },
                onDismiss = { dialog = null },
            )

        null -> Unit
    }
}

@Composable
fun RouteList(
    viewModel: MainViewModel,
    uiState: AppState,
    panelState: MapPanelState,
    waypointsKnown: Boolean,
    modifier: Modifier,
    onShowRoute: (List<RoutePoint>) -> Unit,
) {
    if (uiState.routePoints.isEmpty()) {
        SavedRoutesList(
            savedRoutes = uiState.savedRoutes,
            onSelect = { route ->
                val loaded = viewModel.loadSavedRoute(route)
                onShowRoute(if (loaded) route.points else route.points.take(1))
                panelState.collapse()
            },
            onRename = viewModel::renameSavedRoute,
            onDelete = viewModel::deleteSavedRoute,
            modifier = modifier,
        )
    } else {
        WaypointList(
            points = uiState.routePoints,
            palette = rememberMapPalette(),
            showWaypoints = waypointsKnown,
            onRestartSelecting =
                if (uiState.routePlanStage == RoutePlanStage.SELECTING) {
                    {
                        viewModel.restartSelectingPoints()
                        panelState.collapse()
                    }
                } else null,
            modifier = modifier,
        )
    }
}
