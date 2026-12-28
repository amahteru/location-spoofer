package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

@Composable
fun AnimatedVisibilityScope.TransitionPage(content: @Composable () -> Unit) {
    val leaving = transition.targetState != EnterExitState.Visible
    Box(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .then(if (leaving) Modifier.ignoreTouches() else Modifier)
    ) {
        content()
    }
}

private fun Modifier.ignoreTouches() =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                it.consume()
            }
        }
    }
