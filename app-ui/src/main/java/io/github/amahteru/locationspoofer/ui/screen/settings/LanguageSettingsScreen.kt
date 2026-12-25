package io.github.amahteru.locationspoofer.ui.screen.settings

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.SubPage
import io.github.amahteru.locationspoofer.ui.screen.LanguageList
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.getSavedLanguage
import io.github.amahteru.locationspoofer.viewmodel.selectLanguage

@Composable
fun LanguageSettingsScreen(viewModel: MainViewModel, onClose: () -> Unit) {
    SubPage(title = stringResource(R.string.select_language), onBack = onClose) {
        LanguageList(
            selected = viewModel.getSavedLanguage(),
            onSelect = { viewModel.selectLanguage(it) },
        )
    }
}
