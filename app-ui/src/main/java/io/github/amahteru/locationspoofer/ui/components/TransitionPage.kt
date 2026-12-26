package io.github.amahteru.locationspoofer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

private val LocalPageLeaving = compositionLocalOf { false }

@Composable
fun AnimatedVisibilityScope.TransitionPage(content: @Composable () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    val leaving = transition.targetState != EnterExitState.Visible
    CompositionLocalProvider(LocalPageLeaving provides leaving) {
        Box(
            Modifier.fillMaxSize()
                // 滑入回弹时页面会越过终点，底色向右多画一段，避免右边缘露出旧页面。
                .drawBehind { drawRect(surface, size = size.copy(width = size.width * 1.1f)) }
                .then(if (leaving) Modifier.ignoreTouches() else Modifier)
        ) {
            content()
        }
    }
}

@Composable
fun PageBackHandler(onBack: () -> Unit) {
    BackHandler(enabled = !LocalPageLeaving.current, onBack = onBack)
}

private fun Modifier.ignoreTouches() =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
