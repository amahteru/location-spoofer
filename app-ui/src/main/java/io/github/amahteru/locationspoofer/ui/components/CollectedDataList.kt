package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.amahteru.locationspoofer.data.db.CompleteCollectionRoute
import io.github.amahteru.locationspoofer.data.db.CompleteLocation
import io.github.amahteru.locationspoofer.data.db.coordinateText
import io.github.amahteru.locationspoofer.data.db.displayName
import io.github.amahteru.locationspoofer.data.model.EnvironmentResolver
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.ui.theme.itemMotion
import io.github.amahteru.locationspoofer.utils.formatDateTime

fun LazyListScope.collectedDataItems(
    routes: List<CompleteCollectionRoute>,
    locations: List<CompleteLocation>,
    onRouteClick: (CompleteCollectionRoute) -> Unit,
    onLocationClick: (CompleteLocation) -> Unit,
    routeTrailing: @Composable (CompleteCollectionRoute) -> Unit,
    locationTrailing: @Composable (CompleteLocation) -> Unit,
) {
    val count = routes.size + locations.size
    itemsIndexed(routes, key = { _, route -> "collection-route-${route.route.id}" }) { index, route
        ->
        val summary =
            pluralStringResource(
                R.plurals.collection_route_summary,
                route.samples.size,
                route.samples.size,
                route.route.halfWidthM.toInt(),
            )
        CollectedDataItem(
            icon = Icons.Rounded.Route,
            title = route.route.name.ifBlank { stringResource(R.string.collection_route_unnamed) },
            subtitle = route.route.remark.takeIf { it.isNotBlank() },
            detail = "$summary\n${LocalContext.current.formatDateTime(route.route.timestamp)}",
            records = route.samples,
            shapes = ListItemDefaults.segmentedShapes(index, count),
            onClick = { onRouteClick(route) },
            trailing = { routeTrailing(route) },
            modifier = itemMotion(),
        )
    }
    itemsIndexed(locations, key = { _, item -> item.location.id }) { index, item ->
        val placeName = item.location.placeName
        val remark = item.location.remark
        CollectedDataItem(
            icon = Icons.Rounded.Place,
            title = item.location.displayName(stringResource(R.string.coord_record_title)),
            subtitle = remark.takeIf { placeName.isNotBlank() && it.isNotBlank() },
            detail =
                "${item.location.coordinateText}\n${LocalContext.current.formatDateTime(item.location.timestamp)}",
            records = listOf(item),
            shapes = ListItemDefaults.segmentedShapes(routes.size + index, count),
            onClick = { onLocationClick(item) },
            trailing = { locationTrailing(item) },
            modifier = itemMotion(),
        )
    }
}

@Composable
private fun CollectedDataItem(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    detail: String,
    records: List<CompleteLocation>,
    shapes: ListItemShapes,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier,
) {
    val counts = remember(records) { EnvironmentResolver.signalCounts(records) }
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier,
        leadingContent = { ShapeBadge(icon) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                if (subtitle != null) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail)
                Row(
                    modifier = Modifier.padding(top = AppSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                ) {
                    StatusLabel(
                        text = "${counts.wifi}",
                        icon = Icons.Rounded.Wifi,
                        iconDescription = stringResource(R.string.mock_wifi_data),
                        tone = LabelTone.Primary,
                    )
                    StatusLabel(
                        text = "${counts.cell}",
                        icon = Icons.Rounded.CellTower,
                        iconDescription = stringResource(R.string.mock_cell_data),
                        tone = LabelTone.Secondary,
                    )
                    StatusLabel(
                        text = "${counts.bluetooth}",
                        icon = Icons.Rounded.Bluetooth,
                        iconDescription = stringResource(R.string.mock_bluetooth_data),
                        tone = LabelTone.Tertiary,
                    )
                }
            }
        },
        trailingContent = trailing,
        colors = AppDefaults.listItemColors(),
    ) {
        Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
