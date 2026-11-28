package io.github.amahteru.locationspoofer.ui.screen.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.ui.components.SettingsTextField
import io.github.amahteru.locationspoofer.ui.components.SubPageScaffold
import io.github.amahteru.locationspoofer.ui.components.appCardColors
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.setOpencellidApiToken
import io.github.amahteru.locationspoofer.viewmodel.setWigleApiToken

@Composable
fun EnvTokensScreen(
    viewModel: MainViewModel,
    uiState: AppState,
    onClose: () -> Unit
) {
    val resources = LocalResources.current
    var localWigleToken by remember(uiState.wigleToken) { mutableStateOf(uiState.wigleToken) }
    var localOpencellidToken by remember(uiState.opencellidToken) { mutableStateOf(uiState.opencellidToken) }


    SubPageScaffold(
        title = stringResource(R.string.env_datasource_tokens_title),
        onBack = onClose
    ) {
        Card(modifier = Modifier.fillMaxWidth(), colors = appCardColors()) {
            Column(modifier = Modifier.padding(AppSpacing.lg)) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
                    SettingsTextField(
                        label = stringResource(R.string.custom_wigle_token),
                        value = localWigleToken,
                        onValueChange = { localWigleToken = it },
                        placeholder = stringResource(R.string.custom_wigle_token_hint),
                        visualTransformation = PasswordVisualTransformation()
                    )

                    SettingsTextField(
                        label = stringResource(R.string.custom_opencellid_token),
                        value = localOpencellidToken,
                        onValueChange = { localOpencellidToken = it },
                        placeholder = stringResource(R.string.custom_opencellid_token_hint),
                        visualTransformation = PasswordVisualTransformation()
                    )
                }
            }
        }

        Button(
            onClick = {
                viewModel.setWigleApiToken(localWigleToken)
                viewModel.setOpencellidApiToken(localOpencellidToken)
                AppSnackbar.show(resources.getString(R.string.save_success))
            },
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.save))
        }
    }
}
