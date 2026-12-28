package io.github.amahteru.locationspoofer.ui.screen.settings

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.ui.components.PrimaryButton
import io.github.amahteru.locationspoofer.ui.components.SecretTextField
import io.github.amahteru.locationspoofer.ui.components.SubPage
import io.github.amahteru.locationspoofer.ui.components.isChangedFrom
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.setOpencellidApiToken
import io.github.amahteru.locationspoofer.viewmodel.setWigleApiToken

@Composable
fun EnvTokensScreen(
    viewModel: MainViewModel,
    uiState: AppState,
    onClose: () -> Unit,
) {
    val resources = LocalResources.current
    val wigleToken = rememberTextFieldState(uiState.wigleToken)
    val opencellidToken = rememberTextFieldState(uiState.opencellidToken)

    SubPage(title = stringResource(R.string.env_datasource_tokens_title), onBack = onClose) {
        SecretTextField(
            state = wigleToken,
            label = stringResource(R.string.custom_wigle_token),
            placeholder = stringResource(R.string.custom_wigle_token_hint),
        )
        SecretTextField(
            state = opencellidToken,
            label = stringResource(R.string.custom_opencellid_token),
            placeholder = stringResource(R.string.custom_opencellid_token_hint),
        )
        PrimaryButton(
            text = stringResource(R.string.save),
            onClick = {
                viewModel.setWigleApiToken(wigleToken.text.toString())
                viewModel.setOpencellidApiToken(opencellidToken.text.toString())
                AppSnackbar.show(resources.getString(R.string.save_success))
            },
            enabled =
                wigleToken.isChangedFrom(uiState.wigleToken) ||
                    opencellidToken.isChangedFrom(uiState.opencellidToken),
        )
    }
}
