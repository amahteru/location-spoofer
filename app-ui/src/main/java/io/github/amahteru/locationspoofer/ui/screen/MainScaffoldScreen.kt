package io.github.amahteru.locationspoofer.ui.screen

import androidx.activity.compose.BackHandler
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.animation.*
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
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
import kotlinx.coroutines.flow.MutableSharedFlow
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
    val scrollToTop = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val subScreens = remember { mutableStateListOf(MainSubScreen.None) }
    val currentSubScreen = subScreens.last()
    val openSubScreen = { screen: MainSubScreen ->
        if (screen !in subScreens) subScreens += screen
    }
    val closeSubScreen = { if (subScreens.size > 1) subScreens.removeAt(subScreens.lastIndex) }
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
                val inset by
                    animateDpAsState(AppSnackbar.bottomInset, motionScheme.defaultSpatialSpec())
                AppSnackbar.Host(Modifier.padding(bottom = inset.coerceAtLeast(0.dp)))
            },
            bottomBar = {
                ShortNavigationBar {
                    BottomTab.entries.forEach { tab ->
                        ShortNavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = {
                                if (selectedTab == tab) scrollToTop.tryEmit(Unit)
                                else selectedTab = tab
                            },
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
                                    scrollToTop = scrollToTop,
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
                                    scrollToTop = scrollToTop,
                                    onNavigate = openSubScreen,
                                )
                            }
                    }
                }
            }
        }

        NavDisplay(
            backStack = subScreens,
            onBack = closeSubScreen,
            transitionSpec = {
                slideInHorizontally(motionScheme.slowSpatialSpec()) { it } togetherWith
                    ExitTransition.KeepUntilTransitionsFinished
            },
            popTransitionSpec = {
                EnterTransition.None togetherWith
                    slideOutHorizontally(motionScheme.slowSpatialSpec()) { it }
            },
            // 跟手阶段进度直接对应位移，所以用匀速。
            predictivePopTransitionSpec = {
                EnterTransition.None togetherWith
                    slideOutHorizontally(tween(easing = LinearEasing)) { it }
            },
        ) { screen ->
            NavEntry(screen) {
                if (screen == MainSubScreen.None) Spacer(Modifier.fillMaxSize())
                else
                    LocalNavAnimatedContentScope.current.TransitionPage {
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
