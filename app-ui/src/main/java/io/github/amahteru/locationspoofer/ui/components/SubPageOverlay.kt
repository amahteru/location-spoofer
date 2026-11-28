package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun SubPageOverlay(visible: Boolean, content: @Composable () -> Unit) {
    val motionScheme = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(motionScheme.slowEffectsSpec()) { width -> width / 5 } + fadeIn(motionScheme.defaultEffectsSpec()),
        exit = slideOutHorizontally(motionScheme.defaultEffectsSpec()) { width -> width / 5 } + fadeOut(motionScheme.fastEffectsSpec())
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            content()
        }
    }
}
