package io.github.amahteru.locationspoofer.ui.screen.tabs.route

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.RouteRunMode
import io.github.amahteru.locationspoofer.data.model.SimMode
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppButton
import io.github.amahteru.locationspoofer.ui.components.ChoiceLabel
import io.github.amahteru.locationspoofer.ui.components.ChoiceRow
import io.github.amahteru.locationspoofer.ui.components.FormBottomSheet
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.SectionBlock
import io.github.amahteru.locationspoofer.ui.components.SectionTitle
import io.github.amahteru.locationspoofer.ui.components.SwitchItem
import io.github.amahteru.locationspoofer.ui.screen.EnvSimulationSection
import io.github.amahteru.locationspoofer.ui.screen.LocationParamsSection
import io.github.amahteru.locationspoofer.ui.screen.ValueRow
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.ui.theme.ExpandVisibility
import java.util.Locale
import kotlin.math.roundToInt

private val SPEED_RANGE_MS = 0.2f..45f

private val SPEED_MODES =
    listOf(
        Triple(SimMode.WALKING, Icons.AutoMirrored.Rounded.DirectionsWalk, R.string.walking),
        Triple(SimMode.RUNNING, Icons.AutoMirrored.Rounded.DirectionsRun, R.string.running),
        Triple(SimMode.CYCLING, Icons.AutoMirrored.Rounded.DirectionsBike, R.string.cycling),
        Triple(SimMode.DRIVING, Icons.Rounded.DirectionsCar, R.string.driving),
        Triple(SimMode.CUSTOM, Icons.Rounded.Tune, R.string.custom),
    )

private val RUN_MODES =
    listOf(
        Triple(RouteRunMode.LOOP, Icons.Rounded.Autorenew, R.string.loop_auto_cruise),
        Triple(
            RouteRunMode.MANUAL,
            Icons.Rounded.Gamepad,
            R.string.joystick_manual_control,
        ),
    )

@Composable
fun RouteConfigSheet(
    uiState: AppState,
    onDismiss: () -> Unit,
    onStartRoute: () -> Unit,
    onRunModeChange: (RouteRunMode) -> Unit,
    onSpeedChange: (SimMode) -> Unit,
    onCustomSpeedChange: (Double) -> Unit,
    onUseRealRouteChange: (Boolean) -> Unit,
    onStopAtDestinationChange: (Boolean) -> Unit,
    onWifiChange: (Boolean) -> Unit,
    onCellChange: (Boolean) -> Unit,
    onBluetoothChange: (Boolean) -> Unit,
    onJitterChange: (Boolean) -> Unit,
    onAltitudeChange: (String) -> Unit,
    onAltitudeVariationChange: (Int) -> Unit,
    onSatelliteCountChange: (String) -> Unit,
) {
    FormBottomSheet(
        title = stringResource(R.string.route_sim_settings),
        confirmText = stringResource(R.string.start_route_simulation),
        confirmIcon = Icons.Rounded.PlayArrow,
        onConfirm = onStartRoute,
        onDismiss = onDismiss,
    ) {
        Column {
            SectionTitle(stringResource(R.string.run_mode))
            ChoiceRow(
                options = RUN_MODES,
                selected = { (mode) -> uiState.routeRunMode == mode },
                onSelect = { (mode) -> onRunModeChange(mode) },
            ) { (_, icon, label) ->
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(AppSpacing.sm))
                ChoiceLabel(stringResource(label))
            }
        }

        ListSection(title = stringResource(R.string.cruise_speed)) {
            item { shapes ->
                SectionBlock(shapes) {
                    SpeedSettings(uiState, onSpeedChange, onCustomSpeedChange)
                }
            }
        }

        ListSection(title = stringResource(R.string.route_options_section)) {
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.stop_at_destination_title),
                    icon = Icons.Rounded.Flag,
                    checked = uiState.stopAtDestination,
                    onCheckedChange = onStopAtDestinationChange,
                )
            }
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.real_road_matching),
                    icon = Icons.Rounded.Route,
                    checked = uiState.useRealRoute,
                    onCheckedChange = onUseRealRouteChange,
                )
            }
        }

        EnvSimulationSection(uiState, onWifiChange, onCellChange, onBluetoothChange)
        LocationParamsSection(
            uiState = uiState,
            onJitterChange = onJitterChange,
            onAltitudeChange = onAltitudeChange,
            onAltitudeVariationChange = onAltitudeVariationChange,
            onSatelliteCountChange = onSatelliteCountChange,
        )
    }
}

@Composable
private fun ColumnScope.SpeedSettings(
    uiState: AppState,
    onSpeedChange: (SimMode) -> Unit,
    onCustomSpeedChange: (Double) -> Unit,
) {
    val sliderState =
        remember(uiState.customSpeedMs) {
            SliderState(value = uiState.customSpeedMs.toFloat(), trackRange = SPEED_RANGE_MS)
        }
    val custom = uiState.routeSimMode == SimMode.CUSTOM
    val speedMs = if (custom) sliderState.value.toDouble() else uiState.routeSimMode.speedMs
    ValueRow(
        label = stringResource(SPEED_MODES.first { it.first == uiState.routeSimMode }.third),
        value =
            stringResource(R.string.route_speed_format, String.format(Locale.US, "%.1f", speedMs)),
    )
    ChoiceRow(
        options = SPEED_MODES,
        selected = { (mode) -> uiState.routeSimMode == mode },
        onSelect = { (mode) -> onSpeedChange(mode) },
    ) { (_, icon, label) ->
        Icon(icon, contentDescription = stringResource(label), modifier = Modifier.size(20.dp))
    }
    ExpandVisibility(visible = custom) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            val paceSec = (1000.0 / sliderState.value).toInt()
            val pace =
                if (paceSec in 60..3599)
                    "${paceSec / 60}'${String.format(Locale.US, "%02d", paceSec % 60)}\"/km"
                else "--"
            ValueRow(
                label = stringResource(R.string.pace_format, pace),
                value =
                    stringResource(
                        R.string.speed_kmh_format,
                        String.format(Locale.US, "%.1f", sliderState.value * 3.6),
                    ),
            )
            val sliderLabel = stringResource(R.string.cruise_speed)
            Slider(
                state = sliderState,
                onValueChange = { sliderState.value = it },
                onValueChangeFinished = {
                    onCustomSpeedChange((sliderState.value * 10).roundToInt() / 10.0)
                },
                modifier = Modifier.semantics { contentDescription = sliderLabel },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                listOf(-1.0f, -0.2f, 0.2f, 1.0f).forEach { step ->
                    AppButton(
                        text = if (step > 0) "+$step" else "$step",
                        onClick = {
                            val speed = (sliderState.value + step).coerceIn(SPEED_RANGE_MS)
                            onCustomSpeedChange(speed.toDouble())
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
