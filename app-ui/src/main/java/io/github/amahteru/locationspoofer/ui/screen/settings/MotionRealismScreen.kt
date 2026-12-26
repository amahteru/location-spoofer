package io.github.amahteru.locationspoofer.ui.screen.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.ChoiceLabel
import io.github.amahteru.locationspoofer.ui.components.ChoiceRow
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.SectionBlock
import io.github.amahteru.locationspoofer.ui.components.SectionBlockHeader
import io.github.amahteru.locationspoofer.ui.components.SubPage
import io.github.amahteru.locationspoofer.ui.components.SwitchItem
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.utils.MotionRealism
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.setRealismLevel
import io.github.amahteru.locationspoofer.viewmodel.setSpeedFluctuationPct
import io.github.amahteru.locationspoofer.viewmodel.setStepSimulationEnabled
import kotlin.math.roundToInt

private val REALISM_LEVELS =
    listOf(
        MotionRealism.Level.OFF to R.string.realism_level_off,
        MotionRealism.Level.LOW to R.string.realism_level_low,
        MotionRealism.Level.MEDIUM to R.string.realism_level_medium,
        MotionRealism.Level.HIGH to R.string.realism_level_high,
    )

@Composable
fun MotionRealismScreen(viewModel: MainViewModel, uiState: AppState, onClose: () -> Unit) {
    SubPage(title = stringResource(R.string.motion_realism_title), onBack = onClose) {
        ListSection {
            item { shapes ->
                SectionBlock(shapes) {
                    SectionBlockHeader(
                        Icons.Rounded.Shuffle,
                        stringResource(R.string.realism_level_title),
                        stringResource(R.string.realism_level_desc),
                    )
                    ChoiceRow(
                        options = REALISM_LEVELS,
                        selected = { (level, _) -> uiState.realismLevel == level.id },
                        onSelect = { (level, _) -> viewModel.setRealismLevel(level.id) },
                    ) { (_, label) ->
                        ChoiceLabel(stringResource(label))
                    }
                }
            }
            item { shapes ->
                SectionBlock(shapes) {
                    SectionBlockHeader(
                        Icons.Rounded.Speed,
                        stringResource(R.string.speed_fluctuation_title),
                        stringResource(R.string.speed_fluctuation_desc),
                    )
                    SpeedFluctuationSlider(uiState.speedFluctuationPct) {
                        viewModel.setSpeedFluctuationPct(it)
                    }
                }
            }
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.step_simulation_title),
                    summary = stringResource(R.string.step_simulation_desc),
                    icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    checked = uiState.stepSimulationEnabled,
                    onCheckedChange = { viewModel.setStepSimulationEnabled(it) },
                )
            }
        }
        Text(
            stringResource(R.string.realism_next_session_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = AppSpacing.lg),
        )
    }
}

@Composable
private fun SpeedFluctuationSlider(percent: Int, onChange: (Int) -> Unit) {
    val sliderState =
        remember(percent) {
            SliderState(
                value = percent.toFloat(),
                steps = MotionRealism.MAX_SPEED_FLUCTUATION_PCT / 5 - 1,
                trackRange = 0f..MotionRealism.MAX_SPEED_FLUCTUATION_PCT.toFloat(),
            )
        }
    val label = stringResource(R.string.speed_fluctuation_title)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            state = sliderState,
            onValueChange = { sliderState.value = it },
            onValueChangeFinished = { onChange(sliderState.value.roundToInt()) },
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
        Text(
            stringResource(R.string.speed_fluctuation_value, sliderState.value.roundToInt()),
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 56.dp),
        )
    }
}
