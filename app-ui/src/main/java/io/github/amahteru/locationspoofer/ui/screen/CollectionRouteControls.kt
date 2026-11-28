package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.CollectionIssue
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppMapController
import io.github.amahteru.locationspoofer.viewmodel.*
import io.github.amahteru.locationspoofer.ui.theme.AppElevation
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun CollectionRouteControls(viewModel: MainViewModel, state: AppState, map: AppMapController?, modifier: Modifier = Modifier) {
    val busy = state.isContinuousScanning || state.isStoppingCollection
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
                Text(stringResource(if (state.isDrawingCollectionRoute) R.string.collection_route_draw_hint else R.string.collection_route_collect_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.isDrawingCollectionRoute) {
                    Text(stringResource(R.string.selected_waypoints_count, state.collectionRoutePoints.size), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = state.collectionRoutePoints.isNotEmpty(), onClick = viewModel::undoCollectionRoutePoint) {
                            Text(stringResource(R.string.undo))
                        }
                        Button(modifier = Modifier.weight(1f).height(AppSpacing.actionButtonHeight), onClick = {
                            val lat = map?.cameraTargetLat ?: state.latitudeInput.toDoubleOrNull()
                            val lng = map?.cameraTargetLng ?: state.longitudeInput.toDoubleOrNull()
                            if (lat != null && lng != null) viewModel.addCollectionRoutePoint(lat, lng)
                        }) { Text(stringResource(R.string.collection_route_add_point)) }
                        TextButton(enabled = state.collectionRoutePoints.size >= 2, onClick = viewModel::finishCollectionRouteDrawing) {
                            Text(stringResource(R.string.collection_route_done))
                        }
                    }
                } else if (!busy) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.selected_waypoints_count, state.collectionRoutePoints.size), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = viewModel::drawCollectionRoute) {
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
                Button(
                    enabled = !state.isStoppingCollection,
                    onClick = viewModel::toggleContinuousScanning,
                    modifier = Modifier.fillMaxWidth().height(AppSpacing.actionButtonHeight),
                    colors = if (state.isContinuousScanning) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    } else ButtonDefaults.buttonColors()
                ) {
                    Text(stringResource(when {
                        state.isStoppingCollection -> R.string.collection_stopping
                        state.isContinuousScanning -> R.string.stop_collection
                        state.isRouteCollection -> R.string.collection_route_start
                        else -> R.string.start_collection
                    }))
                }
            }
        }
    }
}
