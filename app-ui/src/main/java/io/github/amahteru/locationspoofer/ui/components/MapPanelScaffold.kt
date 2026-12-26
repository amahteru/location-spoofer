package io.github.amahteru.locationspoofer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.ui.theme.AppMotion
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

data class MapCameraInsets(val left: Dp, val top: Dp, val right: Dp, val bottom: Dp)

private val CompactWindowHeight = 480.dp
private val ToolbarColumnWidth = 88.dp
private val MinListHeight = 160.dp

@OptIn(ExperimentalMaterial3Api::class)
@Stable
class MapPanelState
internal constructor(
    internal val sheet: SheetState,
    private val scope: CoroutineScope,
) {
    var collapsedHeight by mutableStateOf(186.dp)
        internal set

    val isExpanded: Boolean
        get() = sheet.targetValue == SheetValue.Expanded

    fun expand() {
        scope.launch { sheet.expand() }
    }

    fun collapse() {
        if (isExpanded) scope.launch { sheet.partialExpand() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberMapPanelState(): MapPanelState {
    val sheet =
        rememberBottomSheetState(
            initialValue = SheetValue.PartiallyExpanded,
            enabledValues = setOf(SheetValue.PartiallyExpanded, SheetValue.Expanded),
        )
    val scope = rememberCoroutineScope()
    return remember(sheet, scope) { MapPanelState(sheet, scope) }
}

@Composable
private fun mapSearchBarBottom(): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
        AppSpacing.sm +
        SearchBarDefaults.InputFieldHeight

@Composable
private fun sidePanelWidth(): Dp? {
    val window = LocalWindowInfo.current.containerDpSize
    return if (window.height < CompactWindowHeight) window.width / 2 - AppSpacing.xl else null
}

@Composable
fun mapPanelCameraInsets(state: MapPanelState, bottomBarHeight: Dp): MapCameraInsets {
    val sideWidth = sidePanelWidth()
    val margin = AppSpacing.xl
    return MapCameraInsets(
        left = (sideWidth ?: 0.dp) + margin,
        top = mapSearchBarBottom() + margin,
        right = ToolbarColumnWidth,
        bottom = bottomBarHeight + margin + if (sideWidth == null) state.collapsedHeight else 0.dp,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapPanelScaffold(
    state: MapPanelState,
    bottomBarHeight: Dp,
    searchBar: @Composable (Modifier) -> Unit,
    toolbar: @Composable () -> Unit,
    header: @Composable ColumnScope.() -> Unit,
    list: @Composable (Modifier) -> Unit,
    actions: @Composable () -> Unit,
    expandable: Boolean = true,
) {
    val density = LocalDensity.current
    val sideWidth = sidePanelWidth()
    val compact = sideWidth != null
    val listTopReserve = mapSearchBarBottom() + AppSpacing.sm

    BackHandler(enabled = state.isExpanded) { state.collapse() }
    AppSnackbar.BottomInset(if (state.isExpanded) 0.dp else state.collapsedHeight)

    Box(Modifier.fillMaxSize().padding(bottom = bottomBarHeight)) {
        searchBar(
            Modifier.align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(
                    start = (sideWidth ?: 0.dp) + AppSpacing.lg,
                    end = AppSpacing.lg,
                    top = AppSpacing.sm,
                )
                .fillMaxWidth()
        )
        AnimatedVisibility(
            visible = !state.isExpanded || compact,
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .padding(bottom = if (compact) 0.dp else state.collapsedHeight),
            enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
        ) {
            toolbar()
        }
        BottomSheetScaffold(
            modifier =
                if (sideWidth == null) Modifier else Modifier.width(sideWidth).statusBarsPadding(),
            scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = state.sheet),
            sheetPeekHeight = state.collapsedHeight,
            sheetContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            sheetSwipeEnabled = expandable,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            sheetContent = {
                Column(
                    Modifier.onPlaced {
                            state.collapsedHeight =
                                with(density) { it.boundsInParent().bottom.toDp() }
                        }
                        .padding(start = AppSpacing.lg, end = AppSpacing.lg, bottom = AppSpacing.lg)
                ) {
                    header()
                    Spacer(Modifier.height(AppSpacing.lg))
                    actions()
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

data class MapPanelInfo(
    val icon: ImageVector,
    val title: String,
    val status: String?,
    val active: Boolean = false,
    val error: Boolean = false,
    val loading: Boolean = false,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MapPanelHeader(info: MapPanelInfo) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crossfade(info.loading, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()) {
            loading ->
            if (loading) {
                ContainedLoadingIndicator(Modifier.size(48.dp))
            } else {
                ShapeBadge(
                    icon = info.icon,
                    size = 48.dp,
                    shape =
                        if (info.active && !info.error) MaterialShapes.SoftBurst
                        else MaterialShapes.Cookie9Sided,
                    containerColor =
                        when {
                            info.error -> colors.errorContainer
                            info.active -> colors.tertiary
                            else -> colors.tertiaryContainer
                        },
                )
            }
        }
        AnimatedContent(
            targetState = info,
            modifier = Modifier.weight(1f),
            transitionSpec = { AppMotion.fadeThrough() },
            contentKey = { it.status },
        ) {
            Column {
                SingleLineText(
                    it.title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    minFontSize = MaterialTheme.typography.titleSmall.fontSize,
                )
                if (it.status != null) {
                    SingleLineText(
                        it.status,
                        style = MaterialTheme.typography.bodyMedium,
                        minFontSize = MaterialTheme.typography.labelSmall.fontSize,
                        color =
                            when {
                                it.error -> colors.error
                                it.active -> colors.tertiary
                                else -> colors.onSurfaceVariant
                            },
                    )
                }
            }
        }
    }
}
