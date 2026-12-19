package com.vaditim.notes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.pressable
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class HueColor(val hue: Float, val saturation: Float, val value: Float) {
    val color: Color get() = Color.hsv(hue, saturation, value)
    val hex: String get() = "#%06X".format(color.toArgb() and 0xFFFFFF)

    companion object {
        fun of(hex: String): HueColor {
            val parsed = runCatching { com.vaditim.notes.vault.Tokens.parseColor(hex) }.getOrDefault(WHITE)
            val channels = FloatArray(3)
            android.graphics.Color.colorToHSV(parsed.toInt() or OPAQUE, channels)
            return HueColor(channels[0], channels[1], channels[2])
        }
    }
}

@Composable
fun HueDisc(color: HueColor, onPick: (HueColor) -> Unit, modifier: Modifier = Modifier, diameter: Dp = 200.dp) {
    val currentColor by rememberUpdatedState(color)
    val currentOnPick by rememberUpdatedState(onPick)
    Box(
        modifier
            .size(diameter)
            .pointerInput(Unit) {
                val radius = min(size.width, size.height) / 2f
                val centre = Offset(size.width / 2f, size.height / 2f)
                fun pick(at: Offset) {
                    val horizontal = at.x - centre.x
                    val vertical = at.y - centre.y
                    val hue = (Math.toDegrees(atan2(vertical, horizontal).toDouble()).toFloat() + FULL_TURN) % FULL_TURN
                    val saturation = (hypot(horizontal, vertical) / radius).coerceIn(0f, 1f)
                    val value = if (currentColor.value < DARK_FLOOR) 1f else currentColor.value

                    currentOnPick(HueColor(hue, saturation, value))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pick(down.position)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.filter { it.pressed }.forEach {
                            pick(it.position)
                            it.consume()
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .drawBehind {
                val radius = size.minDimension / 2f
                val centre = Offset(size.width / 2f, size.height / 2f)
                drawCircle(Brush.sweepGradient(List(HUE_STOPS) { Color.hsv(it * HUE_STEP % FULL_TURN, 1f, 1f) }, centre), radius, centre)
                val grey = Color.White
                drawCircle(Brush.radialGradient(listOf(grey, grey.copy(alpha = 0f)), centre, radius), radius, centre)
                drawCircle(Palette.border, radius, centre, style = Stroke(1.dp.toPx()))
                val angle = Math.toRadians(color.hue.toDouble())
                val at = Offset(centre.x + cos(angle).toFloat() * color.saturation * radius, centre.y + sin(angle).toFloat() * color.saturation * radius)
                drawCircle(color.color, KNOB.toPx(), at)
                drawCircle(Color.White, KNOB.toPx(), at, style = Stroke(KNOB_RING.toPx()))
            },
    )
}

@Composable
fun BrightnessBar(color: HueColor, onPick: (HueColor) -> Unit, modifier: Modifier = Modifier) {
    val currentColor by rememberUpdatedState(color)
    val currentOnPick by rememberUpdatedState(onPick)
    Box(
        modifier
            .fillMaxWidth()
            .height(BAR_HEIGHT)
            .pointerInput(Unit) {
                val inset = BAR_HEIGHT.toPx() / 2f
                fun pick(at: Offset) {
                    val value = ((at.x - inset) / (size.width - inset * 2f)).coerceIn(0f, 1f)
                    currentOnPick(HueColor(currentColor.hue, currentColor.saturation, value))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pick(down.position)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.filter { it.pressed }.forEach {
                            pick(it.position)
                            it.consume()
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .drawBehind {
                val corner = CornerRadius(size.height / 2f)
                drawRoundRect(Brush.horizontalGradient(listOf(Color.Black, Color.hsv(color.hue, color.saturation, 1f))), cornerRadius = corner)
                drawRoundRect(Palette.border, cornerRadius = corner, style = Stroke(1.dp.toPx()))
                val inset = size.height / 2f
                val at = Offset(inset + (size.width - inset * 2f) * color.value, size.height / 2f)
                drawCircle(color.color, size.height / 2f - 2.dp.toPx(), at)
                drawCircle(Color.White, size.height / 2f - 2.dp.toPx(), at, style = Stroke(KNOB_RING.toPx()))
            },
    )
}

@Composable
fun HuePicker(hex: String, onPick: (String) -> Unit, modifier: Modifier = Modifier, diameter: Dp = 200.dp, presets: List<String> = emptyList()) {
    var held by remember { mutableStateOf(HueColor.of(hex)) }
    if (!held.hex.equals(hex, ignoreCase = true)) held = HueColor.of(hex)
    fun choose(next: HueColor) {
        held = next
        onPick(next.hex)
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        HueDisc(held, ::choose, diameter = diameter)
        BrightnessBar(held, ::choose)
        if (presets.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                presets.forEach { preset ->
                    val isActive = preset.equals(held.hex, ignoreCase = true)
                    Box(
                        Modifier
                            .pressable(onClick = { choose(HueColor.of(preset)) })
                            .size(PRESET_SIZE)
                            .clip(Shapes.capsule)
                            .background(Color(com.vaditim.notes.vault.Tokens.parseColor(preset)))
                            .border(if (isActive) 2.dp else 1.dp, if (isActive) Palette.textBright else Palette.border, Shapes.capsule),
                    )
                }
            }
        }
    }
}

@Composable
fun ColorRow(label: String, hex: String, onPick: (String) -> Unit, presets: List<String> = emptyList()) {
    var isOpen by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(Shapes.field).background(Palette.sunken)) {
        Row(
            Modifier.fillMaxWidth().pressable(onClick = { isOpen = !isOpen }, pressedScale = ROW_PRESS).padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(SWATCH).clip(Shapes.capsule).background(Color(com.vaditim.notes.vault.Tokens.parseColor(hex))).border(1.dp, Palette.border, Shapes.capsule))
            BasicText(label, style = Type.row.copy(fontSize = Type.row.fontSize * LABEL_SCALE), modifier = Modifier.weight(1f))
            BasicText(hex.uppercase(), style = Type.microLabel)
            Glyph(if (isOpen) "minus" else "plus", Palette.textMuted, size = 16.dp)
        }
        AnimatedVisibility(
            isOpen,
            enter = expandVertically(tween(Motion.overlayEnter, easing = Motion.powerTwoOut)) + fadeIn(tween(Motion.overlayEnter)),
            exit = shrinkVertically(tween(Motion.overlayLeave, easing = Motion.powerTwoIn)) + fadeOut(tween(Motion.overlayLeave)),
        ) {
            HuePicker(hex, onPick, Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 18.dp), presets = presets)
        }
    }
}

private const val FULL_TURN = 360f
private const val WHITE = 0xFFFFFFFFL
private const val OPAQUE = 0xFF000000.toInt()
private const val HUE_STOPS = 13
private const val HUE_STEP = 30f
private const val DARK_FLOOR = 0.05f
private const val LABEL_SCALE = 0.92f
private const val ROW_PRESS = 0.98f
private val KNOB = 11.dp
private val KNOB_RING = 3.dp
private val BAR_HEIGHT = 26.dp
private val PRESET_SIZE = 26.dp
private val SWATCH = 24.dp
