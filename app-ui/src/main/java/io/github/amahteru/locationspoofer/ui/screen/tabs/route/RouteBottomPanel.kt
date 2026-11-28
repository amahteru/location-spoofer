package io.github.amahteru.locationspoofer.ui.screen.tabs.route

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.*
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppElevation
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import java.util.*

@Composable
fun RouteBottomPanel(
    stage: RoutePlanStage,
    routePoints: List<RoutePoint>,
    uiState: AppState,
    onConfirmPoint: () -> Unit,
    onFinishSelecting: () -> Unit,
    onRestartSelecting: () -> Unit,
    onSaveRoute: () -> Unit,
    onStartPlanning: () -> Unit,
    onCancelPlanning: () -> Unit,
    onStopRoute: () -> Unit,
    onPauseRoute: () -> Unit,
    onResumeRoute: () -> Unit,
    onHoldPosition: () -> Unit,
    onReplanRoute: () -> Unit,
    modifier: Modifier = Modifier,
    searchBar: @Composable (Modifier) -> Unit
) {
    val motionScheme = MaterialTheme.motionScheme
    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = stage == RoutePlanStage.IDLE || stage == RoutePlanStage.SELECTING,
            enter = fadeIn(motionScheme.defaultEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec()),
            exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec())
        ) {
            searchBar(Modifier.fillMaxWidth().padding(bottom = AppSpacing.md))
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = AppElevation.floating
        ) {
            AnimatedContent(
                targetState = if (uiState.isFetchingRoute) null else stage,
                modifier = Modifier.padding(AppSpacing.lg),
                contentKey = {
                    when (it) {
                        null -> "FETCHING"
                        RoutePlanStage.IDLE -> RoutePlanStage.SELECTING
                        else -> it
                    }
                },
                contentAlignment = Alignment.BottomCenter,
                transitionSpec = {
                    fadeIn(motionScheme.defaultEffectsSpec()) togetherWith fadeOut(motionScheme.fastEffectsSpec()) using SizeTransform { _, _ -> motionScheme.defaultSpatialSpec() }
                },
                label = "route_panel_stage"
            ) { panelStage ->
                when (panelStage) {
                    null -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = stringResource(R.string.planning_route_trajectory),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onCancelPlanning, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(R.string.cancel))
                            }
                        }
                    }

                    RoutePlanStage.IDLE, RoutePlanStage.SELECTING -> {
                        val size = ButtonDefaults.MediumContainerHeight
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onConfirmPoint,
                                shapes = ButtonDefaults.shapesFor(size),
                                contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = true),
                                modifier = Modifier
                                    .weight(1.15f)
                                    .heightIn(size)
                            ) {
                                Icon(
                                    Icons.Rounded.AddLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(ButtonDefaults.iconSizeFor(size))
                                )
                                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size)))
                                Text(
                                    text = if (routePoints.isEmpty()) stringResource(R.string.add_start_point) else stringResource(R.string.add_nth_point, routePoints.size + 1),
                                    style = ButtonDefaults.textStyleFor(size),
                                    maxLines = 1
                                )
                            }

                            FilledTonalButton(
                                onClick = onFinishSelecting,
                                enabled = routePoints.size >= 2,
                                shapes = ButtonDefaults.shapesFor(size),
                                contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = true),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(size)
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(ButtonDefaults.iconSizeFor(size))
                                )
                                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size)))
                                Text(
                                    text = stringResource(R.string.finish_selecting),
                                    style = ButtonDefaults.textStyleFor(size),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    RoutePlanStage.READY -> {
                        val size = ButtonDefaults.MediumContainerHeight
                        val iconButtonShapes = IconButtonDefaults.shapes(
                            shape = IconButtonDefaults.mediumRoundShape,
                            pressedShape = IconButtonDefaults.mediumPressedShape
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedIconButton(
                                onClick = onRestartSelecting,
                                shapes = iconButtonShapes,
                                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize())
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.reselect),
                                    modifier = Modifier.size(IconButtonDefaults.mediumIconSize)
                                )
                            }

                            OutlinedIconButton(
                                onClick = onSaveRoute,
                                shapes = iconButtonShapes,
                                modifier = Modifier.size(IconButtonDefaults.mediumContainerSize())
                            ) {
                                Icon(
                                    Icons.Rounded.StarBorder,
                                    contentDescription = stringResource(R.string.bookmark),
                                    modifier = Modifier.size(IconButtonDefaults.mediumIconSize)
                                )
                            }

                            Button(
                                onClick = onStartPlanning,
                                shapes = ButtonDefaults.shapesFor(size),
                                contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = true),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(size)
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(ButtonDefaults.iconSizeFor(size))
                                )
                                Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size)))
                                Text(
                                    text = stringResource(R.string.start_simulation),
                                    style = ButtonDefaults.textStyleFor(size),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    RoutePlanStage.RUNNING -> {
                        RouteRunningControls(
                            uiState = uiState,
                            onPauseRoute = onPauseRoute,
                            onResumeRoute = onResumeRoute,
                            onHoldPosition = onHoldPosition,
                            onReplanRoute = onReplanRoute,
                            onStopRoute = onStopRoute
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteRunningControls(
    uiState: AppState,
    onPauseRoute: () -> Unit,
    onResumeRoute: () -> Unit,
    onHoldPosition: () -> Unit,
    onReplanRoute: () -> Unit,
    onStopRoute: () -> Unit
) {
    var showEndMenu by remember { mutableStateOf(false) }
    val paused = uiState.isRoutePaused
    val isManual = uiState.routeRunMode == RouteRunMode.MANUAL
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                if (paused && !isManual) Icons.Rounded.PersonPinCircle else Icons.Rounded.Navigation,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(AppSpacing.lg))
            Column {
                Text(
                    text = stringResource(
                        when {
                            isManual -> R.string.joystick_controlling_active
                            paused -> R.string.route_paused
                            else -> R.string.route_cruising
                        }
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!isManual) {
                    val speedMs = if (uiState.routeSimMode == SimMode.CUSTOM) uiState.customSpeedMs else uiState.routeSimMode.speedMs
                    Text(
                        text = stringResource(R.string.route_speed_format, String.format(Locale.US, "%.1f", speedMs)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        FilledTonalIconButton(
            onClick = if (paused) onResumeRoute else onPauseRoute,
            shapes = IconButtonDefaults.shapes()
        ) {
            Icon(
                if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = stringResource(if (paused) R.string.route_resume else R.string.route_pause)
            )
        }

        Box {
            OutlinedButton(
                onClick = { showEndMenu = true },
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(R.string.route_end))
            }
            DropdownMenu(
                expanded = showEndMenu,
                onDismissRequest = { showEndMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.route_hold_here)) },
                    leadingIcon = { Icon(Icons.Rounded.PinDrop, contentDescription = null) },
                    onClick = {
                        showEndMenu = false
                        onHoldPosition()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.route_replan_from_here)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.AltRoute, contentDescription = null) },
                    onClick = {
                        showEndMenu = false
                        onReplanRoute()
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = AppSpacing.xs))
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.route_stop_restore_real)) },
                    leadingIcon = { Icon(Icons.Rounded.StopCircle, contentDescription = null) },
                    colors = MenuDefaults.itemColors(
                        textColor = MaterialTheme.colorScheme.error,
                        leadingIconColor = MaterialTheme.colorScheme.error
                    ),
                    onClick = {
                        showEndMenu = false
                        onStopRoute()
                    }
                )
            }
        }
    }
}
