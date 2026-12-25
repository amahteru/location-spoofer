package io.github.amahteru.locationspoofer.ui.theme

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MotionScheme

object AppMotion {
    // 等上层内容淡入盖住后再淡出，两层相同的部分不会变暗。
    val CoveredFadeOut = fadeOut(tween(durationMillis = 150, delayMillis = 150))

    fun fadeThrough(): ContentTransform =
        fadeIn(tween(durationMillis = 210, delayMillis = 90)) togetherWith fadeOut(tween(90))

    // 层级越深的页面越靠上，只有上层页面在动，下层保持不透明，不会透出再下面的内容。
    fun layered(
        from: Int,
        to: Int,
        motionScheme: MotionScheme,
        slide: Boolean = true,
    ): ContentTransform {
        val offset = { width: Int -> if (slide) width / 8 else 0 }
        val fade =
            if (slide) motionScheme.fastEffectsSpec<Float>()
            else motionScheme.defaultEffectsSpec()
        val transition =
            if (to > from)
                slideInHorizontally(motionScheme.defaultSpatialSpec(), offset) +
                    fadeIn(fade) togetherWith CoveredFadeOut
            else
                EnterTransition.None togetherWith
                    slideOutHorizontally(motionScheme.defaultSpatialSpec(), offset) +
                        fadeOut(fade)
        return transition.apply { targetContentZIndex = to.toFloat() }
    }
}
