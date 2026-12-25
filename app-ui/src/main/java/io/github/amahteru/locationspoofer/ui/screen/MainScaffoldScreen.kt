package io.github.amahteru.locationspoofer.ui.screen

import androidx.activity.compose.BackHandler
import androidx.annotation.RawRes
import androidx.compose.animation.*
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.data.model.RoutePlanStage
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.components.*
import io.github.amahteru.locationspoofer.ui.screen.settings.*
import io.github.amahteru.locationspoofer.ui.screen.spoofing.SpoofingIntent
import io.github.amahteru.locationspoofer.ui.screen.tabs.FeaturesTab
import io.github.amahteru.locationspoofer.ui.screen.tabs.LocationTab
import io.github.amahteru.locationspoofer.ui.screen.tabs.RouteTab
import io.github.amahteru.locationspoofer.ui.screen.tabs.SettingsTab
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.UpdateViewModel
import io.github.amahteru.locationspoofer.viewmodel.handleSpoofingIntent
import org.koin.androidx.compose.koinViewModel

enum class BottomTab(val icon: ImageVector) {
    Location(Icons.Rounded.MyLocation),
    Route(Icons.Rounded.Route),
    Features(Icons.Rounded.Extension),
    Settings(Icons.Rounded.Settings);

    @Composable
    fun getLabel(): String {
        return when (this) {
            Location -> stringResource(R.string.tab_location)
            Route -> stringResource(R.string.tab_route)
            Features -> stringResource(R.string.tab_features)
            Settings -> stringResource(R.string.tab_info)
        }
    }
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
    val pageCount = BottomTab.entries.size
    val motionScheme = MaterialTheme.motionScheme
    var selectedTab by remember { mutableIntStateOf(BottomTab.Location.ordinal) }
    var currentSubScreen by remember { mutableStateOf(MainSubScreen.None) }
    var activeSubScreen by remember { mutableStateOf(MainSubScreen.None) }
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

    LaunchedEffect(currentSubScreen) {
        if (currentSubScreen != MainSubScreen.None) {
            activeSubScreen = currentSubScreen
        }
    }

    var mapEngineOnScreen by remember { mutableStateOf(uiState.mapEngine) }
    LaunchedEffect(currentSubScreen, uiState.mapEngine) {
        if (currentSubScreen == MainSubScreen.None) mapEngineOnScreen = uiState.mapEngine
    }

    BackHandler(
        enabled =
            currentSubScreen == MainSubScreen.None && selectedTab != BottomTab.Location.ordinal
    ) {
        selectedTab = BottomTab.Location.ordinal
    }

    LaunchedEffect(selectedTab, mapController, uiState.mapType) {
        if (selectedTab == BottomTab.Location.ordinal) {
            mapController?.clear()
            mapController?.setMapType(uiState.mapType)
        }
    }

    LaunchedEffect(selectedTab) {
        val map = mapController ?: return@LaunchedEffect
        if (selectedTab != BottomTab.Location.ordinal) return@LaunchedEffect
        if (uiState.isSpoofingActive) {
            val lat = uiState.latitudeInput.toDoubleOrNull()
            val lng = uiState.longitudeInput.toDoubleOrNull()
            if (lat != null && lng != null) map.animateCamera(lat, lng)
        } else {
            val lat = map.cameraTargetLat
            val lng = map.cameraTargetLng
            if (lat != null && lng != null)
                viewModel.handleSpoofingIntent(SpoofingIntent.ConfirmMapPoint(lat, lng))
        }
    }

    val selectPage: (Int) -> Unit = { index ->
        selectedTab = index.coerceIn(0, pageCount - 1)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = {
                AppSnackbar.Host(Modifier.padding(bottom = AppSnackbar.bottomInset))
            },
            bottomBar = {
                ShortNavigationBar {
                    BottomTab.entries.forEachIndexed { index, tab ->
                        val label = tab.getLabel()
                        ShortNavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectPage(index) },
                            icon = { Icon(imageVector = tab.icon, contentDescription = null) },
                            label = { Text(text = label, maxLines = 1) },
                        )
                    }
                }
            },
        ) { paddingValues ->
            Box(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AppMapView(
                        modifier = Modifier.fillMaxSize(),
                        mapEngine = mapEngineOnScreen,
                        initialCamera =
                            MapCamera(
                                uiState.latitudeInput.toDoubleOrNull() ?: 39.9042,
                                uiState.longitudeInput.toDoubleOrNull() ?: 116.4074,
                                15f,
                            ),
                        onMapReady = { controller ->
                            mapController = controller
                            controller.disableUiControls()
                            controller.setMapType(uiState.mapType)

                            controller.setOnCameraChangeListener { lat, lng ->
                                if (currentSelectedTab == BottomTab.Location.ordinal) {
                                    viewModel.handleSpoofingIntent(
                                        SpoofingIntent.ConfirmMapPoint(
                                            lat,
                                            lng,
                                        )
                                    )
                                }
                            }
                            controller.setOnCameraMoveListener { lat, lng ->
                                if (currentSelectedTab == BottomTab.Location.ordinal) {
                                    viewModel.handleSpoofingIntent(
                                        SpoofingIntent.MapPointMoved(
                                            lat,
                                            lng,
                                        )
                                    )
                                }
                            }
                        },
                    )

                    val routeStage = uiState.routePlanStage
                    MapCenterPin(
                        visible = selectedTab == BottomTab.Location.ordinal,
                        icon = Icons.Rounded.LocationOn,
                        tint =
                            if (uiState.isSpoofingActive) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.primary,
                    )
                    MapCenterPin(
                        visible =
                            selectedTab == BottomTab.Route.ordinal &&
                                (routeStage == RoutePlanStage.IDLE ||
                                    routeStage == RoutePlanStage.SELECTING),
                        icon = Icons.Rounded.AddLocationAlt,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }

                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        mainTabTransition(initialState, targetState, motionScheme)
                    },
                    label = "main_tabs_transition",
                ) { targetTab ->
                    val isNonMapTab =
                        targetTab != BottomTab.Location.ordinal &&
                            targetTab != BottomTab.Route.ordinal
                    Box(
                        modifier =
                            Modifier.fillMaxSize()
                                .then(
                                    if (isNonMapTab)
                                        Modifier.background(MaterialTheme.colorScheme.surface)
                                    else Modifier
                                )
                    ) {
                        when (targetTab) {
                            BottomTab.Location.ordinal ->
                                LocationTab(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    mapController = mapController,
                                    onCollectionRouteSelect = {
                                        selectedTab = BottomTab.Route.ordinal
                                    },
                                    bottomBarHeight = paddingValues.calculateBottomPadding(),
                                )

                            BottomTab.Route.ordinal ->
                                RouteTab(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    mapController = mapController,
                                    isActive = selectedTab == BottomTab.Route.ordinal,
                                    bottomBarHeight = paddingValues.calculateBottomPadding(),
                                    onNavigateToLocation = {
                                        selectedTab = BottomTab.Location.ordinal
                                    },
                                )

                            BottomTab.Features.ordinal ->
                                FeaturesTab(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    bottomBarHeight = paddingValues.calculateBottomPadding(),
                                    onNavigateToScanner = {
                                        currentSubScreen = MainSubScreen.ScannerMap
                                    },
                                    onNavigateToManageData = {
                                        currentSubScreen = MainSubScreen.ManageData
                                    },
                                )

                            BottomTab.Settings.ordinal ->
                                SettingsTab(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    updateUiState = updateUiState,
                                    bottomBarHeight = paddingValues.calculateBottomPadding(),
                                    onNavigateToUpdate = {
                                        currentSubScreen = MainSubScreen.Update
                                    },
                                    onNavigateToLanguage = {
                                        currentSubScreen = MainSubScreen.LanguageSettings
                                    },
                                    onNavigateToMapEngine = {
                                        currentSubScreen = MainSubScreen.MapEngineSettings
                                    },
                                    onNavigateToSignatureAuth = {
                                        currentSubScreen = MainSubScreen.SignatureAuth
                                    },
                                    onNavigateToRootDiagnostics = {
                                        currentSubScreen = MainSubScreen.RootDiagnostics
                                    },
                                    onNavigateToMotionRealism = {
                                        currentSubScreen = MainSubScreen.MotionRealism
                                    },
                                    onNavigateToBackgroundKeepAlive = {
                                        currentSubScreen = MainSubScreen.BackgroundKeepAlive
                                    },
                                    onNavigateToEnvTokens = {
                                        currentSubScreen = MainSubScreen.EnvTokens
                                    },
                                    onNavigateToAbout = { currentSubScreen = MainSubScreen.About },
                                )
                        }
                    }
                }
            }
        }

        SubPageOverlay(visible = currentSubScreen != MainSubScreen.None) {
            val subScreenToRender =
                if (currentSubScreen != MainSubScreen.None) currentSubScreen else activeSubScreen
            AnimatedContent(
                targetState = subScreenToRender,
                transitionSpec = {
                    when (MainSubScreen.Licenses) {
                        targetState ->
                            slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.Start,
                                motionScheme.slowEffectsSpec(),
                            ) togetherWith
                                slideOutOfContainer(
                                    AnimatedContentTransitionScope.SlideDirection.Start,
                                    motionScheme.slowEffectsSpec(),
                                )
                        initialState ->
                            slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.End,
                                motionScheme.slowEffectsSpec(),
                            ) togetherWith
                                slideOutOfContainer(
                                    AnimatedContentTransitionScope.SlideDirection.End,
                                    motionScheme.slowEffectsSpec(),
                                )
                        else -> EnterTransition.None togetherWith ExitTransition.None
                    }
                },
                label = "sub_screen_transition",
            ) { screen ->
                Box(modifier = Modifier.fillMaxSize()) {
                    when (screen) {
                        MainSubScreen.ScannerMap ->
                            ScannerMapScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.ManageData ->
                            ManageDataScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.Update ->
                            UpdateScreen(
                                updateViewModel = updateViewModel,
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.LanguageSettings ->
                            LanguageSettingsScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.MapEngineSettings ->
                            MapEngineSettingsScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.SignatureAuth ->
                            SignatureAuthScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.RootDiagnostics ->
                            RootDiagnosticsScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.MotionRealism ->
                            MotionRealismScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.BackgroundKeepAlive ->
                            BackgroundKeepAliveScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.EnvTokens ->
                            EnvTokensScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.About ->
                            AboutScreen(
                                onOpenLicenses = { currentSubScreen = MainSubScreen.Licenses },
                                onClose = { currentSubScreen = MainSubScreen.None },
                            )

                        MainSubScreen.Licenses ->
                            LicensesScreen(
                                librariesRes = librariesRes,
                                onClose = { currentSubScreen = MainSubScreen.About },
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
                    currentSubScreen = MainSubScreen.Update
                },
                onIgnore = { sha ->
                    updateViewModel.ignoreBuild(sha)
                    showStartupUpdateDialog = false
                },
            )
        }
    }
}

private const val CoveredTabHoldMillis = 300

// 功能页和设置页自带底色，只淡化上层页面，下层保持不透明，避免透出底下的地图。
internal fun mainTabTransition(from: Int, to: Int, motionScheme: MotionScheme): ContentTransform {
    val transition =
        when {
            maxOf(from, to) <= BottomTab.Route.ordinal ->
                fadeIn(motionScheme.fastEffectsSpec()) togetherWith
                    fadeOut(motionScheme.slowEffectsSpec())
            to > from ->
                fadeIn(motionScheme.defaultEffectsSpec()) togetherWith
                    fadeOut(snap(CoveredTabHoldMillis))
            else ->
                EnterTransition.None togetherWith fadeOut(motionScheme.defaultEffectsSpec())
        }
    return transition.apply { targetContentZIndex = to.toFloat() }
}
