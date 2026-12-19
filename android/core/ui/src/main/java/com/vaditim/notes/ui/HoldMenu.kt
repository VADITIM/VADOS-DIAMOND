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
    val options: List<HoldMenuOption>,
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
            coroutineScope {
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
        if (face != null && lifted != null) LiftedFace(menu, lifted, travel, swell, face)
        val options = menu.options
        val pill = with(density) { PILL_HEIGHT.toPx() }
        val gap = with(density) { MENU_GAP.toPx() }
        val clear = with(density) { FINGER_CLEAR.toPx() }
        val safeTop = bars.getTop(density) + with(density) { (topRoom + MENU_GAP).toPx() }
        val safeBottom = screenHeight - bars.getBottom(density) - with(density) { (bottomRoom + MENU_GAP).toPx() }
        val stack = options.size * pill + (options.size - 1).coerceAtLeast(0) * gap
        val below = min(menu.anchor.bottom, menu.finger.y + clear) + gap
        val above = max(menu.anchor.top, menu.finger.y - clear) - gap
        val roomBelow = safeBottom - below
        val roomAbove = above - safeTop
        val isUpperHalf = menu.finger.y < screenHeight / 2f
        val isLeft = menu.finger.x < screenWidth / 2f
        val prefersDownward = when {
            isUpperHalf && roomBelow >= stack -> true
            !isUpperHalf && roomAbove >= stack -> false
            else -> roomBelow >= roomAbove
        }
        val nearTop = if (prefersDownward) below.coerceAtMost(safeBottom - stack) else (above - stack).coerceAtLeast(safeTop)
        val clashes = lifted != null && nearTop < lifted.bottom + gap && nearTop + stack > lifted.top - gap
        val isDownward = prefersDownward || clashes
        val top = if (clashes && lifted != null) lifted.bottom + gap * UNDER_LIFT_GAPS else nearTop
        val ordered = if (isDownward) options else options.reversed()
        Column(
            Modifier.layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val margin = MENU_GAP.toPx()
                val left = when {
                    clashes && lifted != null -> if (isLeft) lifted.left else lifted.right - placeable.width
                    isLeft -> menu.finger.x - SIDE_REACH.toPx()
                    else -> menu.finger.x + SIDE_REACH.toPx() - placeable.width
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(left.coerceIn(margin, (screenWidth - placeable.width - margin).coerceAtLeast(margin)).roundToInt(), top.roundToInt())
                }
            },
            verticalArrangement = Arrangement.spacedBy(MENU_GAP),
            horizontalAlignment = if (isLeft) Alignment.Start else Alignment.End,
        ) {
            ordered.forEachIndexed { index, option ->
                val order = if (isDownward) index else ordered.size - 1 - index
                MenuPill(option, isArmed = armed === option, order, isDownward, isLeft, isLive) {
                    if (option.isDestructive && armed !== option) {
                        armed = option
                    } else {
                        if (option.isDestructive) onRemoving()
                        onDismiss()
                        option.action()
                    }
                }
            }
        }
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
private fun MenuPill(option: HoldMenuOption, isArmed: Boolean, order: Int, isDownward: Boolean, isLeft: Boolean, isLive: Boolean, onChosen: () -> Unit) {
    val context = LocalContext.current
    val appear = remember { Animatable(0f) }
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val chosen by rememberUpdatedState(onChosen)
    LaunchedEffect(Unit) {
        delay(MENU_ENTER_DELAY + order * MENU_STAGGER)
        appear.animateTo(1f, spring(MENU_DAMPING, MENU_STIFFNESS))
    }
    val ink = if (option.isDestructive) Palette.destructive else Palette.textBright
    Row(
        Modifier
            .graphicsLayer {
                val shown = appear.value
                alpha = shown.coerceIn(0f, 1f)
                scaleX = (MENU_SHRINK + (1f - MENU_SHRINK) * shown) * press.value
                scaleY = scaleX
                translationY = (1f - shown) * MENU_RISE.toPx() * if (isDownward) -1f else 1f
                transformOrigin = TransformOrigin(if (isLeft) 0f else 1f, if (isDownward) 0f else 1f)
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
            .padding(start = 16.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isArmed) {
            Glyph("check", Palette.sunkenDeep, size = 19.dp)
            Row(Modifier.padding(start = 12.dp)) { ConfirmLabel() }
        } else {
            Glyph(option.glyph, if (option.isDestructive) ink else option.tint, size = 19.dp)
            BasicText(option.label, Modifier.padding(start = 12.dp), style = TextStyle(fontFamily = Faces.sans, fontWeight = FontWeight.Medium, fontSize = LABEL_SIZE.sp, color = ink))
        }
    }
}

private val PILL_HEIGHT = 46.dp
private val PILL_FILL by lazy { Palette.panelSolid.copy(alpha = 0.94f) }
private val MENU_GAP = 8.dp
private val FINGER_CLEAR = 44.dp
private val SIDE_REACH = 28.dp
private val MENU_RISE = 16.dp
private val LIFT_SIDE = 12.dp
private val LIFT_GAP = 12.dp
private val LIFT_MINIMUM_HEIGHT = 64.dp
private val EDGE_WIDTH = 1.dp
private const val UNDER_LIFT_GAPS = 1.5f
private const val MENU_SCRIM = 0.3f
private const val MENU_SHRINK = 0.6f
private const val MENU_PRESSED = 0.94f
private const val MENU_DAMPING = 0.6f
private const val MENU_STIFFNESS = 1100f
private const val MENU_STAGGER = 28L
private const val MENU_ENTER_DELAY = 70L
private const val MENU_LEAVE = 130
private const val BURST_SWELL = 0.12f
private const val BURST_DAMPING = 0.5f
private const val BURST_STIFFNESS = 520f
private const val TRAVEL_DAMPING = 0.78f
private const val TRAVEL_STIFFNESS = 340f
private const val ARMED_MILLISECONDS = 2400L
private const val LABEL_SIZE = 13
