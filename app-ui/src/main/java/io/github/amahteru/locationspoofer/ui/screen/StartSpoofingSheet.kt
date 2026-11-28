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
import io.github.amahteru.locationspoofer.ui.components.listItemBleed
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@Composable
fun StartSpoofingSheet(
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
        onDismiss = onDismiss,
        skipPartiallyExpanded = true
    ) {
        val hasEnvSection = uiState.hasEnvMockOptions()

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = AppSpacing.screenMargin),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            EnvSimulationSection(
                uiState = uiState,
                isFirst = true,
                onToggleWifi = onToggleWifi,
                onToggleCell = onToggleCell,
                onToggleBluetooth = onToggleBluetooth
            )

            SpoofingSectionLabel(
                text = stringResource(R.string.location_params_section),
                isFirst = !hasEnvSection
            )
            Column {
                SwitchListItem(
                    modifier = Modifier.listItemBleed(),
                    title = stringResource(R.string.enable_slight_jitter),
                    icon = Icons.Rounded.GraphicEq,
                    checked = uiState.enableJitter,
                    onCheckedChange = { onToggleJitter() }
                )
                SwitchListItem(
                    modifier = Modifier.listItemBleed(),
                    title = stringResource(R.string.restart_apps_on_spoof),
                    icon = Icons.Rounded.RestartAlt,
                    checked = uiState.restartAppsOnSpoof,
                    onCheckedChange = { onToggleRestartApps() }
                )
            }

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

        Button(
            onClick = onConfirm,
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.screenMargin, end = AppSpacing.screenMargin, top = AppSpacing.lg)
                .height(AppSpacing.actionButtonHeight)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.start_simulation))
        }
    }
}

internal fun AppState.hasEnvMockOptions(): Boolean =
    canMockWifi || wigleToken.isNotBlank() || canMockCell || opencellidToken.isNotBlank() || canMockBluetooth

@Composable
internal fun SpoofingSectionLabel(text: String, isFirst: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = if (isFirst) Modifier else Modifier.padding(top = AppSpacing.sm)
    )
}

@Composable
internal fun EnvSimulationSection(
    uiState: AppState,
    onToggleWifi: () -> Unit,
    onToggleCell: () -> Unit,
    onToggleBluetooth: () -> Unit,
    isFirst: Boolean = false
) {
    val showWifi = uiState.canMockWifi || uiState.wigleToken.isNotBlank()
    val showCell = uiState.canMockCell || uiState.opencellidToken.isNotBlank()
    val showBluetooth = uiState.canMockBluetooth
    if (!showWifi && !showCell && !showBluetooth) return

    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
        SpoofingSectionLabel(stringResource(R.string.env_simulation_section), isFirst = isFirst)
        Column {
            if (showWifi) {
                SwitchListItem(
                    modifier = Modifier.listItemBleed(),
                    title = stringResource(R.string.mock_wifi_data),
                    icon = Icons.Rounded.Wifi,
                    checked = uiState.mockWifi,
                    onCheckedChange = { onToggleWifi() }
                )
            }
            if (showCell) {
                SwitchListItem(
                    modifier = Modifier.listItemBleed(),
                    title = stringResource(R.string.mock_cell_data),
                    icon = Icons.Rounded.CellTower,
                    checked = uiState.mockCell,
                    onCheckedChange = { onToggleCell() }
                )
            }
            if (showBluetooth) {
                SwitchListItem(
                    modifier = Modifier.listItemBleed(),
                    title = stringResource(R.string.mock_bluetooth_data),
                    icon = Icons.Rounded.Bluetooth,
                    checked = uiState.mockBluetooth,
                    onCheckedChange = { onToggleBluetooth() }
                )
            }
        }
    }
}
