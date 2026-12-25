package io.github.amahteru.locationspoofer.ui.screen.tabs.route

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.SavedRoute
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppBottomSheet
import io.github.amahteru.locationspoofer.ui.components.AppMapController
import io.github.amahteru.locationspoofer.ui.components.EmptyState
import io.github.amahteru.locationspoofer.ui.components.STREET_ZOOM
import io.github.amahteru.locationspoofer.ui.screen.RenameDialog
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.deleteSavedRoute
import io.github.amahteru.locationspoofer.viewmodel.loadSavedRoute
import io.github.amahteru.locationspoofer.viewmodel.renameSavedRoute

@Composable
fun SavedRoutesSheet(
    uiState: AppState,
    viewModel: MainViewModel,
    mapController: AppMapController?,
    bottomActionHeightDp: Dp,
    bottomBarHeight: Dp,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    var renaming by remember { mutableStateOf<SavedRoute?>(null) }

    AppBottomSheet(
        title = stringResource(R.string.route_library),
        onDismiss = onDismiss,
    ) {
        if (uiState.savedRoutes.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Route,
                title = stringResource(R.string.no_saved_routes),
                description = stringResource(R.string.add_points_save_hint),
            )
        } else {
            LazyColumn {
                items(uiState.savedRoutes) { route ->
                    ListItem(
                        onClick = {
                            val loaded = viewModel.loadSavedRoute(route)
                            if (loaded && route.points.size >= 2) {
                                mapController?.fitRoute(
                                    route.points,
                                    density,
                                    bottomActionHeightDp,
                                    bottomBarHeight,
                                )
                            } else {
                                route.points.firstOrNull()?.let { firstPoint ->
                                    mapController?.animateCamera(
                                        firstPoint.lat,
                                        firstPoint.lng,
                                        STREET_ZOOM,
                                    )
                                }
                            }
                            onDismiss()
                        },
                        leadingContent = { Icon(Icons.Rounded.Route, contentDescription = null) },
                        supportingContent = {
                            Text(stringResource(R.string.route_nodes_count, route.points.size))
                        },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { renaming = route }) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.rename),
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteSavedRoute(route) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.delete),
                                    )
                                }
                            }
                        },
                        colors = AppDefaults.listItemColors(),
                    ) {
                        Text(route.name)
                    }
                }
            }
        }
    }

    renaming?.let { target ->
        RenameDialog(
            initialName = target.name,
            onConfirm = { name ->
                viewModel.renameSavedRoute(target, name)
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }
}
