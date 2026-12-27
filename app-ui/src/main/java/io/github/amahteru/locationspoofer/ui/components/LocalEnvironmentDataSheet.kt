package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

private enum class LocalDataContent {
    Loading,
    Empty,
    NoMatch,
    Records,
}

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
    onFavoriteRoute: (CompleteCollectionRoute) -> Unit = {},
) {
    val searchState = rememberTextFieldState()
    val searchQuery = searchState.text.toString()

    val favoritedRoutes = remember(savedRoutes) { savedRoutes.mapTo(HashSet()) { it.points } }

    val filteredList =
        remember(dataList, searchQuery) {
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

    val filteredRoutes =
        remember(collectionRoutes, searchQuery) {
            val query = searchQuery.trim()
            collectionRoutes.filter {
                query.isBlank() ||
                    it.route.name.contains(query, true) ||
                    it.route.remark.contains(query, true)
            }
        }

    AppBottomSheet(
        title = stringResource(R.string.local_collected_datasource),
        onDismiss = onDismiss,
        skipPartiallyExpanded = true,
        actions = {
            if (dataList.isNotEmpty() || collectionRoutes.isNotEmpty()) {
                AppIconButton(
                    Icons.Rounded.FileDownload,
                    stringResource(R.string.import_data),
                    onImportClick,
                )
            }
        },
    ) { close ->
        if (dataList.isNotEmpty() || collectionRoutes.isNotEmpty()) {
            AppSearchField(
                state = searchState,
                placeholder = stringResource(R.string.search_remark_coord_hint),
                modifier =
                    Modifier.padding(
                        start = AppSpacing.lg,
                        end = AppSpacing.lg,
                        bottom = AppSpacing.md,
                    ),
            )
        }
        val content =
            when {
                isLoading -> LocalDataContent.Loading
                dataList.isEmpty() && collectionRoutes.isEmpty() -> LocalDataContent.Empty
                filteredList.isEmpty() && filteredRoutes.isEmpty() -> LocalDataContent.NoMatch
                else -> LocalDataContent.Records
            }
        AnimatedContent(
            targetState = content,
            modifier = Modifier.weight(1f, fill = false),
            transitionSpec = AppMotion.crossfade(),
        ) { shown ->
            when (shown) {
                LocalDataContent.Loading ->
                    Box(
                        modifier = Modifier.fillMaxWidth().height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }

                LocalDataContent.Empty ->
                    EmptyState(
                        icon = Icons.Rounded.Storage,
                        title = stringResource(R.string.no_data_collected),
                        description = stringResource(R.string.scan_or_import_hint),
                        action = {
                            AppButton(
                                stringResource(R.string.import_data),
                                onImportClick,
                                icon = Icons.Rounded.FileDownload,
                                colors = ButtonDefaults.filledTonalButtonColors(),
                            )
                        },
                    )

                LocalDataContent.NoMatch ->
                    EmptyState(
                        icon = Icons.Rounded.SearchOff,
                        title = stringResource(R.string.no_matching_collected_points),
                    )

                LocalDataContent.Records ->
                    LazyColumn(
                        modifier =
                            Modifier.fillMaxWidth()
                                .animateContentSize(
                                    MaterialTheme.motionScheme.defaultSpatialSpec()
                                ),
                        contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                    ) {
                        collectedDataItems(
                            routes = filteredRoutes,
                            locations = filteredList,
                            onRouteClick = { close { onSelectRoute(it) } },
                            onLocationClick = {
                                close {
                                    onSelectPoint(it)
                                    onDismiss()
                                }
                            },
                            routeTrailing = {
                                FavoriteToggle(it.route.routePoints() in favoritedRoutes) {
                                    onFavoriteRoute(it)
                                }
                            },
                            locationTrailing = { item ->
                                FavoriteToggle(
                                    savedLocations.any {
                                        it.isAt(item.location.lat, item.location.lng)
                                    }
                                ) {
                                    onFavorite(item)
                                }
                            },
                        )
                    }
            }
        }
    }
}

@Composable
private fun FavoriteToggle(favorited: Boolean, onToggle: () -> Unit) {
    IconToggleButton(
        checked = favorited,
        onCheckedChange = { onToggle() },
        shapes = IconButtonDefaults.toggleableShapes(),
    ) {
        Icon(
            imageVector = if (favorited) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            contentDescription =
                stringResource(
                    if (favorited) R.string.remove_from_favorites else R.string.bookmark
                ),
        )
    }
}
