package io.github.amahteru.locationspoofer.ui.screen.tabs.route

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.RouteRunMode
import io.github.amahteru.locationspoofer.data.model.SimMode
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppBottomSheet
import io.github.amahteru.locationspoofer.ui.components.SectionTitle
import io.github.amahteru.locationspoofer.ui.components.SingleChoiceSegmentedRow
import io.github.amahteru.locationspoofer.ui.components.SwitchListItem
import io.github.amahteru.locationspoofer.ui.components.listItemBleed
import io.github.amahteru.locationspoofer.ui.screen.AltitudeSettingsCard
import io.github.amahteru.locationspoofer.ui.screen.EnvSimulationSection
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import java.util.Locale

@Composable
fun RouteConfigSheet(
    uiState: AppState,
    onDismiss: () -> Unit,
    onStartRoute: () -> Unit,
    onRunModeChange: (RouteRunMode) -> Unit,
    onSpeedChange: (SimMode) -> Unit,
    onCustomSpeedChange: (Double) -> Unit = {},
    onUseRealRouteChange: (Boolean) -> Unit = {},
    onStopAtDestinationChange: (Boolean) -> Unit = {},
    onToggleWifi: () -> Unit = {},
    onToggleCell: () -> Unit = {},
    onToggleBluetooth: () -> Unit = {},
    onToggleJitter: () -> Unit = {},
    onAltitudeChange: (String) -> Unit = {},
    onAltitudeVariationChange: (Int) -> Unit = {},
    onSatelliteCountChange: (String) -> Unit = {},
) {
    AppBottomSheet(
        title = stringResource(R.string.route_sim_settings),
        onDismiss = onDismiss,
        skipPartiallyExpanded = true,
    ) {
        Column(
            modifier =
                Modifier.weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = AppSpacing.screenMargin),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            SectionTitle(stringResource(R.string.run_mode))
            val runModes =
                listOf(
                    Triple(RouteRunMode.LOOP, Icons.Rounded.Autorenew, R.string.loop_auto_cruise),
                    Triple(
                        RouteRunMode.MANUAL,
                        Icons.Rounded.SportsEsports,
                        R.string.joystick_manual_control,
                    ),
                )
            SingleChoiceSegmentedRow(
                options = runModes,
                selected = { (mode, _, _) -> uiState.routeRunMode == mode },
                onSelect = { (mode, _, _) -> onRunModeChange(mode) },
                icon = { (_, icon, _) ->
                    Icon(
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(SegmentedButtonDefaults.IconSize),
                    )
                },
            ) { (_, _, label) ->
                Text(stringResource(label), maxLines = 1)
            }

            val speedSliderState =
                remember(uiState.customSpeedMs) {
                    SliderState(
                        value = uiState.customSpeedMs.toFloat(),
                        steps = 447,
                        trackRange = 0.2f..45.0f,
                    )
                }
            val activeSpeedMs =
                if (uiState.routeSimMode == SimMode.CUSTOM) {
                    speedSliderState.value.toDouble()
                } else {
                    uiState.routeSimMode.speedMs
                }
            val speedModes =
                listOf(
                    Triple(
                        SimMode.WALKING,
                        Icons.AutoMirrored.Rounded.DirectionsWalk,
                        R.string.walking,
                    ),
                    Triple(
                        SimMode.RUNNING,
                        Icons.AutoMirrored.Rounded.DirectionsRun,
                        R.string.running,
                    ),
                    Triple(
                        SimMode.CYCLING,
                        Icons.AutoMirrored.Rounded.DirectionsBike,
                        R.string.cycling,
                    ),
                    Triple(SimMode.DRIVING, Icons.Rounded.DirectionsCar, R.string.driving),
                    Triple(SimMode.CUSTOM, Icons.Rounded.Tune, R.string.custom),
                )
            val activeModeLabelRes =
                speedModes.firstOrNull { it.first == uiState.routeSimMode }?.third
                    ?: R.string.walking

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = AppSpacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.cruise_speed),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text =
                        "${stringResource(activeModeLabelRes)} · ${stringResource(R.string.route_speed_format, String.format(Locale.US, "%.1f", activeSpeedMs))}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            SingleChoiceSegmentedRow(
                options = speedModes,
                selected = { (mode, _, _) -> uiState.routeSimMode == mode },
                onSelect = { (mode, _, _) -> onSpeedChange(mode) },
            ) { (_, icon, labelRes) ->
                Icon(
                    imageVector = icon,
                    contentDescription = stringResource(labelRes),
                    modifier = Modifier.size(SegmentedButtonDefaults.IconSize),
                )
            }

            AnimatedVisibility(visible = uiState.routeSimMode == SimMode.CUSTOM) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                    val paceSec =
                        if (speedSliderState.value > 0.2f) (1000.0 / speedSliderState.value).toInt()
                        else 0
                    val paceStr =
                        if (paceSec in 60..3599)
                            "${paceSec / 60}'${String.format(Locale.US, "%02d", paceSec % 60)}\"/km"
                        else "--"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.pace_format, paceStr),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "${String.format(Locale.US, "%.1f", speedSliderState.value * 3.6)} km/h",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Slider(
                        state = speedSliderState,
                        onValueChange = {
                            speedSliderState.value = it
                            onCustomSpeedChange(it.toDouble())
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    ) {
                        listOf(-1.0f, -0.2f, 0.2f, 1.0f).forEach { step ->
                            OutlinedButton(
                                onClick = {
                                    val newVal =
                                        (speedSliderState.value + step).coerceIn(0.2f, 45.0f)
                                    speedSliderState.value = newVal
                                    onCustomSpeedChange(newVal.toDouble())
                                },
                                contentPadding = ButtonDefaults.TextButtonContentPadding,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    if (step > 0) "+$step" else "$step",
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            SectionTitle(stringResource(R.string.route_options_section))
            Column {
                SwitchListItem(
                    modifier = Modifier.listItemBleed(),
                    title = stringResource(R.string.stop_at_destination_title),
                    icon = Icons.Rounded.Flag,
                    checked = uiState.stopAtDestination,
                    onCheckedChange = onStopAtDestinationChange,
                )
                SwitchListItem(
                    modifier = Modifier.listItemBleed(),
                    title = stringResource(R.string.real_road_matching),
                    icon = Icons.Rounded.Route,
                    checked = uiState.useRealRoute,
                    onCheckedChange = onUseRealRouteChange,
                )
            }

            EnvSimulationSection(
                uiState = uiState,
                onToggleWifi = onToggleWifi,
                onToggleCell = onToggleCell,
                onToggleBluetooth = onToggleBluetooth,
            )

            SectionTitle(stringResource(R.string.location_params_section))
            SwitchListItem(
                modifier = Modifier.listItemBleed(),
                title = stringResource(R.string.enable_slight_jitter),
                icon = Icons.Rounded.GraphicEq,
                checked = uiState.enableJitter,
                onCheckedChange = { onToggleJitter() },
            )

            AltitudeSettingsCard(
                altitudeInput = uiState.altitudeInput,
                variationM = uiState.altitudeVariationM,
                onAltitudeChange = onAltitudeChange,
                onVariationChange = onAltitudeVariationChange,
            )

            OutlinedTextField(
                value = uiState.satelliteCountInput,
                onValueChange = onSatelliteCountChange,
                label = { Text(stringResource(R.string.satellite_count)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }

        Button(
            onClick = onStartRoute,
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        start = AppSpacing.screenMargin,
                        end = AppSpacing.screenMargin,
                        top = AppSpacing.lg,
                    ),
        ) {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize),
            )
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.start_route_simulation))
        }
    }
}
