package com.vaditim.notes.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay

class RevealTempo(val grow: Int, val retract: Int) {
    companion object {
        val full by lazy { RevealTempo(Motion.sweepGrow, Motion.sweepRetract) }
        val navigate by lazy { RevealTempo(Motion.navigateSweepGrow, Motion.navigateSweepRetract) }
    }
}

@Composable
fun LabelReveal(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    isRevealing: Boolean = true,
    delayMilliseconds: Int = 0,
    tempo: RevealTempo = RevealTempo.full,
) {
    val accent = LocalAccent.current
    val bar = remember(text) { Animatable(0f) }
    val opened = remember(text) { Animatable(if (isRevealing) 0f else 1f) }
    var isRetracting by remember(text) { mutableStateOf(false) }
    LaunchedEffect(text) {
        if (opened.value >= 1f) return@LaunchedEffect
        if (delayMilliseconds > 0) delay(delayMilliseconds.toLong())
        bar.animateTo(1f, tween(tempo.grow, easing = Motion.powerThreeInOut))
        opened.snapTo(1f)
        isRetracting = true
        bar.animateTo(0f, tween(tempo.retract, easing = Motion.powerThreeInOut))
    }
    Box(
        modifier.drawWithContent {
            val open = opened.value
            if (open > 0f) clipRect(right = size.width * open) { this@drawWithContent.drawContent() }
            val width = size.width * bar.value
            val overhang = size.height * OVERHANG
            if (width > 0f) drawRect(accent, Offset(if (isRetracting) size.width - width else 0f, -overhang), Size(width, size.height + overhang * 2f))
        },
    ) {
        BasicText(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private const val OVERHANG = 0.06f
