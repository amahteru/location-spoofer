package io.github.amahteru.locationspoofer.ui.screen

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.animation.*
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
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
import io.github.amahteru.locationspoofer.ui.screen.tabs.FeaturesTab
import io.github.amahteru.locationspoofer.ui.screen.tabs.MapTab
import io.github.amahteru.locationspoofer.ui.screen.tabs.SettingsTab
import io.github.amahteru.locationspoofer.ui.theme.AppMotion.cover
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import io.github.amahteru.locationspoofer.viewmodel.UpdateViewModel
import io.github.amahteru.locationspoofer.viewmodel.confirmMapPoint
import io.github.amahteru.locationspoofer.viewmodel.previewMapPoint
import io.github.amahteru.locationspoofer.viewmodel.setMapType
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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

enum class MainSubScreen(val depth: Int = 1) {
    None(depth = 0),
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
    Licenses(depth = 2);

    val parent
        get() = if (this == Licenses) About else None
}

@Composable
fun MainScaffoldScreen(
    viewModel: MainViewModel,
    uiState: AppState,
    @RawRes librariesRes: Int,
) {
    val motionScheme = MaterialTheme.motionScheme
    var selectedTab by remember { mutableStateOf(BottomTab.Location) }
    var currentSubScreen by remember { mutableStateOf(MainSubScreen.None) }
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

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = {
                AppSnackbar.Host(Modifier.padding(bottom = AppSnackbar.bottomInset))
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
                        visible = selectedTab == BottomTab.Location,
                        icon = Icons.Rounded.LocationOn,
                        tint =
                            if (uiState.isSpoofingActive) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.primary,
                    )
                    MapCenterPin(
                        visible =
                            selectedTab == BottomTab.Route &&
                                (routeStage == RoutePlanStage.IDLE ||
                                    routeStage == RoutePlanStage.SELECTING),
                        icon = Icons.Rounded.AddLocationAlt,
                        tint = MaterialTheme.colorScheme.primary,
                    )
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
                    label = "main_tabs_transition",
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
                                onTabChange = { selectedTab = it },
                            )

                        BottomTab.Features ->
                            TransitionPage {
                                FeaturesTab(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    bottomBarHeight = paddingValues.calculateBottomPadding(),
                                    onNavigate = { currentSubScreen = it },
                                )
                            }

                        BottomTab.Settings ->
                            TransitionPage {
                                SettingsTab(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    updateUiState = updateUiState,
                                    bottomBarHeight = paddingValues.calculateBottomPadding(),
                                    onNavigate = { currentSubScreen = it },
                                )
                            }
                    }
                }
            }
        }

        val closeSubScreen = { currentSubScreen = currentSubScreen.parent }
        val scope = rememberCoroutineScope()
        val subScreenState = remember { SeekableTransitionState(MainSubScreen.None) }
        LaunchedEffect(currentSubScreen) { subScreenState.animateTo(currentSubScreen) }
        rememberTransition(subScreenState, label = "sub_screen_transition").AnimatedContent(
            transitionSpec = {
                cover(
                    slideInHorizontally(motionScheme.slowSpatialSpec()) { it },
                    slideOutHorizontally(motionScheme.slowSpatialSpec()) { it },
                    initialState.depth,
                    targetState.depth,
                ) using null
            },
        ) { screen ->
            if (screen == MainSubScreen.None) Spacer(Modifier.fillMaxSize())
            else
                TransitionPage {
                    var settling by remember { mutableStateOf<Job?>(null) }
                    PredictiveBackHandler(enabled = screen == currentSubScreen) { events ->
                        settling?.cancel()
                        try {
                            events.collect {
                                scope.launch {
                                    // 页面还没滑到位就开始返回时，先收尾再跟手，否则会卡住。
                                    if (subScreenState.currentState != screen)
                                        subScreenState.snapTo(screen)
                                    // 弹簧起步慢后面快，开平方再取前一成，页面匀速跟手又不会滑出屏幕。
                                    subScreenState.seekTo(sqrt(it.progress) * 0.1f, screen.parent)
                                }
                            }
                            closeSubScreen()
                        } catch (e: CancellationException) {
                            // 放弃返回时原路退回，直接 animateTo 会让页面先往外冲一段。
                            settling = scope.launch {
                                coroutineScope {
                                    animate(
                                        subScreenState.fraction,
                                        0f,
                                        animationSpec = motionScheme.defaultEffectsSpec(),
                                    ) { fraction, _ ->
                                        launch { subScreenState.seekTo(fraction) }
                                    }
                                }
                                subScreenState.snapTo(screen)
                            }
                            throw e
                        }
                    }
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
                                onOpenLicenses = { currentSubScreen = MainSubScreen.Licenses },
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
