package io.github.amahteru.locationspoofer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

data class MapCameraInsets(val left: Dp, val top: Dp, val right: Dp, val bottom: Dp)

private val MinListHeight = 160.dp
private val CompactWindowHeight = 480.dp
private val ToolbarColumnWidth = 88.dp
private val DragHandleHeight = 20.dp

@OptIn(ExperimentalMaterial3Api::class)
@Stable
class MapSheetState internal constructor(
    internal val sheet: SheetState,
    private val scope: CoroutineScope,
) {
    var peekHeight by mutableStateOf(172.dp)
        internal set

    val isExpanded: Boolean
        get() = sheet.targetValue == SheetValue.Expanded

    fun collapse() {
        if (isExpanded) scope.launch { sheet.partialExpand() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberMapSheetState(): MapSheetState {
    val sheet =
        rememberBottomSheetState(
            initialValue = SheetValue.PartiallyExpanded,
            enabledValues = setOf(SheetValue.PartiallyExpanded, SheetValue.Expanded),
        )
    val scope = rememberCoroutineScope()
    return remember(sheet, scope) { MapSheetState(sheet, scope) }
}

@Composable
fun mapSearchBarBottom(): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
        AppSpacing.sm +
        SearchBarDefaults.InputFieldHeight

@Composable
private fun sideSheetWidth(): Dp? {
    val window = LocalWindowInfo.current.containerDpSize
    return if (window.height < CompactWindowHeight) window.width / 2 - AppSpacing.xl else null
}

@Composable
fun mapSheetCameraInsets(state: MapSheetState, bottomBarHeight: Dp): MapCameraInsets {
    val sideWidth = sideSheetWidth()
    val margin = AppSpacing.xl
    return MapCameraInsets(
        left = (sideWidth ?: 0.dp) + margin,
        top = mapSearchBarBottom() + margin,
        right = ToolbarColumnWidth,
        bottom = bottomBarHeight + margin + if (sideWidth == null) state.peekHeight else 0.dp,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapSheetScaffold(
    state: MapSheetState,
    bottomBarHeight: Dp,
    searchBar: @Composable (Modifier) -> Unit,
    toolbar: @Composable () -> Unit,
    header: @Composable () -> Unit,
    list: @Composable (Modifier) -> Unit,
) {
    val density = LocalDensity.current
    val sideWidth = sideSheetWidth()
    val listTopReserve = mapSearchBarBottom() + AppSpacing.sm

    BackHandler(enabled = state.isExpanded) { state.collapse() }
    AppSnackbar.BottomInset(if (state.isExpanded) 0.dp else state.peekHeight)

    Box(Modifier.fillMaxSize().padding(bottom = bottomBarHeight)) {
        searchBar(
            Modifier.align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = AppSpacing.lg, end = AppSpacing.lg, top = AppSpacing.sm)
                .fillMaxWidth()
        )
        AnimatedVisibility(
            visible = !state.isExpanded || sideWidth != null,
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .padding(bottom = if (sideWidth == null) state.peekHeight else 0.dp),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            toolbar()
        }
        BottomSheetScaffold(
            modifier = if (sideWidth == null) Modifier else Modifier.width(sideWidth),
            scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = state.sheet),
            sheetPeekHeight = state.peekHeight,
            sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            sheetContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            sheetShadowElevation = 6.dp,
            sheetDragHandle = { SheetDragHandle() },
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            sheetContent = {
                Box(
                    Modifier.onPlaced {
                        state.peekHeight = with(density) { it.boundsInParent().bottom.toDp() }
                    }
                ) {
                    header()
                }
                list(Modifier.fillMaxWidth().reserveAbove(listTopReserve))
            },
        ) {}
    }
}

private fun Modifier.reserveAbove(height: Dp) = layout { measurable, constraints ->
    val available = constraints.maxHeight
    val maxHeight =
        (available - height.roundToPx())
            .coerceAtLeast(MinListHeight.roundToPx())
            .coerceAtMost(available)
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = maxHeight))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetDragHandle() {
    BottomSheetDefaults.DragHandle(
        Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val height = DragHandleHeight.roundToPx()
            layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
        }
    )
}

@Composable
fun MapSheetHeader(
    status: String?,
    title: String,
    statusColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    active: Boolean = false,
    trailing: @Composable () -> Unit = {},
    extra: @Composable ColumnScope.() -> Unit = {},
    buttons: @Composable RowScope.() -> Unit,
) {
    val activeColor = MaterialTheme.colorScheme.tertiary
    Column(Modifier.fillMaxWidth().padding(bottom = AppSpacing.lg)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (status != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (active) Box(Modifier.size(8.dp).background(activeColor, CircleShape))
                        Text(
                            status,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) activeColor else statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val titleStyle = MaterialTheme.typography.headlineSmallEmphasized
                Text(
                    title,
                    style = titleStyle,
                    autoSize =
                        TextAutoSize.StepBased(
                            minFontSize = MaterialTheme.typography.titleMedium.fontSize,
                            maxFontSize = titleStyle.fontSize,
                        ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            trailing()
        }
        extra()
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(start = AppSpacing.lg, end = AppSpacing.lg, top = AppSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = buttons,
        )
    }
}
