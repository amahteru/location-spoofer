package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.db.CompleteCollectionRoute
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.model.SavedLocation
import io.github.amahteru.locationspoofer.data.model.SavedRoute
import io.github.amahteru.locationspoofer.data.model.isAt
import io.github.amahteru.locationspoofer.data.model.routePoints
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LocalEnvironmentDataSheet(
    dataList: List<CompleteLocation>,
    isLoading: Boolean,
    savedLocations: List<SavedLocation>,
    onSelectPoint: (item: CompleteLocation) -> Unit,
    onFavorite: (item: CompleteLocation) -> Unit,
    onImportClick: () -> Unit,
    onDismiss: () -> Unit,
    collectionRoutes: List<CompleteCollectionRoute> = emptyList(),
    onSelectRoute: (CompleteCollectionRoute) -> Unit = {},
    savedRoutes: List<SavedRoute> = emptyList(),
    onFavoriteRoute: (CompleteCollectionRoute) -> Unit = {}
) {
    val motionScheme = MaterialTheme.motionScheme
    val searchState = rememberTextFieldState()
    val searchQuery = searchState.text.toString()

    val favoritedRoutes = remember(savedRoutes) { savedRoutes.mapTo(HashSet()) { it.points } }

    val filteredList = remember(dataList, searchQuery) {
        if (searchQuery.isBlank()) {
            dataList
        } else {
            val query = searchQuery.trim().lowercase()
            dataList.filter { item ->
                item.location.remark.lowercase().contains(query) ||
                        item.location.placeName.lowercase().contains(query) ||
                        item.location.lat.toString().contains(query) ||
                        item.location.lng.toString().contains(query) ||
                        "${item.location.lng},${item.location.lat}".contains(query)
            }
        }
    }

    val filteredRoutes = remember(collectionRoutes, searchQuery) {
        val query = searchQuery.trim()
        collectionRoutes.filter { query.isBlank() || it.route.name.contains(query, true) || it.route.remark.contains(query, true) }
    }

    AppBottomSheet(
        title = stringResource(R.string.local_collected_datasource),
        onDismiss = onDismiss,
        skipPartiallyExpanded = true,
        actions = {
            if (dataList.isNotEmpty() || collectionRoutes.isNotEmpty()) {
                IconButton(onClick = onImportClick, shapes = IconButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = stringResource(R.string.import_external_data_json))
                }
            }
        }
    ) {
        if (dataList.isNotEmpty() || collectionRoutes.isNotEmpty()) {
            AppSearchField(
                state = searchState,
                placeholder = stringResource(R.string.search_remark_coord_hint),
                modifier = Modifier.padding(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.md)
            )
        }

    val listState = when {
        isLoading -> 0
        dataList.isEmpty() && collectionRoutes.isEmpty() -> 1
        filteredList.isEmpty() && filteredRoutes.isEmpty() -> 2
        else -> 3
    }
    AnimatedContent(
        targetState = listState,
        transitionSpec = { fadeIn(motionScheme.defaultEffectsSpec()) togetherWith fadeOut(motionScheme.fastEffectsSpec()) },
        modifier = Modifier.weight(1f, fill = false),
        label = "local_data_list_state"
    ) { state ->
        when (state) {
            0 -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LoadingIndicator()
                }
            }
            1 -> {
                EmptyState(
                    icon = Icons.Rounded.FolderOff,
                    title = stringResource(R.string.no_local_env_data),
                    description = stringResource(R.string.scan_or_import_hint),
                    action = {
                        FilledTonalButton(
                            onClick = onImportClick,
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text(stringResource(R.string.import_external_data_json))
                        }
                    }
                )
            }
            2 -> {
                EmptyState(
                    icon = Icons.Rounded.SearchOff,
                    title = stringResource(R.string.no_matching_collected_points)
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    items(filteredRoutes, key = { "collection-route-${it.route.id}" }) { route ->
                        Box(Modifier.animateItem(fadeInSpec = motionScheme.defaultEffectsSpec(), placementSpec = motionScheme.defaultSpatialSpec(), fadeOutSpec = motionScheme.fastEffectsSpec())) {
                            CollectedRouteCard(route, onClick = { onSelectRoute(route) }) {
                                FavoriteToggle(route.route.routePoints() in favoritedRoutes) { onFavoriteRoute(route) }
                            }
                        }
                    }
                    items(filteredList, key = { it.location.id }) { item ->
                        Box(Modifier.animateItem(fadeInSpec = motionScheme.defaultEffectsSpec(), placementSpec = motionScheme.defaultSpatialSpec(), fadeOutSpec = motionScheme.fastEffectsSpec())) {
                            CollectedLocationCard(
                                item,
                                onClick = {
                                    onSelectPoint(item)
                                    onDismiss()
                                }
                            ) {
                                FavoriteToggle(savedLocations.any { it.isAt(item.location.lat, item.location.lng) }) { onFavorite(item) }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun FavoriteToggle(favorited: Boolean, onToggle: () -> Unit) {
    IconToggleButton(checked = favorited, onCheckedChange = { onToggle() }, shapes = IconButtonDefaults.toggleableShapes()) {
        Icon(
            imageVector = if (favorited) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            contentDescription = stringResource(
                if (favorited) R.string.remove_from_favorites else R.string.add_to_favorites
            )
        )
    }
}
