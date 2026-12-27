package io.github.amahteru.locationspoofer.ui.screen

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.AppButton
import io.github.amahteru.locationspoofer.ui.components.AppSnackbar
import io.github.amahteru.locationspoofer.ui.components.ListSection
import io.github.amahteru.locationspoofer.ui.components.PageHero
import io.github.amahteru.locationspoofer.ui.components.PrimaryButton
import io.github.amahteru.locationspoofer.ui.components.ShapeBadge
import io.github.amahteru.locationspoofer.ui.theme.AppDefaults
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.completePermissionSetup
import io.github.amahteru.locationspoofer.viewmodel.recheckRootAccess

private enum class AppPermission(
    val icon: ImageVector,
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val runtime: List<String> = emptyList(),
) {
    Location(
        Icons.Rounded.LocationOn,
        R.string.perm_location_title,
        R.string.perm_location_desc,
        listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ),
    ),
    Notification(
        Icons.Rounded.Notifications,
        R.string.perm_notification_title,
        R.string.perm_notification_desc,
        listOf(Manifest.permission.POST_NOTIFICATIONS),
    ),
    Nearby(
        Icons.Rounded.Bluetooth,
        R.string.perm_nearby_title,
        R.string.perm_nearby_desc,
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT),
    ),
    Phone(
        Icons.Rounded.Phone,
        R.string.perm_phone_title,
        R.string.perm_phone_desc,
        listOf(Manifest.permission.READ_PHONE_STATE),
    ),
    BackgroundLocation(
        Icons.Rounded.MyLocation,
        R.string.perm_background_location_title,
        R.string.perm_background_location_desc,
        listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
    ),
    Overlay(
        Icons.Rounded.Gamepad,
        R.string.perm_overlay_title,
        R.string.perm_overlay_desc,
    ),
    Battery(
        Icons.Rounded.BatteryChargingFull,
        R.string.ignore_battery_optimizations_title,
        R.string.ignore_battery_optimizations_desc,
    );

    fun isGranted(context: Context): Boolean =
        when (this) {
            Overlay -> Settings.canDrawOverlays(context)
            Battery ->
                (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
                    ?.isIgnoringBatteryOptimizations(context.packageName) == true
            else ->
                runtime.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        }
}

private val CORE_PERMISSIONS = listOf(AppPermission.Location, AppPermission.Notification)
private val OPTIONAL_PERMISSIONS =
    listOf(
        AppPermission.Nearby,
        AppPermission.Phone,
        AppPermission.BackgroundLocation,
        AppPermission.Overlay,
        AppPermission.Battery,
    )

@Composable
fun PermissionSetupScreen(viewModel: MainViewModel, uiState: AppState) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val environmentReady = uiState.hasRootAccess && uiState.isLSPosedActive
    var checkingRoot by remember { mutableStateOf(false) }
    val activity = LocalActivity.current

    fun snapshot() = AppPermission.entries.filter { it.isGranted(context) }.toSet()

    var granted by remember { mutableStateOf(snapshot()) }
    var requested by rememberSaveable { mutableStateOf(emptySet<String>()) }

    LifecycleResumeEffect(Unit) {
        granted = snapshot()
        onPauseOrDispose {}
    }

    val runtimeLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            granted = snapshot()
        }

    fun openSettings(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:${context.packageName}".toUri(),
                )
            )
        }
    }

    fun isBlocked(permission: AppPermission): Boolean =
        permission.runtime.isNotEmpty() &&
            permission.name in requested &&
            permission.runtime.none { activity?.shouldShowRequestPermissionRationale(it) == true }

    fun request(permission: AppPermission) {
        when {
            permission == AppPermission.Overlay ->
                openSettings(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        "package:${context.packageName}".toUri(),
                    )
                )
            permission == AppPermission.Battery ->
                openSettings(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        "package:${context.packageName}".toUri(),
                    )
                )
            isBlocked(permission) ->
                openSettings(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        "package:${context.packageName}".toUri(),
                    )
                )
            else -> {
                requested = requested + permission.name
                runtimeLauncher.launch(permission.runtime.toTypedArray())
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { AppSnackbar.Host() },
        bottomBar = {
            PrimaryButton(
                text = stringResource(R.string.permission_continue),
                onClick = { viewModel.completePermissionSetup() },
                enabled = environmentReady,
                modifier =
                    Modifier.navigationBarsPadding()
                        .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            PageHero(Icons.Rounded.Shield, stringResource(R.string.permission_setup_title))

            EnvironmentGroup(
                hasRoot = uiState.hasRootAccess,
                isLSPosedActive = uiState.isLSPosedActive,
                checkingRoot = checkingRoot,
                onCheckRoot = {
                    checkingRoot = true
                    viewModel.recheckRootAccess { root ->
                        checkingRoot = false
                        if (!root) {
                            AppSnackbar.show(
                                resources.getString(R.string.env_root_denied),
                                long = true,
                            )
                        }
                    }
                },
                onRestart = {
                    val launch =
                        context.packageManager.getLaunchIntentForPackage(context.packageName)
                    if (launch?.component != null) {
                        context.startActivity(Intent.makeRestartActivityTask(launch.component))
                        Runtime.getRuntime().exit(0)
                    }
                },
            )
            PermissionGroup(
                title = stringResource(R.string.permission_group_core),
                permissions = CORE_PERMISSIONS,
                granted = granted,
                isBlocked = ::isBlocked,
                onRequest = ::request,
            )
            PermissionGroup(
                title = stringResource(R.string.permission_group_optional),
                permissions = OPTIONAL_PERMISSIONS,
                granted = granted,
                isBlocked = ::isBlocked,
                onRequest = ::request,
            )
        }
    }
}

@Composable
private fun EnvironmentGroup(
    hasRoot: Boolean,
    isLSPosedActive: Boolean,
    checkingRoot: Boolean,
    onCheckRoot: () -> Unit,
    onRestart: () -> Unit,
) {
    ListSection(title = stringResource(R.string.permission_group_environment)) {
        item { shapes ->
            SetupItem(
                shapes = shapes,
                icon = Icons.Rounded.Tag,
                title = stringResource(R.string.env_root_title),
                description = stringResource(R.string.env_root_desc),
                done = hasRoot,
                actionText = stringResource(R.string.env_check),
                enabled = !checkingRoot,
                onAction = onCheckRoot,
            )
        }
        item { shapes ->
            SetupItem(
                shapes = shapes,
                icon = Icons.Rounded.Extension,
                title = stringResource(R.string.env_lsposed_title),
                description = stringResource(R.string.env_lsposed_desc),
                done = isLSPosedActive,
                actionText = stringResource(R.string.env_restart),
                onAction = onRestart,
            )
        }
    }
}

@Composable
private fun PermissionGroup(
    title: String,
    permissions: List<AppPermission>,
    granted: Set<AppPermission>,
    isBlocked: (AppPermission) -> Boolean,
    onRequest: (AppPermission) -> Unit,
) {
    ListSection(title = title) {
        permissions.forEach { permission ->
            item { shapes ->
                val enabled =
                    permission != AppPermission.BackgroundLocation ||
                        AppPermission.Location in granted
                SetupItem(
                    shapes = shapes,
                    icon = permission.icon,
                    title = stringResource(permission.titleRes),
                    description =
                        stringResource(
                            if (enabled) permission.descRes
                            else R.string.perm_background_location_requires
                        ),
                    done = permission in granted,
                    actionText =
                        stringResource(
                            if (isBlocked(permission)) R.string.go_to_settings
                            else R.string.permission_allow
                        ),
                    enabled = enabled,
                    onAction = { onRequest(permission) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetupItem(
    shapes: ListItemShapes,
    icon: ImageVector,
    title: String,
    description: String,
    done: Boolean,
    actionText: String,
    onAction: () -> Unit,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme
    SegmentedListItem(
        shapes = shapes,
        leadingContent = {
            ShapeBadge(
                icon = icon,
                shape = if (done) MaterialShapes.Sunny else MaterialShapes.Cookie7Sided,
                containerColor = if (done) colors.primaryContainer else colors.secondaryContainer,
            )
        },
        supportingContent = { Text(description) },
        trailingContent = {
            AnimatedContent(
                targetState = done,
                transitionSpec = {
                    fadeIn(motionScheme.defaultEffectsSpec()) +
                        scaleIn(motionScheme.defaultSpatialSpec(), initialScale = 0.6f) togetherWith
                        fadeOut(motionScheme.fastEffectsSpec()) +
                            scaleOut(motionScheme.fastSpatialSpec())
                },
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (it) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.permission_granted),
                        tint = colors.primary,
                    )
                } else {
                    AppButton(
                        text = actionText,
                        onClick = onAction,
                        enabled = enabled,
                        colors = ButtonDefaults.filledTonalButtonColors(),
                    )
                }
            }
        },
        colors = AppDefaults.listItemColors(),
    ) {
        Text(title)
    }
}
