package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.SavedLocation
import io.github.amahteru.locationspoofer.data.model.isAt
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun CoordinateInputCard(
    uiState: AppState,
    onSaveClick: () -> Unit,
    onCustomClick: () -> Unit,
    onRemoveSavedLocation: (SavedLocation) -> Unit,
    onClearPinnedLocation: () -> Unit,
) {
    val favorite =
        remember(uiState.savedLocations, uiState.latitudeInput, uiState.longitudeInput) {
            val lat = uiState.latitudeInput.toDoubleOrNull()
            val lng = uiState.longitudeInput.toDoubleOrNull()
            if (lat == null || lng == null) null
            else uiState.savedLocations.firstOrNull { it.isAt(lat, lng) }
        }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(start = AppSpacing.lg, end = AppSpacing.sm, top = AppSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionHeader(
                Icons.Rounded.PinDrop,
                stringResource(R.string.target_coordinates),
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onCustomClick) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.custom_coordinate_btn),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
        }
        Spacer(Modifier.height(AppSpacing.sm))

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.lg)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
                modifier = Modifier.fillMaxWidth(),
            ) {
                CoordinateValueBox(
                    label = stringResource(R.string.longitude),
                    value = uiState.longitudeInput.ifEmpty { "0.0" },
                    modifier = Modifier.weight(1f),
                )
                CoordinateValueBox(
                    label = stringResource(R.string.latitude),
                    value = uiState.latitudeInput.ifEmpty { "0.0" },
                    modifier = Modifier.weight(1f),
                )
            }

            if (uiState.pinnedCollectedLocationId != null) {
                Spacer(Modifier.height(AppSpacing.md))
                InputChip(
                    selected = true,
                    onClick = onClearPinnedLocation,
                    label = {
                        Text(
                            text =
                                stringResource(
                                    R.string.pinned_collected_location_badge,
                                    uiState.pinnedLocationName ?: "",
                                ),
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
                )
            }

            if (uiState.showCoordinateError) {
                Spacer(Modifier.height(AppSpacing.md))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(AssistChipDefaults.IconSize),
                    )
                    Spacer(Modifier.width(AppSpacing.xs))
                    Text(
                        stringResource(R.string.invalid_coordinates),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun CoordinateValueBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
        )
    }
}
