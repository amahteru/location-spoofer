package io.github.amahteru.locationspoofer.ui.theme

import androidx.compose.animation.*
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

object AppMotion {
    @Composable
    fun crossfade(): AnimatedContentTransitionScope<*>.() -> ContentTransform {
        val motion = MaterialTheme.motionScheme
        return {
            fadeIn(motion.defaultEffectsSpec()) togetherWith
                fadeOut(motion.fastEffectsSpec()) using
                SizeTransform { _, _ -> motion.defaultSpatialSpec() }
        }
    }

    // M3 页面过渡的时长和曲线，官方组件库没有公开这组常量。
    fun <T> pageEnter() = tween<T>(400, easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f))

    fun <T> pageExit() = tween<T>(200, easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f))

    // 层级高的页面始终盖在上面，下层页面保持不透明，中途不会只剩底色。
    fun AnimatedContentTransitionScope<*>.cover(
        enter: EnterTransition,
        exit: ExitTransition,
        fromDepth: Int,
        toDepth: Int,
    ): ContentTransform =
        if (toDepth < fromDepth) ContentTransform(EnterTransition.None, exit, toDepth.toFloat())
        else ContentTransform(enter, ExitTransition.KeepUntilTransitionsFinished, toDepth.toFloat())
}

@Composable
fun ExpandVisibility(visible: Boolean, content: @Composable AnimatedVisibilityScope.() -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
        exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec()),
        content = content,
    )
}

@Composable
fun ExpandWidth(visible: Boolean, content: @Composable AnimatedVisibilityScope.() -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter =
            fadeIn(motion.defaultEffectsSpec()) + expandHorizontally(motion.defaultSpatialSpec()),
        exit = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.defaultSpatialSpec()),
        content = content,
    )
}

@Composable
fun LazyItemScope.itemMotion(): Modifier {
    val motion = MaterialTheme.motionScheme
    return Modifier.animateItem(
        fadeInSpec = motion.defaultEffectsSpec(),
        placementSpec = motion.defaultSpatialSpec(),
        fadeOutSpec = motion.fastEffectsSpec(),
    )
}
