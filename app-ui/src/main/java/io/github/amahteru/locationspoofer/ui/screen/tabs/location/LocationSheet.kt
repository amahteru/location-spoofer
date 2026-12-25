package io.github.amahteru.locationspoofer.ui.screen.tabs.location

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.SavedLocation
import io.github.amahteru.locationspoofer.data.model.isAt
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.EmptyState
import io.github.amahteru.locationspoofer.ui.components.MapSheetHeader
import io.github.amahteru.locationspoofer.ui.components.MapSheetSectionTitle
import io.github.amahteru.locationspoofer.ui.screen.ActionButtons
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import java.util.Locale

@Composable
fun LocationSheetHeader(
    uiState: AppState,
    onCustomClick: () -> Unit,
    onSaveClick: () -> Unit,
    onRemoveSavedLocation: (SavedLocation) -> Unit,
    onClearPinnedLocation: () -> Unit,
    onStartFixedSpoofing: () -> Unit,
    onStopSpoofing: () -> Unit,
) {
    val favorite =
        remember(uiState.savedLocations, uiState.latitudeInput, uiState.longitudeInput) {
            val lat = uiState.latitudeInput.toDoubleOrNull()
            val lng = uiState.longitudeInput.toDoubleOrNull()
            if (lat == null || lng == null) null
            else uiState.savedLocations.firstOrNull { it.isAt(lat, lng) }
        }
    val longitude = uiState.longitudeInput.ifEmpty { "0.0" }
    val latitude = uiState.latitudeInput.ifEmpty { "0.0" }

    MapSheetHeader(
        title =
            stringResource(
                if (uiState.isSpoofingActive) R.string.simulating_location
                else R.string.target_coordinates
            ),
        supportingText =
            if (uiState.showCoordinateError) stringResource(R.string.invalid_coordinates)
            else "$longitude, $latitude",
        supportingColor =
            if (uiState.showCoordinateError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
        actions = {
            IconButton(onClick = onCustomClick) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.custom_coordinate_btn),
                )
            }
            IconToggleButton(
                checked = favorite != null,
                onCheckedChange = {
                    if (favorite != null) onRemoveSavedLocation(favorite) else onSaveClick()
                },
            ) {
                Icon(
                    if (favorite != null) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription =
                        stringResource(
                            if (favorite != null) R.string.favorited else R.string.bookmark
                        ),
                )
            }
        },
        extra = {
            var pinnedName by remember { mutableStateOf("") }
            if (uiState.pinnedCollectedLocationId != null)
                pinnedName = uiState.pinnedLocationName.orEmpty()
            AnimatedVisibility(visible = uiState.pinnedCollectedLocationId != null) {
                PinnedLocationChip(
                    name = pinnedName,
                    onClear = onClearPinnedLocation,
                    modifier = Modifier.padding(horizontal = AppSpacing.lg),
                )
            }
        },
    ) {
        ActionButtons(
            uiState = uiState,
            onStartFixedSpoofing = onStartFixedSpoofing,
            onStopSpoofing = onStopSpoofing,
        )
    }
}

@Composable
private fun PinnedLocationChip(name: String, onClear: () -> Unit, modifier: Modifier = Modifier) {
    InputChip(
        selected = true,
        onClick = onClear,
        label = {
            Text(
                text = stringResource(R.string.pinned_collected_location_badge, name),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                Icons.Rounded.PinDrop,
                contentDescription = null,
                modifier = Modifier.size(InputChipDefaults.IconSize),
            )
        },
        trailingIcon = {
            Icon(
                Icons.Rounded.Close,
                contentDescription = stringResource(R.string.unpin_collected_location),
                modifier = Modifier.size(InputChipDefaults.IconSize),
            )
        },
        modifier = modifier,
    )
}

@Composable
fun SavedLocationsList(
    savedLocations: List<SavedLocation>,
    onSelect: (SavedLocation) -> Unit,
    onRename: (SavedLocation) -> Unit,
    onDelete: (SavedLocation) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        MapSheetSectionTitle(stringResource(R.string.saved_locations))
        if (savedLocations.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.StarOutline,
                title = stringResource(R.string.no_saved_locations),
                description = stringResource(R.string.map_save_location_hint),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        } else {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(savedLocations, key = { "${it.lat}_${it.lng}" }) { location ->
                    SavedLocationItemRow(
                        location = location,
                        onSelect = { onSelect(location) },
                        onRename = { onRename(location) },
                        onDelete = { onDelete(location) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedLocationItemRow(
    location: SavedLocation,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val coordinates = String.format(Locale.US, "%.5f, %.5f", location.lng, location.lat)
    ListItem(
        onClick = onSelect,
        modifier = modifier,
        leadingContent = { Icon(Icons.Rounded.Place, contentDescription = null) },
        supportingContent =
            if (location.name == "($coordinates)") null
            else {
                { Text(coordinates) }
            },
        trailingContent = {
            Row {
                IconButton(onClick = onRename) {
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.rename))
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.delete),
                    )
                }
            }
        },
        colors = AppDefaults.listItemColors(),
    ) {
        Text(location.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
