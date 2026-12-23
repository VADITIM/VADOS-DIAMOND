package com.vaditim.notes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaditim.notes.design.Faces
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.Haptics
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Shapes
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class HoldMenuOption(val glyph: String, val label: String, val tint: Color, val isDestructive: Boolean = false, val action: () -> Unit)

class HoldMenuRequest(
    val anchor: Rect,
    val finger: Offset,
    val rows: List<List<HoldMenuOption>>,
    val face: (@Composable () -> Unit)? = null,
    val isCard: Boolean = false,
    val onLanded: () -> Unit = {},
)

@Composable
fun HoldMenuHost(request: HoldMenuRequest?, onDismiss: () -> Unit, topRoom: Dp = 0.dp, bottomRoom: Dp = 0.dp) {
    var shown by remember { mutableStateOf<HoldMenuRequest?>(null) }
    var isRemoving by remember { mutableStateOf(false) }
    val presence = remember { Animatable(0f) }
    val travel = remember { Animatable(0f) }
    val swell = remember { Animatable(0f) }
    LaunchedEffect(request) {
        if (request != null) {
            isRemoving = false
            travel.snapTo(0f)
            swell.snapTo(LiftCharge.CHARGE_GROWTH)
            shown = request
            coroutineScope {
                launch { presence.animateTo(1f, tween(Motion.state, easing = Motion.powerTwoOut)) }
                launch {
                    swell.animateTo(BURST_SWELL, tween(Motion.liftBurst, easing = Motion.powerTwoOut))
                    swell.animateTo(0f, spring(BURST_DAMPING, BURST_STIFFNESS))
                }
                launch {
                    delay(Motion.liftBurst / 2L)
                    travel.animateTo(1f, spring(TRAVEL_DAMPING, TRAVEL_STIFFNESS))
                }
            }
        } else {
            val leaving = shown ?: return@LaunchedEffect
            val pills = leaving.rows.sumOf { it.size }
            coroutineScope {
                launch { delay((pills - 1).coerceAtLeast(0) * MENU_LEAVE_STAGGER + MENU_PILL_LEAVE) }
                launch { presence.animateTo(0f, tween(MENU_LEAVE, easing = Motion.powerTwoIn)) }
                if (isRemoving) {
                    launch { swell.animateTo(-1f, tween(Motion.liftReturn, easing = Motion.backIn)) }
                } else {
                    launch { swell.animateTo(0f, tween(Motion.liftReturn, easing = Motion.powerTwoOut)) }
                    launch { travel.animateTo(0f, tween(Motion.liftReturn, easing = Motion.powerThreeInOut)) }
                }
            }
            leaving.onLanded()
            shown = null
        }
    }
    if (request != null) {
        BackHandler(onBack = onDismiss)
        OverlayBack(onDismiss)
    }
    shown?.let { menu ->
        key(menu) {
            HoldMenuView(menu, presence, travel, swell, isLive = menu === request, onDismiss = onDismiss, onRemoving = { isRemoving = true }, topRoom = topRoom, bottomRoom = bottomRoom)
        }
    }
}

@Composable
private fun HoldMenuView(
    menu: HoldMenuRequest,
    presence: Animatable<Float, AnimationVector1D>,
    travel: Animatable<Float, AnimationVector1D>,
    swell: Animatable<Float, AnimationVector1D>,
    isLive: Boolean,
    onDismiss: () -> Unit,
    onRemoving: () -> Unit,
    topRoom: Dp,
    bottomRoom: Dp,
) {
    val density = LocalDensity.current
    val bars = WindowInsets.systemBars
    var armed by remember(menu) { mutableStateOf<HoldMenuOption?>(null) }
    LaunchedEffect(armed) {
        if (armed == null) return@LaunchedEffect
        delay(ARMED_MILLISECONDS)
        armed = null
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenWidth = constraints.maxWidth.toFloat()
        val screenHeight = constraints.maxHeight.toFloat()
        val face = menu.face
        val lifted = if (face == null) null else with(density) {
            val side = LIFT_SIDE.toPx()
            val top = bars.getTop(density) + (topRoom + LIFT_GAP).toPx()
            Rect(side, top, screenWidth - side, top + max(menu.anchor.height, LIFT_MINIMUM_HEIGHT.toPx()))
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = presence.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = MENU_SCRIM))
                .then(if (isLive) Modifier.pointerInput(Unit) { detectTapGestures { onDismiss() } } else Modifier),
        )
        val rows = menu.rows.filter { it.isNotEmpty() }
        val pill = with(density) { PILL_HEIGHT.toPx() }
        val gap = with(density) { MENU_GAP.toPx() }
        val safeBottom = screenHeight - bars.getBottom(density) - with(density) { (bottomRoom + MENU_GAP).toPx() }
        val stack = rows.size * pill + (rows.size - 1).coerceAtLeast(0) * gap
        val under = (lifted?.bottom ?: menu.anchor.bottom) + gap
        val top = under.coerceAtMost((safeBottom - stack).coerceAtLeast(under.coerceAtMost(safeBottom)))
        val count = rows.sumOf { it.size }
        val settledWidth = remember(menu) { intArrayOf(0) }
        val middle = (lifted ?: menu.anchor).center.x
        Layout(
            content = {
                var order = 0
                rows.forEach { row ->
                    row.forEach { option ->
                        MenuPill(option, isArmed = armed === option, order = order, count = count, isLive = isLive) {
                            if (option.isDestructive && armed !== option) {
                                armed = option
                            } else {
                                if (option.isDestructive) onRemoving()
                                onDismiss()
                                option.action()
                            }
                        }
                        order++
                    }
                }
            },
        ) { measurables, constraints ->
            val spacing = MENU_GAP.roundToPx()
            val margin = MENU_GAP.toPx()
            val widest = rows.maxOfOrNull { it.size } ?: 1
            val fit = ((constraints.maxWidth - 2 * spacing - (widest - 1) * spacing) / widest).coerceAtLeast(0)
            if (settledWidth[0] == 0) settledWidth[0] = measurables.maxOfOrNull { it.maxIntrinsicWidth(PILL_HEIGHT.roundToPx()) } ?: 0
            val pillWidth = settledWidth[0].coerceAtMost(fit)
            val placeables = measurables.map { it.measure(Constraints.fixed(pillWidth, PILL_HEIGHT.roundToPx())) }
            val menuWidth = widest * pillWidth + (widest - 1) * spacing
            val centre = middle.coerceIn(margin + menuWidth / 2f, (screenWidth - margin - menuWidth / 2f).coerceAtLeast(margin + menuWidth / 2f))
            layout(constraints.maxWidth, constraints.maxHeight) {
                var index = 0
                rows.forEachIndexed { rowIndex, row ->
                    val rowWidth = row.size * pillWidth + (row.size - 1) * spacing
                    var left = (centre - rowWidth / 2f).roundToInt()
                    val y = (top + rowIndex * (pill + gap)).roundToInt()
                    row.forEach { _ ->
                        placeables[index++].place(left, y)
                        left += pillWidth + spacing
                    }
                }
            }
        }
        if (face != null && lifted != null) LiftedFace(menu, lifted, travel, swell, face)
    }
}

@Composable
private fun LiftedFace(
    menu: HoldMenuRequest,
    lifted: Rect,
    travel: Animatable<Float, AnimationVector1D>,
    swell: Animatable<Float, AnimationVector1D>,
    face: @Composable () -> Unit,
) {
    val shape = Shapes.panel
    Box(
        Modifier
            .layout { measurable, constraints ->
                val box = lerp(menu.anchor, lifted, travel.value)
                val placeable = measurable.measure(Constraints.fixed(box.width.roundToInt().coerceAtLeast(0), box.height.roundToInt().coerceAtLeast(0)))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(box.left.roundToInt(), box.top.roundToInt()) }
            }
            .graphicsLayer {
                val scale = (1f + swell.value).coerceAtLeast(0f)
                scaleX = scale
                scaleY = scale
                alpha = (1f + swell.value).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin.Center
            }
            .drawWithContent {
                val surface = if (menu.isCard) 1f else travel.value.coerceIn(0f, 1f)
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(outline, Palette.card, alpha = surface)
                drawContent()
                drawOutline(outline, Palette.cardEdge, alpha = surface, style = Stroke(EDGE_WIDTH.toPx()))
            }
            .clip(shape),
        contentAlignment = Alignment.CenterStart,
    ) { face() }
}

@Composable
private fun MenuPill(option: HoldMenuOption, isArmed: Boolean, order: Int, count: Int, isLive: Boolean, onChosen: () -> Unit) {
    val context = LocalContext.current
    val appear = remember { Animatable(0f) }
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val chosen by rememberUpdatedState(onChosen)
    LaunchedEffect(isLive) {
        if (isLive) {
            delay(MENU_ENTER_DELAY + order * MENU_STAGGER)
            appear.animateTo(1f, spring(MENU_DAMPING, MENU_STIFFNESS))
        } else {
            delay((count - 1 - order).coerceAtLeast(0) * MENU_LEAVE_STAGGER)
            appear.animateTo(0f, tween(MENU_PILL_LEAVE, easing = Motion.powerTwoIn))
        }
    }
    val ink = if (option.isDestructive) Palette.destructive else Palette.textBright
    Row(
        Modifier
            .graphicsLayer {
                val shown = appear.value
                alpha = shown.coerceIn(0f, 1f)
                scaleX = (MENU_SHRINK + (1f - MENU_SHRINK) * shown) * press.value
                scaleY = scaleX
                translationY = (1f - shown) * -MENU_RISE.toPx()
                transformOrigin = TransformOrigin.Center
            }
            .clip(Shapes.capsule)
            .background(if (isArmed) Palette.destructive else PILL_FILL)
            .border(1.dp, if (isArmed) Palette.destructive else Palette.border, Shapes.capsule)
            .then(
                if (isLive) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            scope.launch { press.animateTo(MENU_PRESSED, tween(Motion.press, easing = Motion.powerTwoOut)) }
                            var isInside = true
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull() ?: break
                                isInside = change.position.x in 0f..size.width.toFloat() && change.position.y in 0f..size.height.toFloat()
                                if (!change.pressed) {
                                    if (isInside) change.consume()
                                    break
                                }
                            }
                            scope.launch { press.animateTo(1f, tween(Motion.release, easing = Motion.backOut)) }
                            if (isInside) {
                                Haptics.click(context)
                                chosen()
                            }
                        }
                    }
                } else Modifier,
            )
            .height(PILL_HEIGHT)
            .padding(horizontal = PILL_INSET),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (isArmed) {
            Row(Modifier.fitInside(), verticalAlignment = Alignment.CenterVertically) {
                Glyph("check", Palette.sunkenDeep, size = 19.dp)
                Row(Modifier.padding(start = 12.dp)) { ConfirmLabel() }
            }
        } else {
            Glyph(option.glyph, if (option.isDestructive) ink else option.tint, size = 19.dp)
            BasicText(option.label, Modifier.padding(start = 12.dp), style = TextStyle(fontFamily = Faces.sans, fontWeight = FontWeight.Medium, fontSize = LABEL_SIZE.sp, color = ink))
        }
    }
}

private fun Modifier.fitInside(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val width = min(placeable.width, constraints.maxWidth)
    val shrink = if (placeable.width > 0) width.toFloat() / placeable.width else 1f
    layout(width, placeable.height) {
        placeable.placeWithLayer((width - placeable.width) / 2, 0) {
            scaleX = shrink
            scaleY = shrink
            transformOrigin = TransformOrigin.Center
        }
    }
}

private val PILL_HEIGHT = 46.dp
private val PILL_FILL by lazy { Palette.panelSolid.copy(alpha = 0.94f) }
private val MENU_GAP = 8.dp
private val MENU_RISE = 16.dp
private val LIFT_SIDE = 12.dp
private val LIFT_GAP = 12.dp
private val LIFT_MINIMUM_HEIGHT = 72.dp
private val EDGE_WIDTH = 1.dp
private const val MENU_SCRIM = 0.3f
private const val MENU_SHRINK = 0.6f
private const val MENU_PRESSED = 0.94f
private const val MENU_DAMPING = 0.6f
private const val MENU_STIFFNESS = 1100f
private const val MENU_STAGGER = 28L
private const val MENU_ENTER_DELAY = 70L
private const val MENU_LEAVE = 130
private const val MENU_LEAVE_STAGGER = 10L
private const val MENU_PILL_LEAVE = 160
private val PILL_INSET = 18.dp
private const val BURST_SWELL = 0.09f
private const val BURST_DAMPING = 0.5f
private const val BURST_STIFFNESS = 520f
private const val TRAVEL_DAMPING = 0.64f
private const val TRAVEL_STIFFNESS = 420f
private const val ARMED_MILLISECONDS = 2400L
private const val LABEL_SIZE = 13
