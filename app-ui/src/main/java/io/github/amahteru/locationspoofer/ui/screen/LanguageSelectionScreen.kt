package io.github.amahteru.locationspoofer.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.PageHero
import io.github.amahteru.locationspoofer.ui.components.PrimaryButton
import io.github.amahteru.locationspoofer.ui.components.RadioItem
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.selectLanguage

data class LanguageOption(val name: String, val code: String, val nativeName: String)

val LANGUAGES =
    listOf(
        LanguageOption("英语", "en", "English"),
        LanguageOption("Chinese", "zh", "简体中文"),
    )

@Composable
fun LanguageSelectionScreen(viewModel: MainViewModel) {
    val systemLocale = LocalLocale.current.platformLocale.language

    val defaultLang =
        when {
            systemLocale.startsWith("zh") -> "zh"
            else -> "en"
        }

    var selectedLang by remember { mutableStateOf(defaultLang) }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .safeDrawingPadding()
                .padding(
                    start = AppSpacing.lg,
                    top = AppSpacing.xl,
                    end = AppSpacing.lg,
                    bottom = AppSpacing.md,
                )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xl, Alignment.CenterVertically),
        ) {
            PageHero(Icons.Rounded.Language, "Select Language / 选择语言")
            LanguageList(selected = selectedLang, onSelect = { selectedLang = it })
        }

        PrimaryButton(
            text = if (selectedLang == "zh") "继续" else "Continue",
            onClick = { viewModel.selectLanguage(selectedLang) },
        )
    }
}

@Composable
fun LanguageList(selected: String?, onSelect: (String) -> Unit) {
    ListSection(modifier = Modifier.selectableGroup()) {
        LANGUAGES.forEach { lang ->
            item { shapes ->
                RadioItem(
                    shapes = shapes,
                    selected = selected == lang.code,
                    onSelect = { onSelect(lang.code) },
                    supporting = { Text(lang.name) },
                ) {
                    Text(lang.nativeName)
                }
            }
        }
    }
}
