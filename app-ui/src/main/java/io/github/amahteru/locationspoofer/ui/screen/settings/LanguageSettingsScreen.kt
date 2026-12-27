package io.github.amahteru.locationspoofer.ui.screen.settings

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.SubPage
import io.github.amahteru.locationspoofer.ui.screen.LanguageList
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.getSavedLanguage
import io.github.amahteru.locationspoofer.viewmodel.selectLanguage

@Composable
fun LanguageSettingsScreen(viewModel: MainViewModel, onClose: () -> Unit) {
    var selected by
        remember(LocalConfiguration.current) { mutableStateOf(viewModel.getSavedLanguage()) }

    SubPage(title = stringResource(R.string.select_language), onBack = onClose) {
        LanguageList(
            selected = selected,
            onSelect = {
                viewModel.selectLanguage(it)
                selected = it
            },
        )
    }
}
