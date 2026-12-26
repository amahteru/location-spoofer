package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@Composable
fun LargeTitlePage(
    title: String,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    scrollable: Boolean = true,
    scrollToTop: Flow<Unit> = emptyFlow(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(scrollToTop) {
        scrollToTop.collect {
            launch { scrollState.animateScrollTo(0, spec) }
            launch {
                val bar = scrollBehavior.state
                animate(bar.heightOffset, 0f, animationSpec = spec) { height, _ ->
                    bar.heightOffset = height
                }
                bar.contentOffset = 0f
            }
        }
    }
    Column(Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        LargeFlexibleTopAppBar(
            title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { if (onBack != null) BackButton(onBack) },
            scrollBehavior = scrollBehavior,
        )
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
                    .padding(
                        start = AppSpacing.lg,
                        top = AppSpacing.md,
                        end = AppSpacing.lg,
                        bottom = bottomPadding + AppSpacing.lg,
                    ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            content = content,
        )
    }
}

@Composable
fun SubPage(
    title: String,
    onBack: () -> Unit,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        LargeTitlePage(
            title = title,
            bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            onBack = onBack,
            scrollable = scrollable,
            content = content,
        )
        AppSnackbar.Host(Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    AppIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onBack)
}
