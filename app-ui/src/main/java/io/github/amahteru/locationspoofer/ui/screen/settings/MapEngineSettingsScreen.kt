package io.github.amahteru.locationspoofer.ui.screen.settings

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PinDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.MapEngine
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.viewmodel.*

@Composable
fun MapEngineSettingsScreen(
    viewModel: MainViewModel,
    uiState: AppState,
    onClose: () -> Unit,
) {
    val resources = LocalResources.current
    val amapApiKey = rememberTextFieldState(uiState.amapApiKey)
    val baiduApiKey = rememberTextFieldState(uiState.baiduApiKey)
    val googleApiKey = rememberTextFieldState(uiState.googleApiKey)

    val engines =
        listOf(
            MapEngine.AUTO to R.string.engine_auto_short,
            MapEngine.AMAP to R.string.engine_amap_short,
            MapEngine.BAIDU to R.string.engine_baidu_short,
            MapEngine.GOOGLE to R.string.engine_google_short,
        )

    SubPage(title = stringResource(R.string.map_config), onBack = onClose) {
        Column {
            SectionTitle(stringResource(R.string.current_engine))
            ChoiceRow(
                options = engines,
                selected = { (engine, _) -> uiState.mapEngine == engine },
                onSelect = { (engine, _) -> viewModel.setMapEngine(engine) },
            ) { (_, label) ->
                ChoiceLabel(stringResource(label))
            }
        }

        AnimatedContent(
            uiState.mapEngine,
            transitionSpec = AppMotion.crossfade(),
            contentKey = { it == MapEngine.AUTO },
        ) { engine ->
            when (engine) {
                MapEngine.AUTO -> Spacer(Modifier.fillMaxWidth())
                MapEngine.AMAP ->
                    SecretTextField(
                        state = amapApiKey,
                        label = stringResource(R.string.custom_amap_key),
                        placeholder = stringResource(R.string.custom_amap_key_hint),
                    )
                MapEngine.BAIDU ->
                    SecretTextField(
                        state = baiduApiKey,
                        label = stringResource(R.string.custom_baidu_key),
                        placeholder = stringResource(R.string.custom_baidu_key_hint),
                    )
                MapEngine.GOOGLE ->
                    SecretTextField(
                        state = googleApiKey,
                        label = stringResource(R.string.custom_google_key),
                        placeholder = stringResource(R.string.custom_google_key_hint),
                    )
            }
        }

        PrimaryButton(
            text = stringResource(R.string.save),
            onClick = {
                viewModel.setAmapApiKey(amapApiKey.text.toString())
                viewModel.setBaiduApiKey(baiduApiKey.text.toString())
                viewModel.setGoogleApiKey(googleApiKey.text.toString())
                AppSnackbar.show(resources.getString(R.string.restart_required_hint))
            },
            enabled =
                amapApiKey.isChangedFrom(uiState.amapApiKey) ||
                    baiduApiKey.isChangedFrom(uiState.baiduApiKey) ||
                    googleApiKey.isChangedFrom(uiState.googleApiKey),
        )

        ListSection {
            item { shapes ->
                SwitchItem(
                    shapes = shapes,
                    title = stringResource(R.string.keep_last_map_position_title),
                    icon = Icons.Rounded.PinDrop,
                    checked = uiState.keepLastMapPosition,
                    onCheckedChange = { viewModel.setKeepLastMapPosition(it) },
                )
            }
        }
    }
}
