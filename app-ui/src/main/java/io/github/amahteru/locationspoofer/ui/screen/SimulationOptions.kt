package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.utils.AltitudeModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun EnvSimulationSection(
    uiState: AppState,
    onWifiChange: (Boolean) -> Unit,
    onCellChange: (Boolean) -> Unit,
    onBluetoothChange: (Boolean) -> Unit,
) {
    val showWifi = uiState.canMockWifi || uiState.wigleToken.isNotBlank()
    val showCell = uiState.canMockCell || uiState.opencellidToken.isNotBlank()
    val showBluetooth = uiState.canMockBluetooth
    if (!showWifi && !showCell && !showBluetooth) return

    ListSection(title = stringResource(R.string.env_simulation_section)) {
        if (showWifi) {
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.mock_wifi_data),
                    icon = Icons.Rounded.Wifi,
                    checked = uiState.mockWifi,
                    onCheckedChange = onWifiChange,
                )
            }
        }
        if (showCell) {
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.mock_cell_data),
                    icon = Icons.Rounded.CellTower,
                    checked = uiState.mockCell,
                    onCheckedChange = onCellChange,
                )
            }
        }
        if (showBluetooth) {
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.mock_bluetooth_data),
                    icon = Icons.Rounded.Bluetooth,
                    checked = uiState.mockBluetooth,
                    onCheckedChange = onBluetoothChange,
                )
            }
        }
    }
}

@Composable
internal fun LocationParamsSection(
    uiState: AppState,
    onJitterChange: (Boolean) -> Unit,
    onAltitudeChange: (String) -> Unit,
    onAltitudeVariationChange: (Int) -> Unit,
    onSatelliteCountChange: (String) -> Unit,
    extraItems: ListSectionScope.() -> Unit = {},
) {
    ListSection(title = stringResource(R.string.location_params_section)) {
        item { shapes ->
            SwitchItem(
                shapes = shapes,
                title = stringResource(R.string.enable_slight_jitter),
                icon = Icons.Rounded.GraphicEq,
                checked = uiState.enableJitter,
                onCheckedChange = onJitterChange,
            )
        }
        extraItems()
        item { shapes ->
            AltitudeBlock(
                shapes = shapes,
                altitude = uiState.altitudeInput,
                variationM = uiState.altitudeVariationM,
                onAltitudeChange = onAltitudeChange,
                onVariationChange = onAltitudeVariationChange,
            )
        }
        item { shapes ->
            SectionBlock(shapes) {
                NumberField(
                    label = stringResource(R.string.satellite_count),
                    value = uiState.satelliteCountInput,
                    onValueChange = onSatelliteCountChange,
                    icon = Icons.Rounded.SatelliteAlt,
                )
            }
        }
    }
}

@Composable
private fun AltitudeBlock(
    shapes: ListItemShapes,
    altitude: String,
    variationM: Int,
    onAltitudeChange: (String) -> Unit,
    onVariationChange: (Int) -> Unit,
) {
    val sliderState =
        remember(variationM) {
            SliderState(
                value = variationM.toFloat(),
                trackRange = 0f..AltitudeModel.MAX_VARIATION_M.toFloat(),
            )
        }
    val range = sliderState.value.roundToInt()
    val base = altitude.toDoubleOrNull()

    SectionBlock(shapes) {
        ValueRow(
            label = stringResource(R.string.altitude_simulation),
            value =
                when {
                    base == null -> ""
                    range == 0 -> stringResource(R.string.altitude_fixed_value, formatMeters(base))
                    else ->
                        stringResource(
                            R.string.altitude_range_value,
                            formatMeters(base - range),
                            formatMeters(base + range),
                        )
                },
        )
        NumberField(
            label = stringResource(R.string.altitude_meter),
            value = altitude,
            onValueChange = onAltitudeChange,
            icon = Icons.Rounded.Terrain,
            keyboardType = KeyboardType.Decimal,
        )
        val variationLabel = stringResource(R.string.altitude_variation)
        ValueRow(
            label = variationLabel,
            value =
                if (range == 0) stringResource(R.string.altitude_variation_off)
                else stringResource(R.string.altitude_variation_value, range),
        )
        Slider(
            state = sliderState,
            onValueChange = { sliderState.value = it },
            onValueChangeFinished = { onVariationChange(sliderState.value.roundToInt()) },
            modifier = Modifier.semantics { contentDescription = variationLabel },
        )
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    icon: ImageVector,
    keyboardType: KeyboardType = KeyboardType.Number,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
    )
}

@Composable
internal fun ValueRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

private fun formatMeters(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.US, "%.1f", value)
