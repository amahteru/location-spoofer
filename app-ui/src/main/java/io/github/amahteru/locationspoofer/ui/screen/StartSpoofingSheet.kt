package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.FormBottomSheet
import io.github.amahteru.locationspoofer.ui.components.SwitchItem

@Composable
fun StartSpoofingSheet(
    uiState: AppState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onWifiChange: (Boolean) -> Unit,
    onCellChange: (Boolean) -> Unit,
    onBluetoothChange: (Boolean) -> Unit,
    onJitterChange: (Boolean) -> Unit,
    onRestartAppsChange: (Boolean) -> Unit,
    onAltitudeChange: (String) -> Unit,
    onAltitudeVariationChange: (Int) -> Unit,
    onSatelliteCountChange: (String) -> Unit,
) {
    FormBottomSheet(
        title = stringResource(R.string.spoofing_options_title),
        confirmText = stringResource(R.string.start_simulation),
        confirmIcon = Icons.Rounded.PlayArrow,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    ) {
        EnvSimulationSection(uiState, onWifiChange, onCellChange, onBluetoothChange)
        LocationParamsSection(
            uiState = uiState,
            onJitterChange = onJitterChange,
            onAltitudeChange = onAltitudeChange,
            onAltitudeVariationChange = onAltitudeVariationChange,
            onSatelliteCountChange = onSatelliteCountChange,
        ) {
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.restart_hooked_apps_title),
                    icon = Icons.Rounded.RestartAlt,
                    checked = uiState.restartAppsOnSpoof,
                    onCheckedChange = onRestartAppsChange,
                )
            }
        }
    }
}
