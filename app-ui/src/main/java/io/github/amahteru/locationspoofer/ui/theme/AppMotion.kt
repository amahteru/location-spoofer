package io.github.amahteru.locationspoofer.ui.theme

import androidx.compose.animation.*
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

object AppMotion {
    @Composable
    fun crossfade(): AnimatedContentTransitionScope<*>.() -> ContentTransform {
        val motion = MaterialTheme.motionScheme
        return {
            ContentTransform(
                targetContentEnter = fadeIn(motion.defaultEffectsSpec()),
                initialContentExit = fadeOut(motion.fastEffectsSpec()),
                sizeTransform = SizeTransform { _, _ -> motion.defaultSpatialSpec() },
            )
        }
    }

    // 新页面淡入时旧页面保持不透明，返回时只淡出上层页面，中途不会只剩底色。
    fun AnimatedContentTransitionScope<*>.coverFade(
        motion: MotionScheme,
        back: Boolean = false,
    ): ContentTransform =
        if (back)
            ContentTransform(EnterTransition.None, fadeOut(motion.defaultEffectsSpec()), 0f)
        else
            ContentTransform(
                fadeIn(motion.defaultEffectsSpec()),
                ExitTransition.KeepUntilTransitionsFinished,
                1f,
            )

    fun AnimatedContentTransitionScope<*>.coverSlide(
        motion: MotionScheme,
        fromDepth: Int,
        toDepth: Int,
    ): ContentTransform =
        if (toDepth < fromDepth)
            ContentTransform(
                EnterTransition.None,
                slideOutHorizontally(motion.defaultSpatialSpec()) { it },
                toDepth.toFloat(),
            )
        else
            ContentTransform(
                slideInHorizontally(motion.defaultSpatialSpec()) { it },
                ExitTransition.KeepUntilTransitionsFinished,
                toDepth.toFloat(),
            )
}

@Composable
fun ExpandVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter =
            fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
        exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec()),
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
