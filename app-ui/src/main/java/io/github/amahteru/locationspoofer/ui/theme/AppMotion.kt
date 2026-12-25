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
    // 等上层内容淡入盖住后再淡出，两层相同的部分不会变暗。
    val CoveredFadeOut = fadeOut(tween(durationMillis = 150, delayMillis = 150))

    fun fadeThrough(): ContentTransform =
        fadeIn(tween(durationMillis = 210, delayMillis = 90)) togetherWith fadeOut(tween(90))

    // 进入时新页面在上层盖住旧页面；返回时旧页面在上层消失，露出一直在下面的内容。
    fun page(back: Boolean): ContentTransform =
        if (back)
            ContentTransform(EnterTransition.None, fadeOut(tween(90, delayMillis = 30)), 0f)
        else ContentTransform(fadeIn(tween(90)), CoveredFadeOut, 1f)
}

// 底色随 AppMotion.page 淡入淡出，内容等旧页面看不见后再放大淡入，新旧文字不会重叠。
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
