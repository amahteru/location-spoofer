package io.github.amahteru.locationspoofer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.github.amahteru.locationspoofer.ui.R
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LargeTitlePage(
    title: String,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) {
        LargeFlexibleTopAppBar(
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { if (onBack != null) BackButton(onBack) },
            scrollBehavior = scrollBehavior,
        )
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .then(
                        if (scrollable) Modifier.verticalScroll(rememberScrollState())
                        else Modifier
                    )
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
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize()) {
        LargeTitlePage(
            title = title,
            bottomPadding =
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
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
