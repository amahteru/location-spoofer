package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.CollectionIssue
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppMapController
import io.github.amahteru.locationspoofer.ui.theme.AppElevation
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.viewmodel.*

@Composable
fun CollectionRouteControls(
    viewModel: MainViewModel,
    state: AppState,
    map: AppMapController?,
    modifier: Modifier = Modifier
) {
    val motionScheme = MaterialTheme.motionScheme
    val busy = state.isContinuousScanning || state.isStoppingCollection
    val size = ButtonDefaults.MediumContainerHeight
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = AppElevation.floating
    ) {
        Column(Modifier.padding(AppSpacing.lg), verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            if (!busy) {
                val modes = listOf(false to R.string.collection_point_mode, true to R.string.collection_route_mode)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, (route, label) ->
                        SegmentedButton(
                            selected = state.isRouteCollection == route,
                            onClick = { viewModel.setRouteCollection(route) },
                            shape = SegmentedButtonDefaults.itemShape(index, modes.size)
                        ) {
                            Text(stringResource(label), maxLines = 1)
                        }
                    }
                }
            }
            if (state.isRouteCollection) {
                Text(
                    stringResource(if (state.isDrawingCollectionRoute) R.string.collection_route_draw_hint else R.string.collection_route_collect_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.isDrawingCollectionRoute) {
                    Text(stringResource(R.string.selected_waypoints_count, state.collectionRoutePoints.size), style = MaterialTheme.typography.bodySmall)
                    val iconButtonShapes = IconButtonDefaults.shapes(
                        shape = IconButtonDefaults.mediumRoundShape,
                        pressedShape = IconButtonDefaults.mediumPressedShape
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedIconButton(
                            enabled = state.collectionRoutePoints.isNotEmpty(),
                            onClick = viewModel::undoCollectionRoutePoint,
                            shapes = iconButtonShapes,
                            modifier = Modifier.size(IconButtonDefaults.mediumContainerSize())
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = stringResource(R.string.undo),
                                modifier = Modifier.size(IconButtonDefaults.mediumIconSize)
                            )
                        }
                        Button(
                            onClick = {
                                val lat = map?.cameraTargetLat ?: state.latitudeInput.toDoubleOrNull()
                                val lng = map?.cameraTargetLng ?: state.longitudeInput.toDoubleOrNull()
                                if (lat != null && lng != null) viewModel.addCollectionRoutePoint(lat, lng)
                            },
                            shapes = ButtonDefaults.shapesFor(size),
                            contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = true),
                            modifier = Modifier.weight(1f).heightIn(size)
                        ) {
                            Icon(Icons.Rounded.AddLocation, contentDescription = null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(size)))
                            Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size)))
                            Text(stringResource(R.string.collection_route_add_point), style = ButtonDefaults.textStyleFor(size), maxLines = 1)
                        }
                        FilledTonalIconButton(
                            enabled = state.collectionRoutePoints.size >= 2,
                            onClick = viewModel::finishCollectionRouteDrawing,
                            shapes = iconButtonShapes,
                            modifier = Modifier.size(IconButtonDefaults.mediumContainerSize())
                        ) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = stringResource(R.string.collection_route_done),
                                modifier = Modifier.size(IconButtonDefaults.mediumIconSize)
                            )
                        }
                    }
                } else if (!busy) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.selected_waypoints_count, state.collectionRoutePoints.size), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = viewModel::drawCollectionRoute, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(R.string.collection_route_edit_drawing))
                        }
                    }
                }
            }
            state.collectionIssue?.let { issue ->
                Text(
                    stringResource(if (issue == CollectionIssue.NO_LOCATION) R.string.collection_waiting_location else R.string.collection_off_route),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (!state.isRouteCollection || !state.isDrawingCollectionRoute) {
                val scanning = state.isContinuousScanning
                val containerColor by animateColorAsState(
                    if (scanning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary,
                    animationSpec = motionScheme.defaultEffectsSpec()
                )
                val contentColor by animateColorAsState(
                    if (scanning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary,
                    animationSpec = motionScheme.defaultEffectsSpec()
                )
                Button(
                    enabled = !state.isStoppingCollection,
                    onClick = viewModel::toggleContinuousScanning,
                    shapes = ButtonDefaults.shapesFor(size),
                    contentPadding = ButtonDefaults.contentPaddingFor(size, hasStartIcon = true),
                    colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = contentColor),
                    modifier = Modifier.fillMaxWidth().heightIn(size)
                ) {
                    when {
                        state.isStoppingCollection -> CircularProgressIndicator(
                            modifier = Modifier.size(ButtonDefaults.iconSizeFor(size)),
                            color = LocalContentColor.current,
                            strokeWidth = 2.dp
                        )
                        scanning -> Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(size)))
                        else -> Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(ButtonDefaults.iconSizeFor(size)))
                    }
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size)))
                    Text(
                        text = stringResource(
                            when {
                                state.isStoppingCollection -> R.string.collection_stopping
                                scanning -> R.string.stop_collection
                                state.isRouteCollection -> R.string.collection_route_start
                                else -> R.string.start_collection
                            }
                        ),
                        style = ButtonDefaults.textStyleFor(size)
                    )
                }
            }
        }
    }
}
