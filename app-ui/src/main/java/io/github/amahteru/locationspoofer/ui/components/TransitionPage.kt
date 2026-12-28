package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

@Composable
fun AnimatedVisibilityScope.TransitionPage(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        content()
        // 页面退出时盖一层透明的 Surface，挡住误触。
        if (transition.targetState != EnterExitState.Visible) {
            Surface(Modifier.fillMaxSize(), color = Color.Transparent) {}
        }
    }
}
