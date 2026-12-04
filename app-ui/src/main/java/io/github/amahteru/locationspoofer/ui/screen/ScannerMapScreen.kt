package io.github.amahteru.locationspoofer.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.fetchCurrentLocation
import io.github.amahteru.locationspoofer.viewmodel.setMapEngine
import io.github.amahteru.locationspoofer.viewmodel.setMapType

@Composable
fun ScannerMapScreen(
    viewModel: MainViewModel,
    uiState: AppState,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    var mapController by remember { mutableStateOf<AppMapController?>(null) }
    var showMapTypeDialog by remember { mutableStateOf(false) }
    val environmentLocations by viewModel.environmentLocations.collectAsStateWithLifecycle()
    val collectionRoutes by viewModel.collectionRoutes.collectAsStateWithLifecycle()
    val locations =
        remember(environmentLocations) {
            environmentLocations.map { it.location }.filter { it.collectionRouteId == null }
        }

    LaunchedEffect(Unit) {
        viewModel.fetchCurrentLocation(context) { lat, lng ->
            mapController?.focusOn(lat, lng)
        }
    }

    LaunchedEffect(mapController, uiState.mapType) {
        mapController?.setMapType(uiState.mapType)
    }

    val palette = rememberMapPalette()
    val routeLayer = remember { MapRouteLayer() }
    var baseLayerVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(mapController, locations, collectionRoutes, palette) {
        val controller = mapController ?: return@LaunchedEffect
        val currentLat = uiState.latitudeInput.toDoubleOrNull() ?: 39.9042
        val currentLng = uiState.longitudeInput.toDoubleOrNull() ?: 116.4074
        controller.clear()
        routeLayer.reset()
        MapCoverageHelper.drawCoverage(controller, locations, palette, currentLat, currentLng)
        collectionRoutes.take(10).forEach {
            CollectionRouteMapHelper.draw(controller, it.route, palette)
        }
        baseLayerVersion++
    }

    LaunchedEffect(uiState.collectionRoutePoints, baseLayerVersion) {
        val controller = mapController ?: return@LaunchedEffect
        routeLayer.update(controller, uiState.collectionRoutePoints, palette)
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        AppMapView(
            mapEngine = uiState.mapEngine,
            modifier = Modifier.fillMaxSize(),
            initialCamera =
                MapCamera(
                    uiState.latitudeInput.toDoubleOrNull() ?: 39.9042,
                    uiState.longitudeInput.toDoubleOrNull() ?: 116.4074,
                    16.5f,
                ),
            onMapReady = { controller ->
                mapController = controller
                controller.disableUiControls()
            },
        )

        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            HorizontalFloatingToolbar(
                expanded = true,
                colors = AppDefaults.mapToolbarColors(),
                contentPadding = AppDefaults.MapToolbarPadding,
                modifier = Modifier.height(AppDefaults.MapControlSize),
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                    )
                }
            }

            Column(
                modifier = Modifier.width(IntrinsicSize.Max),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    colors = AppDefaults.mapToolbarColors(),
                    contentPadding = AppDefaults.MapToolbarPadding,
                    modifier = Modifier.fillMaxWidth().height(AppDefaults.MapControlSize),
                ) {
                    Row(
                        modifier = Modifier.padding(start = AppSpacing.md, end = AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (uiState.isContinuousScanning) Icons.Rounded.Radar
                            else Icons.Rounded.PauseCircle,
                            contentDescription = null,
                            tint =
                                if (uiState.isContinuousScanning) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.sm))
                        Text(
                            text =
                                if (uiState.isStoppingCollection) {
                                    stringResource(R.string.collection_stopping)
                                } else if (uiState.isContinuousScanning) {
                                    stringResource(
                                        R.string.scanning_status_active,
                                        uiState.scannedPointCount,
                                    )
                                } else {
                                    stringResource(R.string.scanning_status_inactive)
                                },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = uiState.isContinuousScanning,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    ElevatedCard(
                        shape = MaterialTheme.shapes.large,
                        colors = AppDefaults.mapOverlayColors(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier =
                                Modifier.padding(
                                    horizontal = AppSpacing.lg,
                                    vertical = AppSpacing.md,
                                ),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            ) {
                                Icon(
                                    Icons.Rounded.Wifi,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text =
                                        stringResource(
                                            R.string.scanned_wifi_count,
                                            uiState.scannedWifiCount,
                                        ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            ) {
                                Icon(
                                    Icons.Rounded.CellTower,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text =
                                        stringResource(
                                            R.string.scanned_cell_count,
                                            uiState.scannedCellCount,
                                        ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                            ) {
                                Icon(
                                    Icons.Rounded.Bluetooth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text =
                                        stringResource(
                                            R.string.scanned_bt_count,
                                            uiState.scannedBluetoothCount,
                                        ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.align(Alignment.CenterEnd).padding(end = AppSpacing.lg)) {
            FloatingActionButton(
                onClick = { showMapTypeDialog = true },
                containerColor = AppDefaults.mapFabContainerColor,
                contentColor = AppDefaults.mapFabContentColor,
            ) {
                Icon(
                    Icons.Rounded.Layers,
                    contentDescription = stringResource(R.string.map_layers),
                )
            }
        }

        AnimatedVisibility(
            visible = uiState.isDrawingCollectionRoute,
            modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Icon(
                Icons.Rounded.MyLocation,
                contentDescription = stringResource(R.string.collection_route_center),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        }
        Column(
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = AppSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppSnackbar.Host()
            CollectionRouteControls(viewModel, uiState, mapController)
        }
    }

    if (showMapTypeDialog) {
        MapTypeSheet(
            currentMapType = uiState.mapType,
            onMapTypeChange = { viewModel.setMapType(it) },
            currentMapEngine = uiState.mapEngine,
            onMapEngineChange = { viewModel.setMapEngine(it) },
            onDismiss = { showMapTypeDialog = false },
        )
    }
}
