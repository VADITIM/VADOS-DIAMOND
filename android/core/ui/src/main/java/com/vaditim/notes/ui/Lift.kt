package com.vaditim.notes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.vaditim.notes.design.Haptics
import com.vaditim.notes.design.Motion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class LiftCharge(val value: Animatable<Float, AnimationVector1D>) {
    val scale: Float get() = 1f + CHARGE_GROWTH * value.value

    companion object {
        const val CHARGE_GROWTH = 0.05f
    }
}

@Composable
fun rememberLiftCharge(): LiftCharge = remember { LiftCharge(Animatable(0f)) }

@Composable
fun Modifier.liftOnHold(charge: LiftCharge, isEnabled: Boolean = true, onTap: () -> Unit, onLift: (Offset) -> Unit): Modifier {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tap by rememberUpdatedState(onTap)
    val lift by rememberUpdatedState(onLift)
    val enabled by rememberUpdatedState(isEnabled)
    return this
        .graphicsLayer {
            val scale = charge.scale
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(charge) {
            awaitEachGesture {
                val down = awaitFirstDown()
                var position = down.position
                val charging: Job? = if (enabled) scope.launch {
                    delay(Motion.liftChargeDelay.toLong())
                    charge.value.animateTo(1f, tween(Motion.menuHold - Motion.liftChargeDelay, easing = LinearEasing))
                } else null
                val outcome = withTimeoutOrNull(Motion.menuHold.toLong()) {
                    var settled: HoldOutcome? = null
                    while (settled == null) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        settled = when {
                            change == null || change.isConsumed -> HoldOutcome.CANCELLED
                            !change.pressed -> {
                                change.consume()
                                HoldOutcome.TAPPED
                            }
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop -> HoldOutcome.CANCELLED
                            else -> {
                                position = change.position
                                null
                            }
                        }
                    }
                    settled
                } ?: if (enabled) HoldOutcome.LIFTED else HoldOutcome.CANCELLED
                charging?.cancel()
                when (outcome) {
                    HoldOutcome.LIFTED -> {
                        Haptics.expand(context)
                        lift(position)
                        scope.launch {
                            delay(LIFT_SETTLE_MILLISECONDS)
                            charge.value.snapTo(0f)
                        }
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                    HoldOutcome.TAPPED -> {
                        scope.launch { charge.value.animateTo(0f, tween(Motion.release, easing = Motion.backOut)) }
                        tap()
                    }
                    HoldOutcome.CANCELLED -> scope.launch { charge.value.animateTo(0f, tween(Motion.release, easing = Motion.powerTwoOut)) }
                }
            }
        }
}

private enum class HoldOutcome { TAPPED, LIFTED, CANCELLED }

private const val LIFT_SETTLE_MILLISECONDS = 32L
