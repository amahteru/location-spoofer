package io.github.amahteru.locationspoofer.ui.screen.tabs.route

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.*
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import java.util.Locale

private data class RoutePanelStage(val stage: RoutePlanStage?, val pointCount: Int)

@Composable
fun RouteSheetHeader(
    uiState: AppState,
    stage: RoutePlanStage,
    pointCount: Int,
    waypointsKnown: Boolean,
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
        targetState = RoutePanelStage(if (uiState.isFetchingRoute) null else stage, pointCount),
        contentKey = {
            when (it.stage) {
                null -> "FETCHING"
                RoutePlanStage.IDLE -> RoutePlanStage.SELECTING
                else -> it.stage
            }
        },
        contentAlignment = Alignment.BottomCenter,
        label = "route_sheet_stage",
    ) { (panelStage, count) ->
        when (panelStage) {
            null ->
                MapSheetHeader(
                    title = stringResource(R.string.planning_route_trajectory),
                    supportingText = stringResource(R.string.route_nodes_count, count),
                    actions = {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    },
                ) {
                    SheetButton(
                        text = stringResource(R.string.cancel),
                        icon = Icons.Rounded.Close,
                        onClick = onCancelPlanning,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                    )
                }

            RoutePlanStage.IDLE,
            RoutePlanStage.SELECTING ->
                SelectingHeader(
                    pointCount = count,
                    hasSavedRoutes = uiState.savedRoutes.isNotEmpty(),
                    onAddPoint = onAddPoint,
                    onUndoPoint = onUndoPoint,
                    onFinishSelecting = onFinishSelecting,
                    onRestartSelecting = onRestartSelecting,
                )

            RoutePlanStage.READY ->
                MapSheetHeader(
                    title = stringResource(R.string.route_ready),
                    supportingText = stringResource(R.string.route_nodes_count, count),
                    actions = {
                        IconButton(onClick = onSaveRoute) {
                            Icon(
                                Icons.Rounded.StarBorder,
                                contentDescription = stringResource(R.string.bookmark),
                            )
                        }
                        IconButton(onClick = onRestartSelecting) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.reselect),
                            )
                        }
                    },
                ) {
                    SheetButton(
                        text = stringResource(R.string.start_simulation),
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onStartPlanning,
                    )
                }

            RoutePlanStage.RUNNING ->
                RunningHeader(
                    uiState = uiState,
                    pointCount = count.takeIf { waypointsKnown },
                    onPauseRoute = onPauseRoute,
                    onResumeRoute = onResumeRoute,
                    onHoldPosition = onHoldPosition,
                    onReplanRoute = onReplanRoute,
                    onStopRoute = onStopRoute,
                )
        }
    }
}

@Composable
private fun SelectingHeader(
    pointCount: Int,
    hasSavedRoutes: Boolean,
    onAddPoint: () -> Unit,
    onUndoPoint: () -> Unit,
    onFinishSelecting: () -> Unit,
    onRestartSelecting: () -> Unit,
) {
    val empty = pointCount == 0
    MapSheetHeader(
        title =
            if (empty) stringResource(R.string.no_waypoints)
            else pluralStringResource(R.plurals.selected_waypoints_count, pointCount, pointCount),
        supportingText =
            stringResource(
                when {
                    !empty -> R.string.pick_next_point_hint
                    hasSavedRoutes -> R.string.pick_start_or_favorite_hint
                    else -> R.string.pick_start_hint
                }
            ),
        actions = {
            if (!empty) {
                IconButton(onClick = onUndoPoint) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.undo),
                    )
                }
                IconButton(onClick = onRestartSelecting) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.reselect),
                    )
                }
            }
        },
    ) {
        SheetButton(
            text =
                if (empty) stringResource(R.string.add_start_point)
                else stringResource(R.string.add_nth_point, pointCount + 1),
            icon = Icons.Rounded.AddLocation,
            onClick = onAddPoint,
        )
        FilledTonalIconButton(
            onClick = onFinishSelecting,
            enabled = pointCount >= 2,
            modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
        ) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = stringResource(R.string.finish_selecting),
                modifier = Modifier.size(IconButtonDefaults.mediumIconSize),
            )
        }
    }
}

@Composable
private fun RunningHeader(
    uiState: AppState,
    pointCount: Int?,
    onPauseRoute: () -> Unit,
    onResumeRoute: () -> Unit,
    onHoldPosition: () -> Unit,
    onReplanRoute: () -> Unit,
    onStopRoute: () -> Unit,
) {
    val paused = uiState.isRoutePaused
    val isManual = uiState.routeRunMode == RouteRunMode.MANUAL
    val speedMs =
        if (uiState.routeSimMode == SimMode.CUSTOM) uiState.customSpeedMs
        else uiState.routeSimMode.speedMs
    val details =
        listOfNotNull(
            if (isManual) null
            else
                stringResource(
                    R.string.route_speed_format,
                    String.format(Locale.US, "%.1f", speedMs),
                ),
            pointCount?.let { stringResource(R.string.route_nodes_count, it) },
        )
    MapSheetHeader(
        title =
            stringResource(
                when {
                    isManual -> R.string.joystick_controlling_active
                    paused -> R.string.route_paused
                    else -> R.string.route_cruising
                }
            ),
        supportingText = details.joinToString(" · ").ifEmpty { null },
    ) {
        SheetButton(
            text = stringResource(if (paused) R.string.route_resume else R.string.route_pause),
            icon = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
            onClick = if (paused) onResumeRoute else onPauseRoute,
            colors = ButtonDefaults.filledTonalButtonColors(),
        )
        EndRouteButton(
            onHoldPosition = onHoldPosition,
            onReplanRoute = onReplanRoute,
            onStopRoute = onStopRoute,
            modifier = Modifier.weight(1f),
        )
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
        Row {
            SheetButton(
                text = stringResource(R.string.route_end),
                icon = Icons.Rounded.Stop,
                onClick = { showEndMenu = true },
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
            )
        }
        DropdownMenu(
            expanded = showEndMenu,
            onDismissRequest = { showEndMenu = false },
            shape = AppDefaults.menuShape,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.route_hold_here)) },
                leadingIcon = { Icon(Icons.Rounded.PinDrop, contentDescription = null) },
                onClick = {
                    showEndMenu = false
                    onHoldPosition()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.route_replan_from_here)) },
                leadingIcon = {
                    Icon(Icons.AutoMirrored.Rounded.AltRoute, contentDescription = null)
                },
                onClick = {
                    showEndMenu = false
                    onReplanRoute()
                },
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            DropdownMenuItem(
                text = { Text(stringResource(R.string.route_stop_restore_real)) },
                leadingIcon = { Icon(Icons.Rounded.StopCircle, contentDescription = null) },
                colors =
                    MenuDefaults.itemColors(
                        textColor = MaterialTheme.colorScheme.error,
                        leadingIconColor = MaterialTheme.colorScheme.error,
                    ),
                onClick = {
                    showEndMenu = false
                    onStopRoute()
                },
            )
        }
    }
}

@Composable
private fun RowScope.SheetButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
) {
    val size = ButtonDefaults.MediumContainerHeight
    Button(
        onClick = onClick,
        colors = colors,
        contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = true),
        modifier = Modifier.weight(1f).heightIn(size),
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.iconSizeFor(size)),
        )
        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size)))
        Text(text, style = ButtonDefaults.textStyleFor(size), maxLines = 1)
    }
}

@Composable
fun SavedRoutesList(
    savedRoutes: List<SavedRoute>,
    onSelect: (SavedRoute) -> Unit,
    onRename: (SavedRoute) -> Unit,
    onDelete: (SavedRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        MapSheetSectionTitle(stringResource(R.string.route_library))
        if (savedRoutes.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Route,
                title = stringResource(R.string.no_saved_routes),
                description = stringResource(R.string.add_points_save_hint),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        } else {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(savedRoutes, key = { it.id }) { route ->
                    ListItem(
                        onClick = { onSelect(route) },
                        modifier = Modifier.animateItem(),
                        leadingContent = { Icon(Icons.Rounded.Route, contentDescription = null) },
                        supportingContent = {
                            Text(stringResource(R.string.route_nodes_count, route.points.size))
                        },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { onRename(route) }) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.rename),
                                    )
                                }
                                IconButton(onClick = { onDelete(route) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.delete),
                                    )
                                }
                            }
                        },
                        colors = AppDefaults.listItemColors(),
                    ) {
                        Text(route.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun WaypointList(
    points: List<RoutePoint>,
    palette: MapPalette,
    showWaypoints: Boolean,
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
        MapSheetSectionTitle(stringResource(R.string.waypoints))
        LazyColumn(Modifier.fillMaxWidth()) {
            items(entries) { (point, style) ->
                ListItem(
                    leadingContent = { WaypointBadge(style) },
                    colors = AppDefaults.listItemColors(),
                ) {
                    Text(String.format(Locale.US, "%.5f, %.5f", point.lng, point.lat))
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
        Box(Modifier.sizeIn(minWidth = 24.dp, minHeight = 24.dp), Alignment.Center) {
            Text(style.label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
