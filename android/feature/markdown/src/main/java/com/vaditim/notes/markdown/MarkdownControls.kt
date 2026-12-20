package com.vaditim.notes.markdown

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Faces
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.LineSpacing
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Preferences
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.TextFace
import com.vaditim.notes.design.TextSize
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.glass
import com.vaditim.notes.design.pressable
import com.vaditim.notes.ui.TopButton
import kotlinx.coroutines.delay

internal fun faceOf(face: TextFace): FontFamily = when (face) {
    TextFace.SANS -> Faces.sans
    TextFace.SERIF -> FontFamily.Serif
    TextFace.MONO -> Faces.code
}

@Composable
internal fun BoxScope.MarkdownControls(onPicture: () -> Unit) {
    val accent = LocalAccent.current
    val isRendered by Preferences.isMarkdownRendered
    var isOpen by remember { mutableStateOf(false) }
    val renderPop = rememberPop(0)
    val settingsPop = rememberPop(1)
    val picturePop = rememberPop(2)
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .statusBarsPadding()
            .padding(top = RENDER_TOP, end = 16.dp)
            .graphicsLayer { pop(renderPop.value) },
    ) {
        TopButton(onClick = { Preferences.setMarkdownRendered(!isRendered) }) {
            Glyph(if (isRendered) "eye" else "code", if (isRendered) accent else Palette.textBright, size = 20.dp)
        }
    }
    val stripWidth = LocalConfiguration.current.screenWidthDp.dp - STRIP_ROOM
    Row(
        Modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .imePadding()
            .padding(end = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(end = 8.dp).graphicsLayer { pop(picturePop.value) }) {
            TopButton(onClick = onPicture) { Glyph("image", Palette.textBright, size = 20.dp) }
        }
        AnimatedVisibility(
            isOpen,
            enter = expandHorizontally(tween(Motion.state, easing = Motion.powerTwoOut), expandFrom = Alignment.End) + fadeIn(tween(Motion.state, Motion.press)),
            exit = shrinkHorizontally(tween(Motion.release, easing = Motion.powerTwoIn), shrinkTowards = Alignment.End) + fadeOut(tween(Motion.press)),
        ) {
            Row(Modifier.padding(end = 8.dp).widthIn(max = stripWidth).glass(Shapes.capsule)) {
                SettingsStrip()
            }
        }
        Box(Modifier.graphicsLayer { pop(settingsPop.value) }) {
            TopButton(onClick = { isOpen = !isOpen }) {
                Glyph(if (isOpen) "close" else "text_size", if (isOpen) accent else Palette.textBright, size = 20.dp)
            }
        }
    }
}

@Composable
private fun SettingsStrip() {
    val textSize by Preferences.textSize
    val isStyled by Preferences.isStyledWhileTyping
    val textFace by Preferences.textFace
    val lineSpacing by Preferences.lineSpacing
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextSize.entries.forEach { size -> StripChip(size.name.take(1), size == textSize) { Preferences.setTextSize(size) } }
        StripDivider()
        TextFace.entries.forEach { face -> StripChip(face.name, face == textFace) { Preferences.setTextFace(face) } }
        StripDivider()
        LineSpacing.entries.forEach { spacing -> StripChip(spacing.name, spacing == lineSpacing) { Preferences.setLineSpacing(spacing) } }
        StripDivider()
        StripChip("Style", isStyled) { Preferences.setStyledWhileTyping(!isStyled) }
    }
}

@Composable
private fun StripChip(label: String, isOn: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val ground by animateColorAsState(if (isOn) accent.copy(alpha = CHIP_WASH) else Color.Transparent, tween(Motion.state), label = "strip-ground")
    val ink by animateColorAsState(if (isOn) accent else Palette.textMuted, tween(Motion.state), label = "strip-ink")
    Box(
        Modifier.pressable(onClick = onClick).clip(Shapes.capsule).background(ground).height(CHIP_HEIGHT).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { BasicText(label.uppercase(), style = Type.action.copy(color = ink)) }
}

@Composable
private fun StripDivider() {
    Spacer(Modifier.padding(horizontal = 4.dp).width(1.dp).height(DIVIDER_HEIGHT).background(Palette.divider))
}

@Composable
private fun rememberPop(rank: Int): Animatable<Float, *> {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((Motion.sectionEnterDelay + Motion.sectionEnter + rank * Motion.explorerRowStagger).toLong())
        pop.animateTo(1f, tween(Motion.state, easing = Motion.backOut))
    }
    return pop
}

private fun androidx.compose.ui.graphics.GraphicsLayerScope.pop(share: Float) {
    alpha = share.coerceIn(0f, 1f)
    scaleX = share
    scaleY = share
    rotationZ = (1f - share) * POP_TURN
}

private val RENDER_TOP = 62.dp
private val STRIP_ROOM = 84.dp
private val CHIP_HEIGHT = 34.dp
private val DIVIDER_HEIGHT = 18.dp
private const val CHIP_WASH = 0.16f
private const val POP_TURN = -90f
