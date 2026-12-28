package io.github.amahteru.locationspoofer.ui.screen.tabs.location

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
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
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.theme.ExpandVisibility
import io.github.amahteru.locationspoofer.ui.theme.itemMotion
import io.github.amahteru.locationspoofer.utils.CoordinateUtils

@Composable
fun locationPanelInfo(uiState: AppState): MapPanelInfo {
    val active = uiState.isSpoofingActive
    val error = uiState.showCoordinateError
    return MapPanelInfo(
        icon =
            when {
                error -> Icons.Rounded.WrongLocation
                active -> Icons.Rounded.Sensors
                else -> Icons.Rounded.LocationOn
            },
        title =
            CoordinateUtils.displayText(
                uiState.latitudeInput.toDoubleOrNull() ?: 0.0,
                uiState.longitudeInput.toDoubleOrNull() ?: 0.0,
            ),
        status =
            stringResource(
                when {
                    error -> R.string.invalid_coordinates
                    active -> R.string.simulating_location
                    else -> R.string.target_coordinates
                }
            ),
        active = active,
        error = error,
    )
}

@Composable
fun PinnedLocation(name: String?, visible: Boolean, onClear: () -> Unit) {
    var shownName by remember { mutableStateOf("") }
    if (visible) shownName = name.orEmpty()
    ExpandVisibility(visible) { PinnedLocationChip(shownName, onClear) }
}

@Composable
fun LocationPanelActions(
    state: MapPanelState,
    uiState: AppState,
    onCustomClick: () -> Unit,
    onSaveClick: () -> Unit,
    onRemoveSavedLocation: (SavedLocation) -> Unit,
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
    ConnectedActions {
        SpoofingButton(
            uiState = uiState,
            onStartFixedSpoofing = onStartFixedSpoofing,
            onStopSpoofing = onStopSpoofing,
            modifier = Modifier.weight(1f),
        )
        ConnectedIconButton(
            icon = Icons.Rounded.Edit,
            contentDescription = stringResource(R.string.edit),
            onClick = onCustomClick,
            position = ConnectedPosition.Middle,
        )
        ConnectedIconToggleButton(
            checked = favorite != null,
            onCheckedChange = {
                if (favorite != null) onRemoveSavedLocation(favorite) else onSaveClick()
            },
            icon = if (favorite != null) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            contentDescription =
                stringResource(if (favorite != null) R.string.favorited else R.string.bookmark),
            position = ConnectedPosition.Middle,
        )
        MapPanelListToggle(
            state = state,
            icon = Icons.Rounded.Bookmarks,
            contentDescription = stringResource(R.string.saved_locations),
        )
    }
}

@Composable
private fun SpoofingButton(
    uiState: AppState,
    onStartFixedSpoofing: () -> Unit,
    onStopSpoofing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spoofing = uiState.isSpoofingActive
    ConnectedButton(
        text =
            stringResource(if (spoofing) R.string.stop_simulation else R.string.start_simulation),
        icon = if (spoofing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
        onClick = { if (spoofing) onStopSpoofing() else onStartFixedSpoofing() },
        position = ConnectedPosition.First,
        enabled = spoofing || !uiState.isSavingConfig,
        loading = !spoofing && uiState.isSavingConfig,
        colors =
            if (spoofing)
                ButtonDefaults.buttonColors(
                    containerColor = colors.tertiary,
                    contentColor = colors.onTertiary,
                )
            else ButtonDefaults.buttonColors(),
        modifier = modifier,
    )
}

@Composable
private fun PinnedLocationChip(name: String, onClear: () -> Unit) {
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
        shapes = InputChipDefaults.shapes(),
    )
}

@Composable
fun SavedLocationsList(
    savedLocations: List<SavedLocation>,
    onSelect: (SavedLocation) -> Unit,
    onRename: (SavedLocation, String) -> Unit,
    onDelete: (SavedLocation) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        MapPanelSectionTitle(stringResource(R.string.saved_locations))
        if (savedLocations.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.StarOutline,
                title = stringResource(R.string.no_saved_locations),
                description = stringResource(R.string.map_save_location_hint),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        } else {
            MapPanelItems {
                itemsIndexed(savedLocations, key = { _, it -> "${it.lat}_${it.lng}" }) {
                    index,
                    location ->
                    val coordinates = CoordinateUtils.displayText(location.lat, location.lng)
                    MapPanelSavedItem(
                        icon = Icons.Rounded.Place,
                        name = location.name,
                        supportingText = coordinates.takeIf { location.name != "($it)" },
                        index = index,
                        count = savedLocations.size,
                        onClick = { onSelect(location) },
                        onRename = { onRename(location, it) },
                        onDelete = { onDelete(location) },
                        modifier = itemMotion(),
                    )
                }
            }
        }
    }
}
