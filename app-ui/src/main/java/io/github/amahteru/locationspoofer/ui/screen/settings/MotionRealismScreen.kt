package io.github.amahteru.locationspoofer.ui.screen.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.SubPageScaffold
import io.github.amahteru.locationspoofer.ui.components.SwitchListItem
import io.github.amahteru.locationspoofer.ui.components.appCardColors
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.utils.MotionRealism
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.setRealismLevel
import io.github.amahteru.locationspoofer.viewmodel.setSpeedFluctuationPct
import io.github.amahteru.locationspoofer.viewmodel.setStepSimulationEnabled
import kotlin.math.roundToInt

@Composable
fun MotionRealismScreen(
    viewModel: MainViewModel,
    uiState: AppState,
    onClose: () -> Unit
) {

    SubPageScaffold(
        title = stringResource(R.string.motion_realism_title),
        onBack = onClose
    ) {
        RealismLevelCard(uiState) { viewModel.setRealismLevel(it) }
        SpeedFluctuationCard(uiState) { viewModel.setSpeedFluctuationPct(it) }
        HintRow(stringResource(R.string.realism_next_session_hint))
        Card(modifier = Modifier.fillMaxWidth(), colors = appCardColors()) {
            SwitchListItem(
                title = stringResource(R.string.step_simulation_title),
                summary = stringResource(R.string.step_simulation_desc),
                icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                checked = uiState.stepSimulationEnabled,
                onCheckedChange = { viewModel.setStepSimulationEnabled(it) }
            )
        }
    }
}

@Composable
private fun CardHeader(icon: ImageVector, title: String, desc: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(AppSpacing.lg))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RealismLevelCard(uiState: AppState, onSelect: (Int) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = appCardColors()) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
            CardHeader(
                Icons.Rounded.Shuffle,
                stringResource(R.string.realism_level_title),
                stringResource(R.string.realism_level_desc)
            )
            Spacer(Modifier.height(AppSpacing.lg))
            val levels = listOf(
                MotionRealism.Level.OFF to stringResource(R.string.realism_level_off),
                MotionRealism.Level.LOW to stringResource(R.string.realism_level_low),
                MotionRealism.Level.MEDIUM to stringResource(R.string.realism_level_medium),
                MotionRealism.Level.HIGH to stringResource(R.string.realism_level_high)
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                levels.forEachIndexed { index, (level, label) ->
                    SegmentedButton(
                        selected = uiState.realismLevel == level.id,
                        onClick = { onSelect(level.id) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = levels.size),
                        label = { Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedFluctuationCard(uiState: AppState, onChange: (Int) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = appCardColors()) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
            CardHeader(
                Icons.Rounded.Speed,
                stringResource(R.string.speed_fluctuation_title),
                stringResource(R.string.speed_fluctuation_desc)
            )
            Spacer(Modifier.height(AppSpacing.sm))
            val sliderState = remember(uiState.speedFluctuationPct) {
                SliderState(
                    value = uiState.speedFluctuationPct.toFloat(),
                    steps = MotionRealism.MAX_SPEED_FLUCTUATION_PCT / 5 - 1,
                    trackRange = 0f..MotionRealism.MAX_SPEED_FLUCTUATION_PCT.toFloat()
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    state = sliderState,
                    onValueChange = { sliderState.value = it },
                    onValueChangeFinished = { onChange(sliderState.value.roundToInt()) },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(AppSpacing.md))
                Text(
                    text = stringResource(R.string.speed_fluctuation_value, sliderState.value.roundToInt()),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.widthIn(min = 48.dp)
                )
            }
        }
    }
}

@Composable
private fun HintRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.xs),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            Icons.Rounded.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(AppSpacing.sm))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
