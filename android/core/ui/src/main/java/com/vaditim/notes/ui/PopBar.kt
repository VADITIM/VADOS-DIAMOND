package com.vaditim.notes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.glass
import com.vaditim.notes.design.pressable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

val LocalButtonPop = staticCompositionLocalOf<Modifier> { Modifier }

val TopEnter by lazy { fadeIn(tween(Motion.state)) + scaleIn(tween(Motion.state, easing = Motion.backOut), initialScale = 0f) }
val TopExit by lazy { fadeOut(tween(Motion.state, easing = Motion.powerTwoIn)) + scaleOut(tween(Motion.state, easing = Motion.backIn), targetScale = 0f) }
internal val PopIn by lazy { scaleIn(tween(Motion.state, delayMillis = Motion.state, easing = Motion.backOut), initialScale = 0f) }
internal val PopOut by lazy { scaleOut(tween(Motion.state, easing = Motion.backIn), targetScale = 0f) }
internal val UpperItemIn by lazy { scaleIn(tween(ITEMS_IN, delayMillis = ITEMS_IN_DELAY, easing = Motion.backOut), initialScale = 0f) }
internal val UpperItemOut by lazy { scaleOut(tween(ITEMS_OUT_DURATION, easing = Motion.backIn), targetScale = 0f) }

@Composable
fun BarButton(glyph: String, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    Box(
        LocalButtonPop.current.then(modifier).pressable(onClick = onClick, onLongClick = onLongClick).clip(Shapes.capsule).size(width = 56.dp, height = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Glyph(glyph, tint)
    }
}

@Composable
fun BarLabel(label: String, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ink by animateColorAsState(tint, tween(Motion.state), label = "bar-label")
    Box(
        LocalButtonPop.current.then(modifier).pressable(onClick = onClick).clip(Shapes.capsule).size(width = 56.dp, height = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = Type.action.copy(color = ink, fontSize = LABEL_SIZE, fontWeight = FontWeight.Bold, letterSpacing = LABEL_SPACING))
    }
}

@Composable
fun OptionalButton(isShown: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        isShown,
        enter = expandHorizontally(tween(Motion.state * 2, easing = Motion.powerThreeInOut), expandFrom = Alignment.CenterHorizontally, clip = false) +
            scaleIn(tween(Motion.state, Motion.state, Motion.backOut), initialScale = 0f),
        exit = scaleOut(tween(Motion.state, easing = Motion.backIn), targetScale = 0f) +
            shrinkHorizontally(tween(Motion.state * 2, easing = Motion.powerThreeInOut), shrinkTowards = Alignment.CenterHorizontally, clip = false),
    ) { content() }
}

@Composable
fun <T> NavBar(options: List<T>, active: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, hasGlass: Boolean = true, washAlpha: (() -> Float)? = null, outerPadding: Dp? = null, itemPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 13.dp), label: @Composable (T) -> Unit) {
    val spans = remember { mutableStateMapOf<T, Pair<Float, Float>>() }
    val left = remember { Animatable(Float.NaN) }
    val right = remember { Animatable(Float.NaN) }
    val target = spans[active]
    val slidTo = remember { arrayOfNulls<Any>(1) }
    LaunchedEffect(active, target) {
        val (toLeft, toRight) = target ?: return@LaunchedEffect
        if (left.value.isNaN() || slidTo[0] == active) {
            slidTo[0] = active
            left.snapTo(toLeft)
            right.snapTo(toRight)
            return@LaunchedEffect
        }
        slidTo[0] = active
        val isMovingRight = toRight > right.value
        val lead = tween<Float>(Motion.navSlide, easing = Motion.powerTwoOut)
        val trail = tween<Float>(Motion.navSlide, Motion.navTrail, Motion.powerTwoOut)
        coroutineScope {
            launch { left.animateTo(toLeft, if (isMovingRight) trail else lead) }
            launch { right.animateTo(toRight, if (isMovingRight) lead else trail) }
        }
    }
    val wash = Palette.pressedWash
    val itemModifier = LocalButtonPop.current
    val barWash = LocalWashAlpha.current
    val washOf = washAlpha ?: barWash
    Row(
        modifier
            .then(if (hasGlass) Modifier.glass(Shapes.capsule) else Modifier)
            .padding(outerPadding ?: if (hasGlass) 5.dp else 0.dp)
            .drawBehind {
                if (left.value.isNaN()) return@drawBehind
                drawRoundRect(wash, Offset(left.value, 0f), Size(right.value - left.value, size.height), CornerRadius(size.height / 2f), alpha = washOf())
            },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { option ->
            val labelScale by animateFloatAsState(if (option == active) ACTIVE_SCALE else 1f, tween(Motion.navSlide, easing = Motion.backOut), label = "nav-label")
            Box(
                itemModifier
                    .onPlaced { placed -> spans[option] = placed.positionInParent().x.let { it to it + placed.size.width } }
                    .pressable(onClick = { onSelect(option) })
                    .padding(itemPadding),
            ) {
                Box(Modifier.graphicsLayer { scaleX = labelScale; scaleY = labelScale }) { label(option) }
            }
        }
    }
}

@Composable
fun ColorDot(color: Color, isActive: Boolean, onClick: () -> Unit, diameter: Dp = 18.dp) {
    val ring by animateFloatAsState(if (isActive) 1f else 0f, tween(Motion.state, easing = Motion.backOut), label = "dot-ring")
    Box(
        LocalButtonPop.current
            .pressable(onClick = onClick)
            .size(width = 48.dp, height = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(diameter)
                .graphicsLayer {
                    val grow = 1f + ring * DOT_GROWTH
                    scaleX = grow
                    scaleY = grow
                }
                .clip(Shapes.capsule)
                .background(color),
        )
    }
}

private const val ACTIVE_SCALE = 1.06f
private val LABEL_SIZE = 15.sp
private val LABEL_SPACING = 1.sp
private const val DOT_GROWTH = 0.25f
