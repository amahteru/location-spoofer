package io.github.amahteru.locationspoofer.ui.screen

import androidx.activity.compose.BackHandler
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.RoutePlanStage
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.screen.settings.*
import io.github.amahteru.locationspoofer.ui.screen.tabs.FeaturesTab
import io.github.amahteru.locationspoofer.ui.screen.tabs.MapTab
import io.github.amahteru.locationspoofer.ui.screen.tabs.SettingsTab
import io.github.amahteru.locationspoofer.ui.theme.AppMotion.cover
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.UpdateViewModel
import io.github.amahteru.locationspoofer.viewmodel.confirmMapPoint
import io.github.amahteru.locationspoofer.viewmodel.previewMapPoint
import io.github.amahteru.locationspoofer.viewmodel.setMapType
import org.koin.androidx.compose.koinViewModel

enum class BottomTab(
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    @StringRes val label: Int,
) {
    Location(Icons.Rounded.LocationSearching, Icons.Rounded.MyLocation, R.string.tab_location),
    Route(Icons.Outlined.Route, Icons.Rounded.Route, R.string.tab_route),
    Features(Icons.Outlined.Extension, Icons.Rounded.Extension, R.string.tab_features),
    Settings(Icons.Outlined.Settings, Icons.Rounded.Settings, R.string.tab_info);

    val usesMap
        get() = this == Location || this == Route
}

enum class MainSubScreen {
    None,
    ScannerMap,
    ManageData,
    Update,
    LanguageSettings,
    MapEngineSettings,
    SignatureAuth,
    RootDiagnostics,
    MotionRealism,
    BackgroundKeepAlive,
    EnvTokens,
    About,
    Licenses,
}

@Composable
fun MainScaffoldScreen(
    viewModel: MainViewModel,
    uiState: AppState,
    @RawRes librariesRes: Int,
) {
    val motionScheme = MaterialTheme.motionScheme
    var selectedTab by remember { mutableStateOf(BottomTab.Location) }
    val subScreens = remember { mutableStateListOf(MainSubScreen.None) }
    val currentSubScreen = subScreens.last()
    val openSubScreen = { screen: MainSubScreen ->
        if (screen !in subScreens) subScreens += screen
    }
    val pageStates = rememberSaveableStateHolder()
    val closeSubScreen = {
        if (subScreens.size > 1) pageStates.removeState(subScreens.removeAt(subScreens.lastIndex))
    }
    var mapController by remember { mutableStateOf<AppMapController?>(null) }
    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val updateViewModel: UpdateViewModel = koinViewModel()

    val updateUiState by updateViewModel.uiState.collectAsStateWithLifecycle()
    var hasAutoCheckedUpdates by remember { mutableStateOf(false) }
    var showStartupUpdateDialog by remember { mutableStateOf(false) }
    val latestBuild = updateUiState.latestBuild

    LaunchedEffect(Unit) {
        updateViewModel.fetchLatestBuild()
    }

    LaunchedEffect(latestBuild, updateUiState.isLoading) {
        if (!hasAutoCheckedUpdates && !updateUiState.isLoading && latestBuild != null) {
            if (latestBuild.hasUpdate && latestBuild.sha != updateViewModel.getIgnoredSha()) {
                showStartupUpdateDialog = true
            }
            hasAutoCheckedUpdates = true
        }
    }

    var mapEngineOnScreen by remember { mutableStateOf(uiState.mapEngine) }
    LaunchedEffect(currentSubScreen, uiState.mapEngine) {
        if (currentSubScreen == MainSubScreen.None) mapEngineOnScreen = uiState.mapEngine
    }

    BackHandler(
        enabled = currentSubScreen == MainSubScreen.None && selectedTab != BottomTab.Location
    ) {
        selectedTab = BottomTab.Location
    }

    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = {
                val inset by
                    animateDpAsState(AppSnackbar.bottomInset, motionScheme.defaultSpatialSpec())
                AppSnackbar.Host(Modifier.padding(bottom = inset.coerceAtLeast(0.dp)))
            },
            bottomBar = {
                ShortNavigationBar {
                    BottomTab.entries.forEach { tab ->
                        ShortNavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = {
                                Icon(
                                    if (selectedTab == tab) tab.selectedIcon else tab.icon,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(tab.label), maxLines = 1) },
                        )
                    }
                }
            },
        ) { paddingValues ->
            Box(modifier = Modifier.fillMaxSize()) {
                AppMapView(
                    mapEngine = mapEngineOnScreen,
                    initialCamera = uiState.mapCamera(15f),
                    onMapReady = { controller ->
                        mapController = controller
                        controller.setMapType(uiState.mapType)

                        controller.setOnCameraChangeListener { lat, lng ->
                            if (currentSelectedTab == BottomTab.Location)
                                viewModel.confirmMapPoint(lat, lng)
                        }
                        controller.setOnCameraMoveListener { lat, lng ->
                            if (currentSelectedTab == BottomTab.Location)
                                viewModel.previewMapPoint(lat, lng)
                        }
                    },
                )

                val routeStage = uiState.routePlanStage
                MapCenterPin(
                    when {
                        selectedTab == BottomTab.Location -> Icons.Rounded.LocationOn
                        selectedTab == BottomTab.Route &&
                            (routeStage == RoutePlanStage.IDLE ||
                                routeStage == RoutePlanStage.SELECTING) ->
                            Icons.Rounded.AddLocationAlt
                        else -> null
                    }
                ) {
                    if (it == Icons.Rounded.LocationOn && uiState.isSpoofingActive)
                        MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.primary
                }

                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        cover(
                            fadeIn(motionScheme.slowEffectsSpec()),
                            fadeOut(motionScheme.slowEffectsSpec()),
                            initialState.ordinal,
                            targetState.ordinal,
                        )
                    },
                    contentKey = { if (it.usesMap) BottomTab.Location else it },
                ) { tab ->
                    when (tab) {
                        BottomTab.Location,
                        BottomTab.Route ->
                            MapTab(
                                tab = tab,
                                viewModel = viewModel,
                                uiState = uiState,
                                mapController = mapController,
                                bottomBarHeight = paddingValues.calculateBottomPadding(),
                                backEnabled = currentSubScreen == MainSubScreen.None,
                                onTabChange = { selectedTab = it },
                            )

                        BottomTab.Features ->
                            TransitionPage {
                                FeaturesTab(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    bottomBarHeight = paddingValues.calculateBottomPadding(),
                                    onNavigate = openSubScreen,
                                )
                            }

                        BottomTab.Settings ->
                            TransitionPage {
                                SettingsTab(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    updateUiState = updateUiState,
                                    bottomBarHeight = paddingValues.calculateBottomPadding(),
                                    onNavigate = openSubScreen,
                                )
                            }
                    }
                }
            }
        }

        BackHandler(enabled = currentSubScreen != MainSubScreen.None, onBack = closeSubScreen)
        AnimatedContent(
            targetState = subScreens.toList(),
            modifier =
                Modifier.zIndex(if (currentSubScreen == MainSubScreen.None) -1f else 0f)
                    .renderInSharedTransitionScopeOverlay {
                        currentSubScreen == MainSubScreen.None
                    },
            transitionSpec = {
                cover(
                    fadeIn(motionScheme.slowEffectsSpec()) +
                        slideInHorizontally(motionScheme.slowSpatialSpec()) { it / 10 },
                    fadeOut(motionScheme.slowEffectsSpec()) +
                        slideOutHorizontally(motionScheme.slowSpatialSpec()) { it / 10 },
                    initialState.size,
                    targetState.size,
                )
            },
            contentKey = { it.last() },
        ) { stack ->
            val screen = stack.last()
            pageStates.SaveableStateProvider(screen) {
                if (screen == MainSubScreen.None) Spacer(Modifier.fillMaxSize())
                else
                    TransitionPage {
                        when (screen) {
                            MainSubScreen.ScannerMap ->
                                ScannerMapScreen(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onClose = closeSubScreen,
                                )

                            MainSubScreen.ManageData ->
                                ManageDataScreen(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onClose = closeSubScreen,
                                )

                            MainSubScreen.Update ->
                                UpdateScreen(
                                    updateViewModel = updateViewModel,
                                    onClose = closeSubScreen,
                                )

                            MainSubScreen.LanguageSettings ->
                                LanguageSettingsScreen(viewModel, onClose = closeSubScreen)

                            MainSubScreen.MapEngineSettings ->
                                MapEngineSettingsScreen(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onClose = closeSubScreen,
                                )

                            MainSubScreen.SignatureAuth ->
                                SignatureAuthScreen(uiState, onClose = closeSubScreen)

                            MainSubScreen.RootDiagnostics ->
                                RootDiagnosticsScreen(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onClose = closeSubScreen,
                                )

                            MainSubScreen.MotionRealism ->
                                MotionRealismScreen(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onClose = closeSubScreen,
                                )

                            MainSubScreen.BackgroundKeepAlive ->
                                BackgroundKeepAliveScreen(onClose = closeSubScreen)

                            MainSubScreen.EnvTokens ->
                                EnvTokensScreen(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onClose = closeSubScreen,
                                )

                            MainSubScreen.About ->
                                AboutScreen(
                                    onOpenLicenses = { openSubScreen(MainSubScreen.Licenses) },
                                    onClose = closeSubScreen,
                                )

                            MainSubScreen.Licenses ->
                                LicensesScreen(
                                    librariesRes = librariesRes,
                                    onClose = closeSubScreen,
                                )

                            MainSubScreen.None -> Unit
                        }
                    }
            }
        }

        if (showStartupUpdateDialog && latestBuild != null) {
            StartupUpdateDialog(
                latestBuild = latestBuild,
                onDismiss = { showStartupUpdateDialog = false },
                onNavigateToUpdate = {
                    showStartupUpdateDialog = false
                    openSubScreen(MainSubScreen.Update)
                },
                onIgnore = { sha ->
                    updateViewModel.ignoreBuild(sha)
                    showStartupUpdateDialog = false
                },
            )
        }
    }
}
