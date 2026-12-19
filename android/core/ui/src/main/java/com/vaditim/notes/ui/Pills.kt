package com.vaditim.notes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.Haptics
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.glass
import com.vaditim.notes.design.pressable
import kotlinx.coroutines.delay

@Composable
fun ActionPill(glyph: String, label: String?, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.pressable(onClick = onClick).glass(Shapes.capsule).padding(horizontal = if (label == null) 14.dp else 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(glyph, tint, size = 20.dp)
        if (label != null) BasicText(label.uppercase(), style = Type.action.copy(color = tint))
    }
}

class UndoOffer(val message: String, val revert: (() -> Unit)? = null, val durationMilliseconds: Int = Motion.undo)

@Composable
fun UndoPill(offer: UndoOffer?, onExpired: (UndoOffer) -> Unit, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(offer) }
    if (offer != null) shown = offer
    LaunchedEffect(offer) {
        if (offer != null) {
            delay(offer.durationMilliseconds.toLong())
            onExpired(offer)
        }
    }
    AnimatedVisibility(
        visible = offer != null,
        modifier = modifier,
        enter = fadeIn(tween(Motion.overlayEnter, easing = Motion.powerTwoOut)) + slideInVertically(tween(Motion.overlayEnter, easing = Motion.backOut)) { it },
        exit = fadeOut(tween(Motion.overlayLeave, easing = Motion.powerTwoIn)) + slideOutVertically(tween(Motion.overlayLeave, easing = Motion.powerTwoIn)) { it },
    ) {
        val current = shown ?: return@AnimatedVisibility
        UndoContent(current, onUndo = onExpired, modifier = Modifier.heightIn(min = UNDO_PILL_HEIGHT).clip(Shapes.capsule).background(Palette.panelSolid))
    }
}

@Composable
fun UndoContent(offer: UndoOffer, onUndo: (UndoOffer) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val revert = offer.revert
    Row(
        modifier.padding(start = 18.dp, end = if (revert != null) 4.dp else 18.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(offer.message, style = Type.value.copy(color = Palette.textBright), maxLines = 1)
        if (revert != null) {
            BarButton("undo", LocalAccent.current, onClick = {
                Haptics.confirm(context)
                revert()
                onUndo(offer)
            })
        }
    }
}

@Composable
fun ConfirmLabel() {
    BasicText(
        "CONFIRM",
        style = Type.action.copy(color = Palette.sunkenDeep, fontSize = Type.action.fontSize * CONFIRM_GROWTH, letterSpacing = Type.action.letterSpacing * CONFIRM_GROWTH),
    )
}

private val UNDO_PILL_HEIGHT = 52.dp
private const val CONFIRM_GROWTH = 1.2f
