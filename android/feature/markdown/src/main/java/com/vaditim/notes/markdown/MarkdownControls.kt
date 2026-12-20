package com.vaditim.notes.markdown

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.LineSpacing
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Preferences
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.TextSize
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.glass
import com.vaditim.notes.design.pressable
import com.vaditim.notes.ui.TopButton
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private class EditAction(val glyph: String?, val label: String, val edit: (TextFieldValue) -> TextFieldValue)

private val markdownActions = listOf(
    EditAction("bold", "Bold") { MarkdownEditing.wrap(it, "**") },
    EditAction("italic", "Italic") { MarkdownEditing.wrap(it, "*") },
    EditAction("underline", "Underline") { MarkdownEditing.wrap(it, "<u>", "</u>") },
    EditAction("strikethrough", "Strike") { MarkdownEditing.wrap(it, "~~") },
    EditAction("heading", "Heading") { MarkdownEditing.cycleHeading(it) },
    EditAction("list_bullet", "List") { MarkdownEditing.toggleLinePrefix(it, "- ", listOf("1. ", "- [ ] ", "- [x] ")) },
    EditAction("list_numbered", "Numbered") { MarkdownEditing.toggleLinePrefix(it, "1. ", listOf("- ", "- [ ] ", "- [x] ")) },
    EditAction("check", "Task") { MarkdownEditing.toggleLinePrefix(it, "- [ ] ", listOf("- [x] ", "- ", "1. ")) },
    EditAction(null, ">") { MarkdownEditing.toggleLinePrefix(it, "> ") },
    EditAction("code", "Code") { MarkdownEditing.wrap(it, "`") },
    EditAction(null, "```") { MarkdownEditing.codeBlock(it) },
    EditAction(null, "[[ ]]") { MarkdownEditing.wrap(it, "[[", "]]") },
)

private enum class Panel { MARKDOWN, VIEW }

@Composable
internal fun BoxScope.MarkdownControls(onPicture: () -> Unit, onEdit: ((TextFieldValue) -> TextFieldValue) -> Unit) {
    val accent = LocalAccent.current
    val isRendered by Preferences.isMarkdownRendered
    val picturePop = rememberPop(0)
    val navigationPop = rememberPop(1)
    val renderPop = rememberPop(2)
    var panel by remember { mutableStateOf<Panel?>(null) }
    val corner = Modifier.navigationBarsPadding().imePadding().padding(bottom = EDGE, start = EDGE, end = EDGE)
    Box(corner.align(Alignment.BottomStart).graphicsLayer { pop(picturePop.value) }) {
        TopButton(onClick = onPicture) { Glyph("image", Palette.textBright, size = 20.dp) }
    }
    Box(corner.align(Alignment.BottomEnd).graphicsLayer { pop(renderPop.value) }) {
        TopButton(onClick = { Preferences.setMarkdownRendered(!isRendered) }) {
            AnimatedContent(
                targetState = isRendered,
                transitionSpec = {
                    (scaleIn(tween(Motion.state, easing = Motion.backOut), initialScale = GLYPH_SHRINK) + fadeIn(tween(Motion.state)))
                        .togetherWith(scaleOut(tween(Motion.press, easing = Motion.powerTwoIn), targetScale = GLYPH_SHRINK) + fadeOut(tween(Motion.press)))
                        .using(SizeTransform(clip = false))
                },
                contentAlignment = Alignment.Center,
                label = "render-toggle",
            ) { rendered ->
                Glyph(if (rendered) "eye" else "code", if (rendered) accent else Palette.textBright, size = 20.dp)
            }
        }
    }
    Column(
        corner.align(Alignment.BottomCenter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(contentAlignment = Alignment.BottomCenter) {
            SecondaryNavigation(panel == Panel.MARKDOWN) { chips -> MarkdownChips(chips, onEdit) }
            SecondaryNavigation(panel == Panel.VIEW) { chips -> ViewChips(chips) }
        }
        Row(
            Modifier.graphicsLayer { pop(navigationPop.value) }.glass(Shapes.capsule).padding(horizontal = PILL_INSET),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanelButton("markdown_solid", panel == Panel.MARKDOWN) { panel = if (panel == Panel.MARKDOWN) null else Panel.MARKDOWN }
            Spacer(Modifier.width(1.dp).height(DIVIDER_HEIGHT).background(Palette.divider))
            PanelButton("text_size", panel == Panel.VIEW) { panel = if (panel == Panel.VIEW) null else Panel.VIEW }
        }
    }
}

@Composable
private fun PanelButton(glyph: String, isOpen: Boolean, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val tint by animateColorAsState(if (isOpen) accent else Palette.textBright, tween(Motion.state), label = "panel-tint")
    val lift by animateFloatAsState(if (isOpen) OPEN_SWELL else 1f, spring(OPEN_DAMPING, OPEN_STIFFNESS), label = "panel-swell")
    Box(
        Modifier
            .pressable(onClick = onClick)
            .size(PANEL_BUTTON)
            .graphicsLayer { scaleX = lift; scaleY = lift },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(glyph, tint, size = 20.dp)
    }
}

@Composable
private fun MarkdownChips(chips: Float, onEdit: ((TextFieldValue) -> TextFieldValue) -> Unit) {
    markdownActions.forEachIndexed { place, action ->
        StripChip(action.glyph, action.label, isOn = false, chipShare(chips, place, markdownActions.size)) { onEdit(action.edit) }
    }
}

@Composable
private fun ViewChips(chips: Float) {
    val textSize by Preferences.textSize
    val lineSpacing by Preferences.lineSpacing
    val chipCount = TextSize.entries.size + LineSpacing.entries.size
    var place = 0
    TextSize.entries.forEach { size ->
        StripChip(null, size.name.take(1), size == textSize, chipShare(chips, place++, chipCount)) { Preferences.setTextSize(size) }
    }
    StripDivider(chipShare(chips, place, chipCount))
    LineSpacing.entries.forEach { spacing ->
        StripChip(null, spacing.name.take(1) + "↕", spacing == lineSpacing, chipShare(chips, place++, chipCount)) { Preferences.setLineSpacing(spacing) }
    }
}

@Composable
private fun SecondaryNavigation(isOpen: Boolean, content: @Composable (Float) -> Unit) {
    val circle = remember { Animatable(0f) }
    val width = remember { Animatable(0f) }
    val chips = remember { Animatable(0f) }
    LaunchedEffect(isOpen) {
        if (isOpen) {
            circle.animateTo(1f, tween(OPEN_CIRCLE, easing = Motion.backOut))
            width.animateTo(1f, tween(OPEN_WIDTH, easing = Motion.powerThreeInOut))
            chips.animateTo(1f, tween(OPEN_CHIPS))
        } else {
            chips.animateTo(0f, tween(CLOSE_CHIPS))
            width.animateTo(0f, tween(CLOSE_WIDTH, easing = Motion.powerTwoIn))
            circle.animateTo(0f, tween(CLOSE_CIRCLE, easing = Motion.backIn))
        }
    }
    if (circle.value <= 0f && !isOpen) return
    val maximum = LocalConfiguration.current.screenWidthDp.dp - STRIP_ROOM
    Box(
        Modifier
            .graphicsLayer { pop(circle.value) }
            .layout { measurable, constraints ->
                val diameter = STRIP_HEIGHT.roundToPx()
                val full = measurable.maxIntrinsicWidth(diameter).coerceAtMost(maximum.roundToPx())
                val shown = (diameter + (full - diameter) * width.value).roundToInt().coerceAtLeast(diameter)
                val placeable = measurable.measure(constraints.copy(minWidth = shown, maxWidth = shown, minHeight = diameter, maxHeight = diameter))
                layout(shown, diameter) { placeable.place(0, 0) }
            }
            .glass(Shapes.capsule),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            content(chips.value)
        }
    }
}

private fun chipShare(progress: Float, place: Int, count: Int): Float {
    val start = place.toFloat() / count * CHIP_SPREAD
    return Motion.backOut.transform(((progress - start) / (1f - CHIP_SPREAD)).coerceIn(0f, 1f))
}

@Composable
private fun StripChip(glyph: String?, label: String, isOn: Boolean, share: Float, onClick: () -> Unit) {
    val accent = LocalAccent.current
    Box(
        Modifier
            .graphicsLayer {
                scaleX = share
                scaleY = share
                alpha = share.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin.Center
            }
            .pressable(onClick = onClick)
            .clip(Shapes.capsule)
            .background(if (isOn) accent.copy(alpha = CHIP_WASH) else androidx.compose.ui.graphics.Color.Transparent)
            .height(CHIP_HEIGHT)
            .widthIn(min = CHIP_HEIGHT)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (glyph != null) Glyph(glyph, if (isOn) accent else Palette.textBright, size = 19.dp)
        else BasicText(label, style = Type.action.copy(color = if (isOn) accent else Palette.textMuted))
    }
}

@Composable
private fun StripDivider(share: Float) {
    Spacer(Modifier.graphicsLayer { scaleY = share; alpha = share.coerceIn(0f, 1f) }.padding(horizontal = 4.dp).width(1.dp).height(DIVIDER_HEIGHT).background(Palette.divider))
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

private fun GraphicsLayerScope.pop(share: Float) {
    alpha = share.coerceIn(0f, 1f)
    scaleX = share
    scaleY = share
}

private val EDGE = 16.dp
private val STRIP_ROOM = 152.dp
private val STRIP_HEIGHT = 48.dp
private val CHIP_HEIGHT = 36.dp
private val DIVIDER_HEIGHT = 18.dp
private const val CHIP_WASH = 0.16f
private const val CHIP_SPREAD = 0.55f
private const val OPEN_CIRCLE = 160
private const val OPEN_WIDTH = 220
private const val OPEN_CHIPS = 320
private const val CLOSE_CHIPS = 140
private const val CLOSE_WIDTH = 140
private const val CLOSE_CIRCLE = 100
private val PANEL_BUTTON = 44.dp
private val PILL_INSET = 2.dp
private const val GLYPH_SHRINK = 0.3f
private const val OPEN_SWELL = 1.12f
private const val OPEN_DAMPING = 0.55f
private const val OPEN_STIFFNESS = 700f
