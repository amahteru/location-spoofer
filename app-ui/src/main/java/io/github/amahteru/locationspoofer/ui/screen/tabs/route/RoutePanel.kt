package io.github.amahteru.locationspoofer.ui.screen.tabs.route

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.*
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.ui.theme.ExpandWidth
import io.github.amahteru.locationspoofer.ui.theme.itemMotion
import io.github.amahteru.locationspoofer.utils.CoordinateUtils
import io.github.amahteru.locationspoofer.utils.CoordinateUtils.LatLng
import java.util.Locale

private data class RoutePanelStage(val stage: RoutePlanStage?, val pointCount: Int)

@Composable
fun routePanelInfo(uiState: AppState, waypointsKnown: Boolean): MapPanelInfo {
    val pointCount = uiState.routePoints.size
    val nodesCount = pluralStringResource(R.plurals.route_nodes_count, pointCount, pointCount)
    return when {
        uiState.isFetchingRoute ->
            MapPanelInfo(
                icon = Icons.Rounded.Route,
                title = stringResource(R.string.planning_route_trajectory),
                status = nodesCount,
                loading = true,
            )

        uiState.routePlanStage == RoutePlanStage.READY ->
            MapPanelInfo(
                icon = Icons.Rounded.Route,
                title = stringResource(R.string.route_ready),
                status = nodesCount,
            )

        uiState.routePlanStage == RoutePlanStage.RUNNING ->
            runningPanelInfo(uiState, nodesCount.takeIf { waypointsKnown })

        pointCount == 0 ->
            MapPanelInfo(
                icon = Icons.Rounded.Route,
                title = stringResource(R.string.no_waypoints),
                status = stringResource(R.string.pick_start_hint),
            )

        else ->
            MapPanelInfo(
                icon = Icons.Rounded.Route,
                title =
                    pluralStringResource(
                        R.plurals.selected_waypoints_count,
                        pointCount,
                        pointCount,
                    ),
                status = stringResource(R.string.pick_next_point_hint),
            )
    }
}

@Composable
private fun runningPanelInfo(uiState: AppState, nodesCount: String?): MapPanelInfo {
    val paused = uiState.isRoutePaused
    val arrived = uiState.isRouteArrived && !paused
    val isManual = uiState.routeRunMode == RouteRunMode.MANUAL
    val speed =
        stringResource(
            R.string.route_speed_format,
            String.format(Locale.US, "%.1f", uiState.routeSpeedMs),
        )
    return MapPanelInfo(
        icon =
            when {
                paused -> Icons.Rounded.Pause
                arrived -> Icons.Rounded.Flag
                else -> Icons.Rounded.Navigation
            },
        title =
            stringResource(
                when {
                    isManual -> R.string.joystick_controlling_active
                    paused -> R.string.route_paused
                    arrived -> R.string.route_arrived
                    else -> R.string.route_cruising
                }
            ),
        status =
            listOfNotNull(speed.takeIf { !isManual && !arrived }, nodesCount)
                .joinToString(" · ")
                .ifEmpty {
                    null
                },
        active = !paused,
    )
}

@Composable
fun RoutePanelActions(
    state: MapPanelState,
    uiState: AppState,
    onAddPoint: () -> Unit,
    onUndoPoint: () -> Unit,
    onFinishSelecting: () -> Unit,
    onRestartSelecting: () -> Unit,
    onSaveRoute: () -> Unit,
    onStartPlanning: () -> Unit,
    onCancelPlanning: () -> Unit,
    onPauseRoute: () -> Unit,
    onResumeRoute: () -> Unit,
    onHoldPosition: () -> Unit,
    onReplanRoute: () -> Unit,
    onStopRoute: () -> Unit,
) {
    AnimatedContent(
        targetState =
            RoutePanelStage(
                uiState.routePlanStage.takeUnless { uiState.isFetchingRoute },
                uiState.routePoints.size,
            ),
        transitionSpec = AppMotion.crossfade(),
        contentKey = {
            when (it.stage) {
                null -> "FETCHING"
                RoutePlanStage.IDLE -> RoutePlanStage.SELECTING
                else -> it.stage
            }
        },
        contentAlignment = Alignment.BottomCenter,
    ) { (panelStage, count) ->
        ConnectedActions {
            when (panelStage) {
                null ->
                    ConnectedButton(
                        text = stringResource(R.string.cancel),
                        icon = Icons.Rounded.Close,
                        onClick = onCancelPlanning,
                        position = ConnectedPosition.Only,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier.weight(1f),
                    )

                RoutePlanStage.IDLE,
                RoutePlanStage.SELECTING ->
                    SelectingActions(count, onAddPoint, onUndoPoint, onFinishSelecting)

                RoutePlanStage.READY -> {
                    ConnectedButton(
                        text = stringResource(R.string.start_simulation),
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onStartPlanning,
                        position = ConnectedPosition.First,
                        modifier = Modifier.weight(1f),
                    )
                    ConnectedIconButton(
                        icon = Icons.Rounded.StarOutline,
                        contentDescription = stringResource(R.string.bookmark),
                        onClick = onSaveRoute,
                        position = ConnectedPosition.Middle,
                    )
                    ConnectedIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.reselect),
                        onClick = onRestartSelecting,
                        position = ConnectedPosition.Middle,
                    )
                }

                RoutePlanStage.RUNNING -> {
                    val paused = uiState.isRoutePaused
                    ConnectedButton(
                        text =
                            stringResource(
                                if (paused) R.string.route_resume else R.string.route_pause
                            ),
                        icon = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        onClick = if (paused) onResumeRoute else onPauseRoute,
                        position = ConnectedPosition.First,
                        colors =
                            if (paused) ButtonDefaults.buttonColors()
                            else ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier.weight(1f),
                    )
                    EndRouteButton(
                        onHoldPosition = onHoldPosition,
                        onReplanRoute = onReplanRoute,
                        onStopRoute = onStopRoute,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (panelStage != null) {
                if (count == 0) {
                    MapPanelListToggle(
                        state = state,
                        icon = Icons.Rounded.Bookmarks,
                        contentDescription = stringResource(R.string.route_library),
                    )
                } else {
                    MapPanelListToggle(
                        state = state,
                        icon = Icons.Rounded.FormatListNumbered,
                        contentDescription = stringResource(R.string.waypoints),
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.SelectingActions(
    pointCount: Int,
    onAddPoint: () -> Unit,
    onUndoPoint: () -> Unit,
    onFinishSelecting: () -> Unit,
) {
    val empty = pointCount == 0
    ConnectedButton(
        text = addPointLabel(pointCount),
        icon = Icons.Rounded.AddLocation,
        onClick = onAddPoint,
        position = ConnectedPosition.First,
        modifier = Modifier.weight(1f),
    )
    ExpandWidth(visible = !empty) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
        ) {
            ConnectedIconButton(
                icon = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = stringResource(R.string.undo),
                onClick = onUndoPoint,
                position = ConnectedPosition.Middle,
            )
            ConnectedIconButton(
                icon = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.finish_selecting),
                onClick = onFinishSelecting,
                position = ConnectedPosition.Middle,
                enabled = pointCount >= 2,
            )
        }
    }
}

@Composable
private fun EndRouteButton(
    onHoldPosition: () -> Unit,
    onReplanRoute: () -> Unit,
    onStopRoute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showEndMenu by remember { mutableStateOf(false) }
    Box(modifier) {
        ConnectedButton(
            text = stringResource(R.string.route_end),
            icon = Icons.Rounded.Stop,
            onClick = { showEndMenu = true },
            position = ConnectedPosition.Middle,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                ),
            modifier = Modifier.fillMaxWidth(),
        )
        ActionMenu(
            expanded = showEndMenu,
            onDismiss = { showEndMenu = false },
            groups =
                listOf(
                    listOf(
                        MenuAction(
                            stringResource(R.string.route_hold_here),
                            Icons.Rounded.PinDrop,
                            onClick = onHoldPosition,
                        ),
                        MenuAction(
                            stringResource(R.string.route_replan_from_here),
                            Icons.AutoMirrored.Rounded.AltRoute,
                            onClick = onReplanRoute,
                        ),
                    ),
                    listOf(
                        MenuAction(
                            stringResource(R.string.route_stop_restore_real),
                            Icons.Rounded.StopCircle,
                            destructive = true,
                            onClick = onStopRoute,
                        )
                    ),
                ),
        )
    }
}

@Composable
fun SavedRoutesList(
    savedRoutes: List<SavedRoute>,
    onSelect: (SavedRoute) -> Unit,
    onRename: (SavedRoute, String) -> Unit,
    onDelete: (SavedRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        MapPanelSectionTitle(stringResource(R.string.route_library))
        if (savedRoutes.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Route,
                title = stringResource(R.string.no_saved_routes),
                description = stringResource(R.string.add_points_save_hint),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        } else {
            MapPanelItems {
                itemsIndexed(savedRoutes, key = { _, it -> it.id }) { index, route ->
                    MapPanelSavedItem(
                        icon = Icons.Rounded.Route,
                        name = route.name,
                        supportingText =
                            pluralStringResource(
                                R.plurals.route_nodes_count,
                                route.points.size,
                                route.points.size,
                            ),
                        index = index,
                        count = savedRoutes.size,
                        onClick = { onSelect(route) },
                        onRename = { onRename(route, it) },
                        onDelete = { onDelete(route) },
                        modifier = itemMotion(),
                    )
                }
            }
        }
    }
}

@Composable
fun WaypointList(
    points: List<LatLng>,
    palette: MapPalette,
    showWaypoints: Boolean,
    onRestartSelecting: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val entries =
        remember(points, palette, showWaypoints) {
            points.mapIndexedNotNull { index, point ->
                when {
                    index == 0 -> point to palette.start
                    index == points.lastIndex -> point to palette.end
                    showWaypoints -> point to palette.waypoint(index + 1)
                    else -> null
                }
            }
        }
    Column(modifier) {
        MapPanelSectionTitle(stringResource(R.string.waypoints)) {
            if (onRestartSelecting != null) {
                AppTextButton(stringResource(R.string.reselect), onRestartSelecting)
            }
        }
        MapPanelItems {
            itemsIndexed(entries, key = { index, _ -> index }) { index, (point, style) ->
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(index, entries.size),
                    modifier = itemMotion(),
                    leadingContent = { WaypointBadge(style) },
                    colors = mapPanelItemColors(),
                ) {
                    Text(CoordinateUtils.displayText(point.lat, point.lng))
                }
            }
        }
    }
}

@Composable
private fun WaypointBadge(style: MapMarkerStyle) {
    Surface(
        shape = CircleShape,
        color = Color(style.color),
        contentColor = Color(style.onColor),
    ) {
        Box(Modifier.sizeIn(minWidth = 32.dp, minHeight = 32.dp), Alignment.Center) {
            Text(style.label, style = MaterialTheme.typography.labelLargeEmphasized)
        }
    }
}

@Composable
internal fun addPointLabel(pointCount: Int): String =
    if (pointCount == 0) stringResource(R.string.add_start_point)
    else stringResource(R.string.add_nth_point, pointCount + 1)
