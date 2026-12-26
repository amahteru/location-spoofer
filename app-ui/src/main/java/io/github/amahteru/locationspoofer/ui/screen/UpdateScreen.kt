package io.github.amahteru.locationspoofer.ui.screen

import android.app.DownloadManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.ui.BuildConfig
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.viewmodel.UpdateUiState
import io.github.amahteru.locationspoofer.viewmodel.UpdateViewModel

@Composable
fun UpdateScreen(
    updateViewModel: UpdateViewModel,
    onClose: () -> Unit,
) {
    val resources = LocalResources.current
    val uiState by updateViewModel.uiState.collectAsStateWithLifecycle()
    var showTokenDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (uiState.latestBuild == null) {
            updateViewModel.fetchLatestBuild()
        }
    }

    SubPage(title = stringResource(R.string.software_update), onBack = onClose) {
        BuildStatusHero(uiState)
        BuildActions(
            uiState = uiState,
            onCheckAgain = { updateViewModel.fetchLatestBuild() },
            onUpdate = { updateViewModel.startUpdate() },
            onInstall = { updateViewModel.installApk() },
            onCancelDownload = { updateViewModel.cancelDownload() },
            onIgnore = { sha ->
                updateViewModel.ignoreBuild(sha)
                onClose()
            },
        )
        ListSection {
            item { shapes ->
                NavigationItem(
                    shapes = shapes,
                    title = stringResource(R.string.github_token_title),
                    summary =
                        stringResource(
                            if (uiState.hasGithubToken) R.string.github_token_set
                            else R.string.github_token_unset
                        ),
                    onClick = { showTokenDialog = true },
                ) {
                    ShapeBadge(Icons.Rounded.VpnKey)
                }
            }
        }
    }

    if (showTokenDialog) {
        GithubTokenDialog(
            initialToken = updateViewModel.githubToken,
            onDismiss = { showTokenDialog = false },
            onSave = { token ->
                updateViewModel.saveGithubToken(token)
                showTokenDialog = false
                AppSnackbar.show(resources.getString(R.string.save_success))
            },
        )
    }
}

@Composable
private fun GithubTokenDialog(
    initialToken: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var token by remember { mutableStateOf(initialToken) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        icon = { Icon(Icons.Rounded.VpnKey, contentDescription = null) },
        title = { Text(stringResource(R.string.github_token_title)) },
        text = {
            SecretTextField(
                label = stringResource(R.string.github_token_title),
                value = token,
                onValueChange = { token = it },
                placeholder = stringResource(R.string.github_token_hint),
            )
        },
        confirmButton = {
            AppTextButton(
                text = stringResource(R.string.save),
                onClick = { onSave(token) },
                enabled = token.trim() != initialToken,
            )
        },
        dismissButton = {
            AppTextButton(stringResource(R.string.cancel), onDismiss)
        },
    )
}

private enum class BuildStatus {
    Checking,
    Failed,
    Unknown,
    Available,
    Latest,
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BuildStatusHero(uiState: UpdateUiState) {
    val colors = MaterialTheme.colorScheme
    val latestBuild = uiState.latestBuild
    val status =
        when {
            uiState.isLoading -> BuildStatus.Checking
            uiState.error != null -> BuildStatus.Failed
            latestBuild?.isUncomparable == true -> BuildStatus.Unknown
            latestBuild?.hasUpdate == true -> BuildStatus.Available
            else -> BuildStatus.Latest
        }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
    ) {
        Crossfade(
            status == BuildStatus.Checking,
            animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        ) { checking ->
            if (checking) {
                ContainedLoadingIndicator(Modifier.size(96.dp))
            } else {
                ShapeBadge(
                    icon =
                        when (status) {
                            BuildStatus.Failed -> Icons.Rounded.ErrorOutline
                            BuildStatus.Unknown -> Icons.AutoMirrored.Rounded.HelpOutline
                            BuildStatus.Available -> Icons.Rounded.SystemUpdateAlt
                            else -> Icons.Rounded.Check
                        },
                    size = 96.dp,
                    shape =
                        if (status == BuildStatus.Available) MaterialShapes.SoftBurst
                        else MaterialShapes.Cookie9Sided,
                    containerColor =
                        when (status) {
                            BuildStatus.Failed -> colors.errorContainer
                            BuildStatus.Unknown -> colors.secondaryContainer
                            BuildStatus.Available -> colors.primary
                            else -> colors.primaryContainer
                        },
                )
            }
        }
        AnimatedContent(
            targetState = status,
            transitionSpec = AppMotion.crossfade(),
            contentAlignment = Alignment.Center,
            label = "build_status",
        ) { shown ->
            Text(
                text =
                    when (shown) {
                        BuildStatus.Checking -> stringResource(R.string.checking_latest_release)
                        BuildStatus.Failed -> stringResource(R.string.check_failed_network)
                        BuildStatus.Unknown -> stringResource(R.string.build_compare_unknown)
                        BuildStatus.Available ->
                            stringResource(
                                R.string.new_version_found_format,
                                latestBuild?.shortSha.orEmpty(),
                            )
                        BuildStatus.Latest -> stringResource(R.string.already_latest_version)
                    },
                style = MaterialTheme.typography.headlineSmallEmphasized,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = stringResource(R.string.current_version_format, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

private enum class BuildAction {
    Check,
    Download,
    Downloading,
    Install,
}

@Composable
private fun BuildActions(
    uiState: UpdateUiState,
    onCheckAgain: () -> Unit,
    onUpdate: () -> Unit,
    onInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onIgnore: (String) -> Unit,
) {
    val build = uiState.latestBuild?.takeIf { it.hasUpdate || it.isUncomparable }
    val action =
        when {
            uiState.activeDownloadId != null ->
                if (uiState.downloadStatus == DownloadManager.STATUS_SUCCESSFUL) BuildAction.Install
                else BuildAction.Downloading
            build != null -> BuildAction.Download
            else -> BuildAction.Check
        }
    AnimatedContent(
        targetState = action,
        transitionSpec = AppMotion.crossfade(),
        label = "build_action",
    ) { shown ->
        when (shown) {
            BuildAction.Check ->
                PrimaryButton(
                    text = stringResource(R.string.recheck),
                    onClick = onCheckAgain,
                    enabled = !uiState.isLoading,
                    colors = ButtonDefaults.filledTonalButtonColors(),
                )

            BuildAction.Download ->
                ConnectedActions {
                    ConnectedButton(
                        text = stringResource(R.string.ignore),
                        icon = Icons.Rounded.Close,
                        onClick = { build?.let { onIgnore(it.sha) } },
                        position = ConnectedPosition.First,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                        modifier = Modifier.weight(1f),
                    )
                    ConnectedButton(
                        text = stringResource(R.string.download),
                        icon = Icons.Rounded.Download,
                        onClick = onUpdate,
                        position = ConnectedPosition.Last,
                        enabled = !uiState.isResolvingDownload,
                        loading = uiState.isResolvingDownload,
                        modifier = Modifier.weight(1f),
                    )
                }

            BuildAction.Downloading ->
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text =
                                stringResource(
                                    R.string.downloading_progress,
                                    uiState.downloadProgress,
                                ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        AppTextButton(stringResource(R.string.cancel), onCancelDownload)
                    }
                    val progress by
                        animateFloatAsState(
                            uiState.downloadProgress / 100f,
                            WavyProgressIndicatorDefaults.ProgressAnimationSpec,
                        )
                    LinearWavyProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

            BuildAction.Install ->
                PrimaryButton(
                    text = stringResource(R.string.install_new_version),
                    onClick = onInstall,
                )
        }
    }
}
