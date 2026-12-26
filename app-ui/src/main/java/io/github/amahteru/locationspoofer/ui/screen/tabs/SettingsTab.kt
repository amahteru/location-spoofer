package io.github.amahteru.locationspoofer.ui.screen.tabs

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.graphics.shapes.RoundedPolygon
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.MapEngine
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.LargeTitlePage
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.NavigationItem
import io.github.amahteru.locationspoofer.ui.components.ShapeBadge
import io.github.amahteru.locationspoofer.ui.screen.LANGUAGES
import io.github.amahteru.locationspoofer.ui.screen.MainSubScreen
import io.github.amahteru.locationspoofer.ui.screen.UpdateCheckCard
import io.github.amahteru.locationspoofer.ui.theme.ExpandVisibility
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.UpdateUiState
import io.github.amahteru.locationspoofer.viewmodel.getSavedLanguage
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsTab(
    viewModel: MainViewModel,
    uiState: AppState,
    updateUiState: UpdateUiState,
    bottomBarHeight: Dp,
    scrollToTop: Flow<Unit>,
    onNavigate: (MainSubScreen) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val savedLanguage = viewModel.getSavedLanguage()
    val languageName =
        LANGUAGES.firstOrNull { it.code == savedLanguage }?.nativeName
            ?: stringResource(R.string.default_language)
    val realismName =
        stringResource(
            when (uiState.realismLevel) {
                0 -> R.string.realism_level_off
                1 -> R.string.realism_level_low
                3 -> R.string.realism_level_high
                else -> R.string.realism_level_medium
            }
        )
    val engineName =
        stringResource(
            when (uiState.mapEngine) {
                MapEngine.AUTO -> R.string.map_engine_auto
                MapEngine.AMAP -> R.string.map_engine_amap
                MapEngine.BAIDU -> R.string.map_engine_baidu
                MapEngine.GOOGLE -> R.string.map_engine_google
            }
        )

    LargeTitlePage(
        title = stringResource(R.string.tab_info),
        bottomPadding = bottomBarHeight,
        scrollToTop = scrollToTop,
    ) {
        val newBuild = updateUiState.latestBuild?.takeIf { it.hasUpdate }
        ExpandVisibility(visible = newBuild != null) {
            newBuild?.let { build ->
                UpdateCheckCard(build.shortSha) { onNavigate(MainSubScreen.Update) }
            }
        }
        SettingsSection(
            title = stringResource(R.string.settings_group_general),
            badgeShape = MaterialShapes.Cookie7Sided,
            badgeColor = colors.primaryContainer,
            onNavigate = onNavigate,
            SettingsEntry(
                MainSubScreen.LanguageSettings,
                Icons.Rounded.Language,
                R.string.select_language,
                languageName,
            ),
            SettingsEntry(
                MainSubScreen.MapEngineSettings,
                Icons.Rounded.Map,
                R.string.map_config,
                engineName,
            ),
            SettingsEntry(
                MainSubScreen.MotionRealism,
                Icons.AutoMirrored.Rounded.DirectionsWalk,
                R.string.motion_realism_title,
                realismName,
            ),
        )
        SettingsSection(
            title = stringResource(R.string.permission_group_environment),
            badgeShape = MaterialShapes.Clover4Leaf,
            badgeColor = colors.tertiaryContainer,
            onNavigate = onNavigate,
            SettingsEntry(
                MainSubScreen.RootDiagnostics,
                Icons.Rounded.Shield,
                R.string.root_solution_title,
            ),
            SettingsEntry(
                MainSubScreen.BackgroundKeepAlive,
                Icons.Rounded.BatteryChargingFull,
                R.string.background_keep_alive_title,
            ),
            SettingsEntry(
                MainSubScreen.EnvTokens,
                Icons.Rounded.VpnKey,
                R.string.env_datasource_tokens_title,
            ),
            SettingsEntry(
                MainSubScreen.SignatureAuth,
                Icons.Rounded.Security,
                R.string.env_and_signature,
            ),
        )
        SettingsSection(
            title = stringResource(R.string.settings_group_app),
            badgeShape = MaterialShapes.Sunny,
            badgeColor = colors.secondaryContainer,
            onNavigate = onNavigate,
            SettingsEntry(
                MainSubScreen.Update,
                Icons.Rounded.SystemUpdateAlt,
                R.string.software_update,
            ),
            SettingsEntry(MainSubScreen.About, Icons.Rounded.Info, R.string.about_title),
        )
    }
}

private class SettingsEntry(
    val screen: MainSubScreen,
    val icon: ImageVector,
    @StringRes val title: Int,
    val summary: String? = null,
)

@Composable
private fun SettingsSection(
    title: String,
    badgeShape: RoundedPolygon,
    badgeColor: Color,
    onNavigate: (MainSubScreen) -> Unit,
    vararg entries: SettingsEntry,
) {
    ListSection(title = title) {
        entries.forEach { entry ->
            item { shapes ->
                NavigationItem(
                    shapes = shapes,
                    title = stringResource(entry.title),
                    onClick = { onNavigate(entry.screen) },
                    summary = entry.summary,
                ) {
                    ShapeBadge(entry.icon, shape = badgeShape, containerColor = badgeColor)
                }
            }
        }
    }
}
