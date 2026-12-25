package io.github.amahteru.locationspoofer

import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.amahteru.locationspoofer.data.model.AppState
import io.github.amahteru.locationspoofer.ui.screen.CollectionInfoDialogHost
import io.github.amahteru.locationspoofer.ui.screen.LanguageSelectionScreen
import io.github.amahteru.locationspoofer.ui.screen.MainScaffoldScreen
import io.github.amahteru.locationspoofer.ui.screen.PermissionSetupScreen
import io.github.amahteru.locationspoofer.ui.theme.AppTheme
import io.github.amahteru.locationspoofer.viewmodel.MainViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModel()
    private var isContentReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (!isContentReady) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            }
        )

        setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides this@MainActivity) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                if (!uiState.isInitializing) SideEffect { isContentReady = true }
                val isDark = isSystemInDarkTheme()
                LaunchedEffect(isDark) { enableEdgeToEdge() }

                AppTheme(isDark = isDark) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        MainScreen(
                            viewModel = viewModel,
                            uiState = uiState,
                        )
                    }
                }
            }
        }
    }
}

private enum class AppStage {
    Initializing,
    Language,
    PermissionSetup,
    Main,
}

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    uiState: AppState,
) {
    val motionScheme = MaterialTheme.motionScheme
    val stage =
        when {
            uiState.isInitializing -> AppStage.Initializing
            !uiState.isLanguageSet -> AppStage.Language
            !uiState.isPermissionSetupDone || !uiState.hasRootAccess || !uiState.isLSPosedActive ->
                AppStage.PermissionSetup
            else -> AppStage.Main
        }
    val slideDistance = with(LocalDensity.current) { 30.dp.roundToPx() }

    AnimatedContent(
        targetState = stage,
        transitionSpec = {
            if (initialState == AppStage.Initializing) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                (slideInHorizontally(motionScheme.defaultSpatialSpec()) { slideDistance } +
                    fadeIn(motionScheme.defaultEffectsSpec())) togetherWith
                    (slideOutHorizontally(motionScheme.defaultSpatialSpec()) { -slideDistance } +
                        fadeOut(motionScheme.fastEffectsSpec()))
            }
        },
        label = "app_stage_transition",
    ) { targetStage ->
        when (targetStage) {
            AppStage.Initializing ->
                Spacer(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars))
            AppStage.Language -> LanguageSelectionScreen(viewModel)
            AppStage.PermissionSetup -> PermissionSetupScreen(viewModel, uiState)
            AppStage.Main ->
                MainScaffoldScreen(
                    viewModel = viewModel,
                    uiState = uiState,
                    librariesRes = R.raw.aboutlibraries,
                )
        }
    }
    CollectionInfoDialogHost(viewModel, uiState)
}
