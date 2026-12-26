package io.github.amahteru.locationspoofer.ui.screen.settings

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.NavigationItem
import io.github.amahteru.locationspoofer.ui.components.ShapeBadge
import io.github.amahteru.locationspoofer.ui.components.SubPage
import io.github.amahteru.locationspoofer.viewmodel.*

@Composable
fun RootDiagnosticsScreen(
    viewModel: MainViewModel,
    uiState: AppState,
    onClose: () -> Unit,
) {
    val resources = LocalResources.current

    SubPage(title = stringResource(R.string.root_solution_title), onBack = onClose) {
        ListSection {
            item { shapes ->
                RunnableItem(
                    shapes = shapes,
                    icon = Icons.Rounded.VerifiedUser,
                    title = stringResource(R.string.test_root_setup_title),
                    summary = stringResource(R.string.test_root_setup_desc),
                    running = uiState.isTestingRootSetup,
                    onRun = { viewModel.testRootSetup() },
                )
            }
            item { shapes ->
                RunnableItem(
                    shapes = shapes,
                    icon = Icons.Rounded.RestartAlt,
                    title = stringResource(R.string.restart_hooked_apps_title),
                    summary = stringResource(R.string.restart_hooked_apps_desc),
                    running = uiState.isRestartingHookedApps,
                    onRun = { viewModel.requestRestartHookedApps() },
                )
            }
        }
    }

    val testResult = uiState.rootSetupTestResult
    if (testResult != null) {
        RootSetupTestResultDialog(
            result = testResult,
            onDismiss = { viewModel.dismissRootSetupTestResult() },
        )
    }

    val appsToRestart = uiState.hookedAppsToRestart
    if (appsToRestart != null) {
        RestartHookedAppsConfirmDialog(
            apps = appsToRestart,
            onDismiss = { viewModel.dismissRestartHookedAppsDialog() },
            onConfirm = {
                viewModel.confirmRestartHookedApps { count ->
                    AppSnackbar.show(
                        resources.getQuantityString(
                            R.plurals.restart_hooked_apps_done,
                            count,
                            count,
                        )
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RunnableItem(
    shapes: ListItemShapes,
    icon: ImageVector,
    title: String,
    summary: String,
    running: Boolean,
    onRun: () -> Unit,
) {
    NavigationItem(
        shapes = shapes,
        title = title,
        summary = summary,
        onClick = { if (!running) onRun() },
        trailing = {
            Crossfade(
                running,
                animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
            ) {
                if (it) LoadingIndicator(Modifier.size(32.dp)) else Spacer(Modifier.size(32.dp))
            }
        },
    ) {
        ShapeBadge(icon)
    }
}
