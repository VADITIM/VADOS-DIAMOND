package com.vaditim.notes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Haptics
import com.vaditim.notes.design.Motion
import kotlinx.coroutines.launch

@Composable
fun SwipeBack(onBack: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val leave by rememberUpdatedState(onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val travel = remember { Animatable(0f) }
    val leaving = remember { BooleanArray(1) }
    Box(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (leaving[0]) return@awaitEachGesture
                val velocity = VelocityTracker()
                velocity.addPointerInputChange(down)
                val reach = size.width * LEAVE_SHARE
                var distance = 0f
                var isPast = false
                fun follow(next: Float) {
                    distance = next.coerceIn(0f, size.width.toFloat())
                    val shown = distance
                    scope.launch { travel.snapTo(shown) }
                    if (distance >= reach != isPast) {
                        isPast = !isPast
                        if (isPast) Haptics.tick(context)
                    }
                }
                val claimed = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                    if (over > 0f) {
                        change.consume()
                        follow(over)
                    }
                } ?: return@awaitEachGesture
                velocity.addPointerInputChange(claimed)
                val isReleased = horizontalDrag(claimed.id) { change ->
                    velocity.addPointerInputChange(change)
                    follow(distance + change.positionChange().x)
                    change.consume()
                }
                val speed = velocity.calculateVelocity().x
                val isLeaving = isReleased && (speed > FLING_SPEED.toPx() || isPast && speed > -FLING_SPEED.toPx())
                val width = size.width.toFloat()
                if (isLeaving) leaving[0] = true
                scope.launch {
                    if (isLeaving) {
                        Haptics.confirm(context)
                        travel.animateTo(width, tween(Motion.state, easing = Motion.powerTwoOut))
                        leave()
                    } else {
                        travel.animateTo(0f, spring(RETURN_DAMPING, RETURN_STIFFNESS))
                    }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = travel.value }, content = content)
    }
}

private const val LEAVE_SHARE = 0.33f
private val FLING_SPEED = 600.dp
private const val RETURN_DAMPING = 0.85f
private const val RETURN_STIFFNESS = 500f
