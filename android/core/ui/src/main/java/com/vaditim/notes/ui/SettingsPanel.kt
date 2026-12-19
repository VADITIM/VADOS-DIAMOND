package com.vaditim.notes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Glass
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.SquircleRectShape
import com.vaditim.notes.design.glassFill
import com.vaditim.notes.design.squirclePath
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsPanel(chrome: ChromeController, isShown: Boolean, onDismiss: () -> Unit, maximumHeight: Dp, fromTitle: Boolean = false, content: @Composable () -> Unit) {
    val sign = if (fromTitle) -1f else 1f
    fun isLent() = if (fromTitle) chrome.isTitleLent else chrome.isBarLent
    fun lend(value: Boolean) = if (fromTitle) chrome.isTitleLent = value else chrome.isBarLent = value
    val presence = remember { Animatable(0f) }
    val entries = remember { Animatable(0f) }
    var isComposed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(isShown) {
        if (isShown) {
            isComposed = true
            entries.snapTo(0f)
            if (!isLent()) {
                presence.snapTo(0f)
                lend(true)
                launch { faceTo(chrome, fromTitle, 0f, Motion.panelFaceOut) }
            }
            launch {
                delay(Motion.panelEntriesAfter.toLong())
                entries.animateTo(ENTRIES_SPAN, tween(ENTRIES_SPAN.toInt(), easing = LinearEasing))
            }
            presence.animateTo(1f, spring(PANEL_DAMPING, PANEL_STIFFNESS))
        } else if (isComposed) {
            keyboard?.hide()
            focus.clearFocus(force = true)
            val left = presence.value.coerceIn(LEAVE_SHORTEST, 1f)
            presence.animateTo(0f, tween((Motion.panelLeave * left).roundToInt(), easing = Motion.powerThreeInOut))
            lend(false)
            isComposed = false
            faceTo(chrome, fromTitle, 1f, Motion.panelFaceIn)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            lend(false)
            if (fromTitle) chrome.titleFace = 1f else chrome.barFace = 1f
        }
    }
    if (!isComposed) return
    BackHandler { if (isShown) dismiss() }
    OverlayBack { if (isShown) dismiss() }

    val density = LocalDensity.current
    val sheetRadius = with(density) { Shapes.sheetRadius.toPx() }
    val edge = with(density) { EDGE_WIDTH.toPx() }
    val dismissPull = with(density) { PULL_DISMISS.toPx() }
    val shortestSpan = with(density) { PULL_SHORTEST_SPAN.toPx() }
    var placed by remember { mutableStateOf(Rect.Zero) }
    var pull by remember { mutableFloatStateOf(0f) }
    val stage = remember { arrayOf(Offset.Zero) }

    fun share() = presence.value.coerceIn(0f, 1f)
    fun origin(): Rect = if (fromTitle) chrome.titleBounds else chrome.barBounds.takeIf { it != Rect.Zero && chrome.page?.barKey != null } ?: chrome.gearBounds
    fun outline(): Rect {
        val box = lerp(origin(), placed, share())
        val swell = 1f + (presence.value - 1f).coerceAtLeast(0f) * PANEL_POP
        if (swell == 1f) return box
        val centre = placed.center.x
        val foot = if (fromTitle) placed.top else placed.bottom
        return Rect(centre + (box.left - centre) * swell, foot + (box.top - foot) * swell, centre + (box.right - centre) * swell, foot + (box.bottom - foot) * swell)
    }
    fun radius(): Float {
        val start = origin().height / 2f
        return start + (sheetRadius - start) * share()
    }
    fun contentShown() = ((presence.value - CONTENT_AT) / (1f - CONTENT_AT)).coerceIn(0f, 1f)
    fun pullSpan() = (if (fromTitle) placed.bottom - origin().bottom else origin().top - placed.top).coerceAtLeast(shortestSpan)
    fun move(delta: Float) {
        val next = pull + delta
        pull = if (next < 0f) next * PULL_RESIST else next
        scope.launch { presence.snapTo((1f - pull.coerceAtLeast(0f) / pullSpan()).coerceAtLeast(0f)) }
    }
    fun release(velocity: Float) {
        val isDismissed = pull > dismissPull || velocity > FLING_DISMISS
        pull = 0f
        if (isDismissed) dismiss() else scope.launch { presence.animateTo(1f, spring(PANEL_DAMPING, PANEL_STIFFNESS)) }
    }
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull <= 0f || available.y * sign >= 0f) return Offset.Zero
                val used = maxOf(available.y * sign, -pull)
                move(used)
                return Offset(0f, used * sign)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y * sign <= 0f) return Offset.Zero
                move(available.y * sign)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull <= 0f) return Velocity.Zero
                release(available.y)
                return available
            }
        }
    }
    val dragging = rememberDraggableState { delta -> move(delta * sign) }

    val dim by animateFloatAsState(if (isShown) 1f else 0f, tween(if (isShown) Motion.overlayEnter else Motion.overlayLeave, easing = if (isShown) Motion.powerTwoOut else Motion.powerTwoIn), label = "settings-dim")
    Box(Modifier.fillMaxSize().onGloballyPositioned { stage[0] = it.boundsInRoot().topLeft }) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = dim * share().coerceIn(0f, 1f) }
                .background(Palette.dim)
                .then(if (isShown) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { dismiss() } else Modifier),
        )
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val box = outline().translate(-stage[0])
                    val placeable = measurable.measure(Constraints.fixed(box.width.roundToInt().coerceAtLeast(0), box.height.roundToInt().coerceAtLeast(0)))
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(box.left.roundToInt(), box.top.roundToInt()) }
                }
                .graphicsLayer {
                    shape = SquircleRectShape(Rect(Offset.Zero, size), radius())
                    clip = true
                    alpha = if (placed != Rect.Zero) 1f else 0f
                }
                .glassFill()
                .drawWithContent {
                    drawContent()
                    drawPath(squirclePath(Rect(Offset.Zero, size), radius()), Glass.edge, style = Stroke(edge))
                },
        )
        Column(
            Modifier
                .align(if (fromTitle) Alignment.TopCenter else Alignment.BottomCenter)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 12.dp, end = 12.dp, top = if (fromTitle) TITLE_GAP else 12.dp, bottom = BOTTOM_GAP)
                .widthIn(max = PANEL_MAXIMUM_WIDTH)
                .fillMaxWidth()
                .heightIn(max = maximumHeight)
                .onGloballyPositioned { placed = it.boundsInRoot() }
                .graphicsLayer {
                    shape = SquircleRectShape(outline().translate(-placed.topLeft), radius())
                    clip = true
                }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
        ) {
            if (!fromTitle) PanelHandle(isShown, dragging, { velocity -> release(velocity * sign) }, ::contentShown)
            StaggeredColumn(
                milliseconds = { entries.value },
                spacing = SECTION_GAP,
                modifier = Modifier
                    .nestedScroll(connection)
                    .verticalScroll(rememberScrollState())
                    .graphicsLayer { alpha = contentShown() }
                    .padding(start = 20.dp, end = 20.dp, top = if (fromTitle) 22.dp else 0.dp, bottom = if (fromTitle) 6.dp else 22.dp),
                content = content,
            )
            if (fromTitle) PanelHandle(isShown, dragging, { velocity -> release(velocity * sign) }, ::contentShown)
        }
    }
}

@Composable
private fun PanelHandle(isShown: Boolean, dragging: androidx.compose.foundation.gestures.DraggableState, onStopped: (Float) -> Unit, shown: () -> Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(HANDLE_ROOM)
            .then(if (isShown) Modifier.draggable(dragging, Orientation.Vertical, onDragStopped = { velocity -> onStopped(velocity) }) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .graphicsLayer { alpha = shown() }
                .size(HANDLE_WIDTH, HANDLE_HEIGHT)
                .clip(Shapes.capsule)
                .background(Palette.textFaint),
        )
    }
}

private suspend fun faceTo(chrome: ChromeController, fromTitle: Boolean, target: Float, duration: Int) {
    val face = Animatable(if (fromTitle) chrome.titleFace else chrome.barFace)
    face.animateTo(target, tween(duration, easing = Motion.powerTwoOut)) { if (fromTitle) chrome.titleFace = value else chrome.barFace = value }
}

@Composable
private fun StaggeredColumn(milliseconds: () -> Float, spacing: Dp, modifier: Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = constraints.maxWidth, minHeight = 0, maxHeight = Constraints.Infinity)
        val placeables = measurables.map { it.measure(loose) }
        val gap = spacing.roundToPx()
        val tall = placeables.sumOf { it.height } + gap * (placeables.size - 1).coerceAtLeast(0)
        val rise = ENTRY_RISE.toPx()
        layout(constraints.maxWidth, tall.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var top = 0
            placeables.forEachIndexed { index, placeable ->
                placeable.placeWithLayer(0, top) {
                    val shown = entryShare(milliseconds(), index)
                    alpha = shown
                    translationY = (1f - shown) * rise
                    val scale = ENTRY_SCALE + (1f - ENTRY_SCALE) * shown
                    scaleX = scale
                    scaleY = scale
                }
                top += placeable.height + gap
            }
        }
    }
}

private fun entryShare(milliseconds: Float, index: Int): Float =
    FastOutSlowInEasing.transform(((milliseconds - index * Motion.panelEntryStagger) / Motion.panelEntry).coerceIn(0f, 1f))

private fun Rect.translate(by: Offset) = Rect(left + by.x, top + by.y, right + by.x, bottom + by.y)

private val PANEL_MAXIMUM_WIDTH = 560.dp
private val BOTTOM_GAP = 16.dp
private val TITLE_GAP = 6.dp
private val SECTION_GAP = 26.dp
private val HANDLE_ROOM = 26.dp
private val HANDLE_WIDTH = 38.dp
private val HANDLE_HEIGHT = 4.dp
private val ENTRY_RISE = 14.dp
private val EDGE_WIDTH = 1.dp
private val PULL_DISMISS = 90.dp
private val PULL_SHORTEST_SPAN = 240.dp
private const val ENTRIES_SPAN = 1400f
private const val ENTRY_SCALE = 0.96f
private const val PANEL_DAMPING = 0.78f
private const val PANEL_STIFFNESS = 380f
private const val PANEL_POP = 0.35f
private const val CONTENT_AT = 0.45f
private const val LEAVE_SHORTEST = 0.35f
private const val PULL_RESIST = 0.3f
private const val FLING_DISMISS = 1600f
