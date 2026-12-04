package io.github.amahteru.locationspoofer.ui.screen.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.MapEngine
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppTopBar
import io.github.amahteru.locationspoofer.ui.components.NavigationListItem
import io.github.amahteru.locationspoofer.ui.components.SectionTitle
import io.github.amahteru.locationspoofer.ui.screen.LANGUAGES
import io.github.amahteru.locationspoofer.ui.screen.UpdateCheckCard
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.UpdateUiState
import io.github.amahteru.locationspoofer.viewmodel.getSavedLanguage

@Composable
fun SettingsTab(
    viewModel: MainViewModel,
    uiState: AppState,
    bottomBarHeight: Dp,
    updateUiState: UpdateUiState? = null,
    onNavigateToUpdate: () -> Unit = {},
    onNavigateToLanguage: () -> Unit = {},
    onNavigateToMapEngine: () -> Unit = {},
    onNavigateToSignatureAuth: () -> Unit = {},
    onNavigateToRootDiagnostics: () -> Unit = {},
    onNavigateToMotionRealism: () -> Unit = {},
    onNavigateToBackgroundKeepAlive: () -> Unit = {},
    onNavigateToEnvTokens: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {},
) {
    val latestBuild = updateUiState?.latestBuild
    val newVersionName = if (latestBuild?.hasUpdate == true) latestBuild.shortSha else null

    val defaultLangText = stringResource(R.string.default_language)
    val savedLangCode = viewModel.getSavedLanguage()
    val currentLangName =
        remember(savedLangCode, defaultLangText) {
            LANGUAGES.firstOrNull { it.code == savedLangCode }?.nativeName ?: defaultLangText
        }

    val realismLevelNames =
        listOf(
            stringResource(R.string.realism_level_off),
            stringResource(R.string.realism_level_low),
            stringResource(R.string.realism_level_medium),
            stringResource(R.string.realism_level_high),
        )
    val currentRealismLevelName =
        realismLevelNames.getOrNull(uiState.realismLevel) ?: realismLevelNames[2]

    val autoText = stringResource(R.string.map_engine_auto)
    val amapText = stringResource(R.string.map_engine_amap)
    val baiduText = stringResource(R.string.map_engine_baidu)
    val googleText = stringResource(R.string.map_engine_google)
    val currentEngineName =
        remember(uiState.mapEngine, autoText, amapText, baiduText, googleText) {
            when (uiState.mapEngine) {
                MapEngine.AUTO -> autoText
                MapEngine.AMAP -> amapText
                MapEngine.BAIDU -> baiduText
                MapEngine.GOOGLE -> googleText
            }
        }

    val groups =
        listOf(
            SettingsGroup(
                title = stringResource(R.string.settings_group_general),
                entries =
                    listOf(
                        SettingsEntry(
                            Icons.Rounded.Language,
                            stringResource(R.string.select_language),
                            onNavigateToLanguage,
                            currentLangName,
                        ),
                        SettingsEntry(
                            Icons.Rounded.Map,
                            stringResource(R.string.map_config),
                            onNavigateToMapEngine,
                            currentEngineName,
                        ),
                        SettingsEntry(
                            Icons.AutoMirrored.Rounded.DirectionsWalk,
                            stringResource(R.string.motion_realism_title),
                            onNavigateToMotionRealism,
                            currentRealismLevelName,
                        ),
                    ),
            ),
            SettingsGroup(
                title = stringResource(R.string.permission_group_environment),
                entries =
                    listOf(
                        SettingsEntry(
                            Icons.Rounded.Shield,
                            stringResource(R.string.root_solution_title),
                            onNavigateToRootDiagnostics,
                        ),
                        SettingsEntry(
                            Icons.Rounded.BatteryChargingFull,
                            stringResource(R.string.background_keep_alive_title),
                            onNavigateToBackgroundKeepAlive,
                        ),
                        SettingsEntry(
                            Icons.Rounded.VpnKey,
                            stringResource(R.string.env_datasource_tokens_title),
                            onNavigateToEnvTokens,
                        ),
                        SettingsEntry(
                            Icons.Rounded.Security,
                            stringResource(R.string.env_and_signature),
                            onNavigateToSignatureAuth,
                        ),
                    ),
            ),
            SettingsGroup(
                title = stringResource(R.string.settings_group_app),
                entries =
                    listOf(
                        SettingsEntry(
                            Icons.Rounded.SystemUpdateAlt,
                            stringResource(R.string.check_updates),
                            onNavigateToUpdate,
                        ),
                        SettingsEntry(
                            Icons.Rounded.Info,
                            stringResource(R.string.about_title),
                            onNavigateToAbout,
                        ),
                    ),
            ),
        )

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        AppTopBar(title = stringResource(R.string.tab_info))

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = AppSpacing.lg),
            contentPadding = PaddingValues(bottom = bottomBarHeight + AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            if (newVersionName != null) {
                item {
                    UpdateCheckCard(
                        newVersionName = newVersionName,
                        onCheckClick = onNavigateToUpdate,
                    )
                }
            }

            groups.forEach { group ->
                item {
                    SectionTitle(group.title)
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth(), colors = AppDefaults.cardColors()) {
                        group.entries.forEach { entry ->
                            NavigationListItem(
                                icon = entry.icon,
                                title = entry.title,
                                summary = entry.summary,
                                trailing = entry.trailing,
                                onClick = entry.onClick,
                            )
                        }
                    }
                }
            }
        }
    }
}

private class SettingsGroup(
    val title: String,
    val entries: List<SettingsEntry>,
)

private class SettingsEntry(
    val icon: ImageVector,
    val title: String,
    val onClick: () -> Unit,
    val summary: String? = null,
    val trailing: (@Composable () -> Unit)? = null,
)
