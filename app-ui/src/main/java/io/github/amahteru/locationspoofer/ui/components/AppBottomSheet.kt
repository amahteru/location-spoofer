package io.github.amahteru.locationspoofer.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import kotlinx.coroutines.launch

// close 先播完收起动画再执行传入的操作，内容里的按钮都通过它关闭弹窗。
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    title: String,
    onDismiss: () -> Unit,
    skipPartiallyExpanded: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues =
                if (skipPartiallyExpanded) {
                    setOf(SheetValue.Hidden, SheetValue.Expanded)
                } else {
                    SheetValue.entries.toSet()
                },
        )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Box {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = AppSpacing.lg)) {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(
                                start = AppSpacing.xl,
                                end = AppSpacing.md,
                                bottom = AppSpacing.md,
                            ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.weight(1f),
                    )
                    actions()
                }
                content { then ->
                    scope.launch {
                        sheetState.hide()
                        then()
                    }
                }
            }
            AppSnackbar.Host(Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
fun FormBottomSheet(
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmIcon: ImageVector? = null,
    confirmEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppBottomSheet(title = title, onDismiss = onDismiss, skipPartiallyExpanded = true) { close ->
        Column(
            modifier =
                Modifier.weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = AppSpacing.screenMargin),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            content = content,
        )
        PrimaryButton(
            text = confirmText,
            onClick = { close(onConfirm) },
            icon = confirmIcon,
            enabled = confirmEnabled,
            modifier =
                Modifier.padding(
                    start = AppSpacing.screenMargin,
                    end = AppSpacing.screenMargin,
                    top = AppSpacing.lg,
                ),
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.screenMargin, vertical = AppSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        ShapeBadge(icon = icon, size = 72.dp)
        Text(
            text = title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            textAlign = TextAlign.Center,
        )
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Spacer(Modifier.height(AppSpacing.sm))
            action()
        }
    }
}
