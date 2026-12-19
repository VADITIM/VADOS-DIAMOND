package com.vaditim.notes.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

@Composable
fun Modifier.pressable(onClick: () -> Unit, pressedScale: Float = 0.95f, onLongClick: (() -> Unit)? = null, isEnabled: Boolean = true): Modifier {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = if (isPressed) tween(Motion.press, easing = Motion.powerTwoOut) else tween(Motion.release, easing = Motion.backOut),
        label = "press",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = isEnabled,
            onLongClick = onLongClick?.let { longClick -> { Haptics.tick(context); longClick() } },
            onClick = { Haptics.tick(context); onClick() },
        )
}
