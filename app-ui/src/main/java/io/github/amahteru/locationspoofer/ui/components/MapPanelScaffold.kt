package io.github.amahteru.locationspoofer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import io.github.amahteru.locationspoofer.ui.theme.AppSpacing

data class MapCameraInsets(val left: Dp, val top: Dp, val right: Dp, val bottom: Dp)

private val CompactWindowHeight = 480.dp
private val PanelMaxWidth = 640.dp
private val ToolbarColumnWidth = 88.dp
private val SwipeThreshold = 32.dp

@Stable
class MapPanelState internal constructor(expanded: MutableState<Boolean>) {
    var isExpanded by expanded
        private set

    internal var headerHeight by mutableStateOf(64.dp)
    internal var actionsHeight by mutableStateOf(88.dp)

    val collapsedHeight: Dp
        get() = headerHeight + actionsHeight + AppSpacing.lg

    fun expand() {
        isExpanded = true
    }

    fun collapse() {
        isExpanded = false
    }
}

@Composable
fun rememberMapPanelState(): MapPanelState {
    val expanded = rememberSaveable { mutableStateOf(false) }
    return remember(expanded) { MapPanelState(expanded) }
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
    val motionScheme = MaterialTheme.motionScheme
    val sideWidth = sidePanelWidth()
    val compact = sideWidth != null
    val panelTop =
        if (compact) WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        else mapSearchBarBottom()

    BackHandler(enabled = state.isExpanded) { state.collapse() }
    AppSnackbar.BottomInset(
        if (state.isExpanded) state.actionsHeight + AppSpacing.lg else state.collapsedHeight
    )

    Box(Modifier.fillMaxSize().padding(bottom = bottomBarHeight)) {
        searchBar(
            Modifier.align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = AppSpacing.lg, end = AppSpacing.lg, top = AppSpacing.sm)
                .fillMaxWidth()
        )
        AnimatedVisibility(
            visible = !state.isExpanded || compact,
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .padding(bottom = if (compact) 0.dp else state.collapsedHeight),
            enter = fadeIn(motionScheme.defaultEffectsSpec()),
            exit = fadeOut(motionScheme.defaultEffectsSpec()),
        ) {
            toolbar()
        }
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 3.dp,
            modifier =
                Modifier.align(if (compact) Alignment.BottomStart else Alignment.BottomCenter)
                    .then(if (sideWidth != null) Modifier.width(sideWidth) else Modifier)
                    .padding(
                        start = AppSpacing.lg,
                        end = if (compact) 0.dp else AppSpacing.lg,
                        top = panelTop + AppSpacing.sm,
                        bottom = AppSpacing.lg,
                    )
                    .widthIn(max = PanelMaxWidth)
                    .fillMaxWidth()
                    .expandOnSwipe(state, expandable),
        ) {
            Column {
                AnimatedVisibility(visible = !compact || !state.isExpanded) {
                    Column(
                        modifier =
                            Modifier.onSizeChanged {
                                    state.headerHeight = with(density) { it.height.toDp() }
                                }
                                .padding(
                                    start = AppSpacing.lg,
                                    end = AppSpacing.lg,
                                    top = AppSpacing.lg,
                                ),
                        content = header,
                    )
                }
                AnimatedVisibility(
                    visible = state.isExpanded,
                    modifier = Modifier.weight(1f, fill = false),
                    enter =
                        expandVertically(motionScheme.defaultSpatialSpec()) +
                            fadeIn(motionScheme.defaultEffectsSpec()),
                    exit =
                        shrinkVertically(motionScheme.defaultSpatialSpec()) +
                            fadeOut(motionScheme.defaultEffectsSpec()),
                ) {
                    list(Modifier.fillMaxWidth().padding(top = AppSpacing.sm))
                }
                Box(
                    Modifier.onSizeChanged {
                            state.actionsHeight = with(density) { it.height.toDp() }
                        }
                        .padding(AppSpacing.lg)
                ) {
                    actions()
                }
            }
        }
    }
}

@Composable
private fun Modifier.expandOnSwipe(state: MapPanelState, enabled: Boolean): Modifier {
    val threshold = with(LocalDensity.current) { SwipeThreshold.toPx() }
    val swipe = remember(state, threshold) { PanelSwipe(state, threshold) }
    return if (!enabled) this
    else
        nestedScroll(swipe)
            .draggable(
                state = rememberDraggableState(swipe::drag),
                orientation = Orientation.Vertical,
                onDragStarted = { swipe.reset() },
            )
}

private class PanelSwipe(private val state: MapPanelState, private val threshold: Float) :
    NestedScrollConnection {
    private var distance = 0f

    fun reset() {
        distance = 0f
    }

    fun drag(delta: Float) {
        distance += delta
        if (distance < -threshold) state.expand() else if (distance > threshold) state.collapse()
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (consumed.y != 0f) reset()
        else if (source == NestedScrollSource.UserInput && available.y > 0f) drag(available.y)
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        reset()
        return Velocity.Zero
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MapPanelHeader(
    icon: ImageVector,
    title: String,
    status: String?,
    active: Boolean = false,
    error: Boolean = false,
    loading: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            ContainedLoadingIndicator(Modifier.size(48.dp))
        } else {
            ShapeBadge(
                icon = icon,
                size = 48.dp,
                shape =
                    if (active && !error) MaterialShapes.SoftBurst
                    else MaterialShapes.Cookie9Sided,
                containerColor =
                    when {
                        error -> colors.errorContainer
                        active -> colors.tertiary
                        else -> colors.tertiaryContainer
                    },
            )
        }
        Column(Modifier.weight(1f)) {
            SingleLineText(
                title,
                style = MaterialTheme.typography.titleLargeEmphasized,
                minFontSize = MaterialTheme.typography.titleSmall.fontSize,
            )
            if (status != null) {
                SingleLineText(
                    status,
                    style = MaterialTheme.typography.bodyMedium,
                    minFontSize = MaterialTheme.typography.labelSmall.fontSize,
                    color =
                        when {
                            error -> colors.error
                            active -> colors.tertiary
                            else -> colors.onSurfaceVariant
                        },
                )
            }
        }
    }
}
