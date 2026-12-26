package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.CollectionIssue
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppMapController
import io.github.amahteru.locationspoofer.ui.components.ChoiceLabel
import io.github.amahteru.locationspoofer.ui.components.ChoiceRow
import io.github.amahteru.locationspoofer.ui.components.ConnectedActions
import io.github.amahteru.locationspoofer.ui.components.ConnectedButton
import io.github.amahteru.locationspoofer.ui.components.ConnectedIconButton
import io.github.amahteru.locationspoofer.ui.components.ConnectedPosition
import io.github.amahteru.locationspoofer.ui.screen.tabs.route.addPointLabel
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.ui.theme.ExpandVisibility
import io.github.amahteru.locationspoofer.ui.theme.ExpandWidth
import io.github.amahteru.locationspoofer.viewmodel.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionRouteControls(
    viewModel: MainViewModel,
    state: AppState,
    map: AppMapController?,
    modifier: Modifier = Modifier,
) {
    val busy = state.isContinuousScanning || state.isStoppingCollection
    val colors = MaterialTheme.colorScheme
    ElevatedCard(
        colors = AppDefaults.mapOverlayColors(),
        shape = MaterialTheme.shapes.extraLarge,
        modifier =
            modifier
                .padding(horizontal = AppSpacing.lg)
                .widthIn(max = BottomSheetDefaults.SheetMaxWidth)
                .fillMaxWidth(),
    ) {
        Column(Modifier.padding(AppSpacing.lg)) {
            ExpandVisibility(visible = !busy) {
                val modes =
                    listOf(
                        false to R.string.collection_point_mode,
                        true to R.string.collection_route_mode,
                    )
                ChoiceRow(
                    options = modes,
                    selected = { (route, _) -> state.isRouteCollection == route },
                    onSelect = { (route, _) -> viewModel.setRouteCollection(route) },
                    modifier = Modifier.padding(bottom = AppSpacing.md),
                ) { (_, label) ->
                    ChoiceLabel(stringResource(label))
                }
            }

            var lastIssue by remember { mutableStateOf(state.collectionIssue) }
            if (state.collectionIssue != null) lastIssue = state.collectionIssue
            ExpandVisibility(visible = state.collectionIssue != null) {
                lastIssue?.let { issue ->
                    Text(
                        stringResource(
                            if (issue == CollectionIssue.NO_LOCATION)
                                R.string.collection_waiting_location
                            else R.string.collection_off_route
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = AppSpacing.sm),
                    )
                }
            }

            AnimatedContent(
                targetState = state.isRouteCollection && state.isDrawingCollectionRoute,
                transitionSpec = AppMotion.crossfade(),
            ) { isDrawing ->
                ConnectedActions {
                    if (isDrawing) {
                        ConnectedIconButton(
                            icon = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = stringResource(R.string.undo),
                            onClick = viewModel::undoCollectionRoutePoint,
                            position = ConnectedPosition.First,
                            enabled = state.collectionRoutePoints.isNotEmpty(),
                        )
                        ConnectedButton(
                            text = addPointLabel(state.collectionRoutePoints.size),
                            icon = Icons.Rounded.AddLocation,
                            onClick = {
                                val lat =
                                    map?.cameraTargetLat ?: state.latitudeInput.toDoubleOrNull()
                                val lng =
                                    map?.cameraTargetLng ?: state.longitudeInput.toDoubleOrNull()
                                if (lat != null && lng != null)
                                    viewModel.addCollectionRoutePoint(lat, lng)
                            },
                            position = ConnectedPosition.Middle,
                            modifier = Modifier.weight(1f),
                        )
                        ConnectedIconButton(
                            icon = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.finish_selecting),
                            onClick = viewModel::finishCollectionRouteDrawing,
                            position = ConnectedPosition.Last,
                            enabled = state.collectionRoutePoints.size >= 2,
                        )
                    } else {
                        val scanning = state.isContinuousScanning
                        val editable = state.isRouteCollection && !busy
                        ExpandWidth(visible = editable) {
                            ConnectedIconButton(
                                icon = Icons.Rounded.Edit,
                                contentDescription =
                                    stringResource(R.string.collection_route_edit_drawing),
                                onClick = viewModel::drawCollectionRoute,
                                position = ConnectedPosition.First,
                            )
                        }
                        ConnectedButton(
                            text =
                                stringResource(
                                    when {
                                        state.isStoppingCollection -> R.string.collection_stopping
                                        scanning -> R.string.stop_collection
                                        state.isRouteCollection -> R.string.collection_route_start
                                        else -> R.string.start_collection
                                    }
                                ),
                            icon = if (scanning) Icons.Rounded.Stop else Icons.Rounded.Radar,
                            onClick = viewModel::toggleContinuousScanning,
                            position =
                                if (editable) ConnectedPosition.Last else ConnectedPosition.Only,
                            enabled = !state.isStoppingCollection,
                            loading = state.isStoppingCollection,
                            colors =
                                if (scanning)
                                    ButtonDefaults.buttonColors(
                                        containerColor = colors.tertiary,
                                        contentColor = colors.onTertiary,
                                    )
                                else ButtonDefaults.buttonColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
