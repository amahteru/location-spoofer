package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppBottomSheet
import io.github.amahteru.locationspoofer.ui.components.SwitchListItem
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun StartSpoofingDialog(
    uiState: AppState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onToggleWifi: () -> Unit,
    onToggleCell: () -> Unit,
    onToggleBluetooth: () -> Unit,
    onToggleJitter: () -> Unit,
    onToggleRestartApps: () -> Unit,
    onAltitudeChange: (String) -> Unit,
    onAltitudeVariationChange: (Int) -> Unit,
    onSatelliteCountChange: (String) -> Unit
) {
    AppBottomSheet(
        title = stringResource(R.string.spoofing_options_title),
        subtitle = stringResource(R.string.spoofing_options_desc),
        onDismiss = onDismiss,
        skipPartiallyExpanded = true
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .imePadding()
        ) {
            val showWifiToggle = uiState.canMockWifi || uiState.wigleToken.isNotBlank()
            val showCellToggle = uiState.canMockCell || uiState.opencellidToken.isNotBlank()
            val showBluetoothToggle = uiState.canMockBluetooth

            if (showWifiToggle) {
                SwitchListItem(
                    title = stringResource(R.string.mock_wifi_data),
                    icon = Icons.Rounded.Wifi,
                    checked = uiState.mockWifi,
                    onCheckedChange = { onToggleWifi() }
                )
            }
            if (showCellToggle) {
                SwitchListItem(
                    title = stringResource(R.string.mock_cell_data),
                    icon = Icons.Rounded.CellTower,
                    checked = uiState.mockCell,
                    onCheckedChange = { onToggleCell() }
                )
            }
            if (showBluetoothToggle) {
                SwitchListItem(
                    title = stringResource(R.string.mock_bluetooth_data),
                    icon = Icons.Rounded.Bluetooth,
                    checked = uiState.mockBluetooth,
                    onCheckedChange = { onToggleBluetooth() }
                )
            }
            SwitchListItem(
                title = stringResource(R.string.enable_slight_jitter),
                icon = Icons.Rounded.GraphicEq,
                checked = uiState.enableJitter,
                onCheckedChange = { onToggleJitter() }
            )
            SwitchListItem(
                title = stringResource(R.string.restart_apps_on_spoof),
                icon = Icons.Rounded.RestartAlt,
                checked = uiState.restartAppsOnSpoof,
                onCheckedChange = { onToggleRestartApps() }
            )

            Column(
                modifier = Modifier.padding(horizontal = AppSpacing.screenMargin, vertical = AppSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                AltitudeSettingsCard(
                    altitudeInput = uiState.altitudeInput,
                    variationM = uiState.altitudeVariationM,
                    onAltitudeChange = onAltitudeChange,
                    onVariationChange = onAltitudeVariationChange
                )
                OutlinedTextField(
                    value = uiState.satelliteCountInput,
                    onValueChange = onSatelliteCountChange,
                    label = { Text(stringResource(R.string.satellite_count)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        }

        Button(
            onClick = onConfirm,
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.screenMargin, end = AppSpacing.screenMargin, top = AppSpacing.md)
                .height(AppSpacing.actionButtonHeight)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.start_simulation))
        }
    }
}
