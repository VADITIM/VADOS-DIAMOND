package com.vaditim.notes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay
import kotlin.math.floor
import kotlin.math.pow

@Composable
fun SymbolText(text: String, style: TextStyle, modifier: Modifier = Modifier, typesIn: Boolean = false, delayMilliseconds: Int = 0) {
    var shown by remember { mutableStateOf(text) }
    var isErasing by remember { mutableStateOf(false) }
    val elapsed = remember { Animatable(if (typesIn) 0f else spanOf(text.length, TYPE_STAGGER, TYPE_SPIN)) }
    LaunchedEffect(text) {
        if (text == shown && !isErasing) {
            val type = spanOf(text.length, TYPE_STAGGER, TYPE_SPIN)
            if (elapsed.value < type) {
                delay(delayMilliseconds.toLong())
                elapsed.animateTo(type, tween(type.toInt(), easing = LinearEasing))
            }
            return@LaunchedEffect
        }
        if (shown.isNotEmpty()) {
            isErasing = true
            val erase = spanOf(shown.length, ERASE_STAGGER, ERASE_SPIN)
            elapsed.snapTo(0f)
            elapsed.animateTo(erase, tween(erase.toInt(), easing = LinearEasing))
        }
        isErasing = false
        shown = text
        val type = spanOf(text.length, TYPE_STAGGER, TYPE_SPIN)
        elapsed.snapTo(0f)
        elapsed.animateTo(type, tween(type.toInt(), easing = LinearEasing))
    }
    Row(modifier) {
        shown.forEachIndexed { index, character ->
            val local = if (isErasing) {
                1f - (elapsed.value - (shown.length - 1 - index) * ERASE_STAGGER) / ERASE_SPIN
            } else {
                (elapsed.value - index * TYPE_STAGGER) / TYPE_SPIN
            }
            val isVisible = local > 0f
            val isResolved = local >= 1f || local >= SETTLE
            val step = floor(local.coerceIn(0f, 1f) / SETTLE * CYCLES).toInt()
            val eased = 1f - (1f - local.coerceIn(0f, 1f)).pow(3)
            val face = when {
                character == ' ' -> ' '
                isResolved -> character
                else -> SYMBOLS[(index * 7 + step * 3) % SYMBOLS.length]
            }
            BasicText(
                face.toString(),
                style = style,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    alpha = if (isVisible) 1f else 0f
                    rotationZ = if (local in 0f..1f) (1f - eased) * FULL_TURN else 0f
                },
            )
        }
    }
}

private fun spanOf(count: Int, stagger: Float, spin: Float): Float = if (count > 0) (count - 1) * stagger + spin else 0f

private const val SYMBOLS = "&$~|=+-/\\#*%"
private const val TYPE_STAGGER = 45f
private const val TYPE_SPIN = 260f
private const val ERASE_STAGGER = 22f
private const val ERASE_SPIN = 150f
private const val SETTLE = 0.65f
private const val CYCLES = 4f
private const val FULL_TURN = 360f
