package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.model.SavedLocation
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppBottomSheet
import io.github.amahteru.locationspoofer.ui.components.EmptyState
import io.github.amahteru.locationspoofer.ui.screen.tabs.location.SavedLocationItemRow

@Composable
fun SavedLocationsSheet(
    savedLocations: List<SavedLocation>,
    onDismiss: () -> Unit,
    onSelect: (SavedLocation) -> Unit,
    onDelete: (SavedLocation) -> Unit,
    onRename: (SavedLocation) -> Unit
) {
    val motionScheme = MaterialTheme.motionScheme
    AppBottomSheet(
        title = stringResource(R.string.saved_locations),
        onDismiss = onDismiss
    ) {
        if (savedLocations.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.StarOutline,
                title = stringResource(R.string.no_saved_locations),
                description = stringResource(R.string.map_save_location_hint)
            )
        } else {
            LazyColumn {
                items(savedLocations, key = { "${it.lat}_${it.lng}" }) { loc ->
                    Box(Modifier.animateItem(fadeInSpec = motionScheme.defaultEffectsSpec(), placementSpec = motionScheme.defaultSpatialSpec(), fadeOutSpec = motionScheme.fastEffectsSpec())) {
                        SavedLocationItemRow(
                            location = loc,
                            onSelect = { onSelect(loc) },
                            onRename = { onRename(loc) },
                            onDelete = { onDelete(loc) }
                        )
                    }
                }
            }
        }
    }
}
