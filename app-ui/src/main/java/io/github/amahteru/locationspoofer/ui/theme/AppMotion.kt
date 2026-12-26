package io.github.amahteru.locationspoofer.ui.theme

import androidx.compose.animation.*
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.MaterialTheme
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

    // 层级高的页面始终盖在上面，下层页面保持不透明，中途不会只剩底色。
    fun AnimatedContentTransitionScope<*>.cover(
        enter: EnterTransition,
        exit: ExitTransition,
        fromDepth: Int = 0,
        toDepth: Int = 1,
    ): ContentTransform =
        if (toDepth < fromDepth) ContentTransform(EnterTransition.None, exit, toDepth.toFloat())
        else ContentTransform(enter, ExitTransition.KeepUntilTransitionsFinished, toDepth.toFloat())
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
