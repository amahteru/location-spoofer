package io.github.amahteru.locationspoofer.ui.theme

import androidx.compose.animation.*
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

object AppMotion {
    val CoveredFadeOut = fadeOut(tween(durationMillis = 150, delayMillis = 150))

    fun fadeThrough(): ContentTransform =
        fadeIn(tween(durationMillis = 210, delayMillis = 90)) togetherWith fadeOut(tween(90))

    fun page(back: Boolean): ContentTransform =
        if (back) ContentTransform(EnterTransition.None, fadeOut(tween(90, delayMillis = 30)), 0f)
        else ContentTransform(fadeIn(tween(90)), CoveredFadeOut, 1f)
}

@Composable
fun AnimatedVisibilityScope.FadeThroughPage(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Box(
            Modifier.animateEnterExit(
                enter =
                    fadeIn(tween(210, delayMillis = 90)) +
                        scaleIn(tween(210, 90, LinearOutSlowInEasing), initialScale = 0.92f),
                exit = fadeOut(tween(60)),
            )
        ) {
            content()
        }
    }
}
