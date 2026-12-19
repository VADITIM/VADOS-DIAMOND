package com.vaditim.notes.canvas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.glass
import com.vaditim.notes.ui.HuePicker
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ColorWheel(isOpen: Boolean, anchor: Rect, selected: String?, presets: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val presence = remember { Animatable(0f) }
    var isComposed by remember { mutableStateOf(false) }
    LaunchedEffect(isOpen) {
        if (isOpen) {
            isComposed = true
            presence.animateTo(1f, spring(PLATE_DAMPING, PLATE_STIFFNESS))
        } else if (isComposed) {
            presence.animateTo(0f, tween(Motion.overlayLeave, easing = Motion.powerTwoIn))
            isComposed = false
        }
    }
    if (!isComposed || anchor == Rect.Zero) return
    val density = LocalDensity.current
    val plateWidth = with(density) { PLATE_WIDTH.toPx() }
    val plateHeight = with(density) { PLATE_HEIGHT.toPx() }
    val margin = with(density) { EDGE_MARGIN.toPx() }
    val gap = with(density) { WHEEL_GAP.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = constraints.maxWidth.toFloat()
        val centre = Offset(
            anchor.center.x.coerceIn(plateWidth / 2f + margin, width - plateWidth / 2f - margin),
            anchor.top - gap - plateHeight / 2f,
        )
        Box(
            Modifier
                .fillMaxSize()
                .then(if (isOpen) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss) else Modifier),
        )
        Box(
            Modifier
                .placedAt(centre, plateWidth, plateHeight)
                .graphicsLayer {
                    val shown = presence.value
                    scaleX = shown.coerceAtLeast(0f)
                    scaleY = shown.coerceAtLeast(0f)
                    alpha = shown.coerceIn(0f, 1f)
                    translationX = (anchor.center.x - centre.x) * (1f - shown)
                    translationY = (anchor.center.y - centre.y) * (1f - shown)
                }
                .glass(Shapes.panel)
                .size(PLATE_WIDTH, PLATE_HEIGHT)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
            contentAlignment = Alignment.Center,
        ) {
            HuePicker(selected ?: presets.firstOrNull() ?: "#FFFFFF", onPick, Modifier.padding(18.dp), diameter = DISC_SIZE, presets = presets)
        }
    }
}

private fun Modifier.placedAt(centre: Offset, width: Float, height: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place((centre.x - width / 2f).roundToInt(), (centre.y - height / 2f).roundToInt())
    }
}

@Composable
fun InkDot(color: Color, isOpen: Boolean) {
    val turn by androidx.compose.animation.core.animateFloatAsState(if (isOpen) 1f else 0f, tween(Motion.state, easing = Motion.backOut), label = "ink-dot")
    Box(
        Modifier
            .graphicsLayer {
                val scale = 1f - DOT_SHRINK * turn
                scaleX = scale
                scaleY = scale
            }
            .size(DOT_SIZE)
            .clip(Shapes.capsule)
            .background(color)
            .border(1.dp, Palette.border, Shapes.capsule),
    )
}

private val PLATE_WIDTH = 252.dp
private val PLATE_HEIGHT = 318.dp
private val DISC_SIZE = 196.dp
private val EDGE_MARGIN = 12.dp
private val WHEEL_GAP = 14.dp
private val DOT_SIZE = 26.dp
private const val DOT_SHRINK = 0.25f
private const val PLATE_DAMPING = 0.72f
private const val PLATE_STIFFNESS = 420f
