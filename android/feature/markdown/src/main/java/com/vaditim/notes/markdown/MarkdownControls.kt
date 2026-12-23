package com.vaditim.notes.markdown

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.vaditim.notes.design.pressable
import com.vaditim.notes.ui.BarButton
import com.vaditim.notes.ui.BarLabel
import com.vaditim.notes.ui.LocalButtonPop
import com.vaditim.notes.vault.ImageAlignment

internal enum class MarkdownPanel { TEXT, SYMBOLS }

internal enum class MarkdownSymbol(val label: String, val apply: (TextFieldValue) -> TextFieldValue) {
    HEADING("H", { MarkdownEditing.cycleHeading(it) }),
    BOLD("B", { MarkdownEditing.wrap(it, "**") }),
    ITALIC("I", { MarkdownEditing.wrap(it, "*") }),
    UNDERLINE("U", { MarkdownEditing.wrap(it, "<u>", "</u>") }),
    STRIKE("S", { MarkdownEditing.wrap(it, "~~") }),
    CODE("</>", { MarkdownEditing.wrap(it, "`") }),
    CODE_BLOCK("```", { MarkdownEditing.codeBlock(it) }),
    LIST("•", { MarkdownEditing.toggleLinePrefix(it, "- ", listOf("1. ", "- [ ] ", "- [x] ")) }),
    NUMBERED("1.", { MarkdownEditing.toggleLinePrefix(it, "1. ", listOf("- [ ] ", "- [x] ", "- ")) }),
    TASK("[ ]", { MarkdownEditing.toggleLinePrefix(it, "- [ ] ", listOf("- [x] ", "- ", "1. ")) }),
    OUTDENT("⇤", { MarkdownEditing.indent(it, isDeeper = false) }),
    INDENT("⇥", { MarkdownEditing.indent(it, isDeeper = true) }),
    QUOTE(">", { MarkdownEditing.toggleLinePrefix(it, "> ") }),
    LINK("[[ ]]", { MarkdownEditing.wrap(it, "[[", "]]") }),
}

@Composable
internal fun RowScope.MarkdownBar(panel: MarkdownPanel?, onPanel: (MarkdownPanel?) -> Unit) {
    val accent = LocalAccent.current
    BarButton("text_solid", if (panel == MarkdownPanel.TEXT) accent else Palette.textBright, onClick = { onPanel(if (panel == MarkdownPanel.TEXT) null else MarkdownPanel.TEXT) })
    BarLabel(".MD", if (panel == MarkdownPanel.SYMBOLS) accent else Palette.textBright, onClick = { onPanel(if (panel == MarkdownPanel.SYMBOLS) null else MarkdownPanel.SYMBOLS) })
}

@Composable
internal fun RenderToggle() {
    val accent = LocalAccent.current
    val isRendered by Preferences.isMarkdownRendered
    val turn = remember { Animatable(if (isRendered) 1f else 0f) }
    LaunchedEffect(isRendered) { turn.animateTo(if (isRendered) 1f else 0f, tween(Motion.state * 2, easing = Motion.backOut)) }
    Box(
        Modifier.fillMaxSize().pressable(onClick = { Preferences.setMarkdownRendered(!isRendered) }).clip(Shapes.capsule),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer {
            val shown = (1f - turn.value).coerceIn(0f, 1f)
            rotationZ = turn.value * TOGGLE_TURN
            scaleX = shown
            scaleY = shown
            alpha = shown
        }) { Glyph("code_solid", Palette.textBright) }
        Box(Modifier.graphicsLayer {
            val shown = turn.value.coerceAtLeast(0f)
            rotationZ = (turn.value - 1f) * TOGGLE_TURN
            scaleX = shown
            scaleY = shown
            alpha = shown.coerceAtMost(1f)
        }) { Glyph("eye_solid", accent) }
    }
}

@Composable
internal fun TextStrip() {
    val textSize by Preferences.textSize
    val isBionic by Preferences.isBionicReading
    val lineSpacing by Preferences.lineSpacing
    Strip {
        StripChip("Bionic", isBionic) { Preferences.setBionicReading(!isBionic) }
        StripDivider()
        TextSize.entries.forEach { size -> StripChip(size.name.take(1), size == textSize) { Preferences.setTextSize(size) } }
        StripDivider()
        LineSpacing.entries.forEach { spacing -> StripChip(spacing.name, spacing == lineSpacing) { Preferences.setLineSpacing(spacing) } }
    }
}

@Composable
internal fun SymbolStrip(onSymbol: (MarkdownSymbol) -> Unit, onImage: () -> Unit) {
    Strip {
        StripGlyph("image", Palette.navigation, onImage)
        StripDivider()
        MarkdownSymbol.entries.forEach { symbol -> StripChip(symbol.label, false, isUpper = false) { onSymbol(symbol) } }
    }
}

@Composable
internal fun PictureStrip(alignment: ImageAlignment, onAlign: (ImageAlignment) -> Unit, onDelete: () -> Unit) {
    Strip {
        StripGlyph("align_start", if (alignment == ImageAlignment.START) LocalAccent.current else Palette.textMuted) { onAlign(ImageAlignment.START) }
        StripGlyph("align_center", if (alignment == ImageAlignment.CENTER) LocalAccent.current else Palette.textMuted) { onAlign(ImageAlignment.CENTER) }
        StripGlyph("align_end", if (alignment == ImageAlignment.END) LocalAccent.current else Palette.textMuted) { onAlign(ImageAlignment.END) }
        StripDivider()
        StripGlyph("trash", Palette.destructive, onDelete)
    }
}

@Composable
private fun Strip(content: @Composable RowScope.() -> Unit) {
    val width = LocalConfiguration.current.screenWidthDp.dp - STRIP_ROOM
    Row(
        Modifier.widthIn(max = width).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
private fun StripChip(label: String, isOn: Boolean, isUpper: Boolean = true, onClick: () -> Unit) {
    val accent = LocalAccent.current
    val ground by animateColorAsState(if (isOn) accent.copy(alpha = CHIP_WASH) else Color.Transparent, tween(Motion.state), label = "strip-ground")
    val ink by animateColorAsState(if (isOn) accent else if (isUpper) Palette.textMuted else Palette.textBright, tween(Motion.state), label = "strip-ink")
    Box(
        LocalButtonPop.current.pressable(onClick = onClick).clip(Shapes.capsule).background(ground).height(CHIP_HEIGHT).widthIn(min = CHIP_HEIGHT).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { BasicText(if (isUpper) label.uppercase() else label, style = Type.action.copy(color = ink)) }
}

@Composable
private fun StripGlyph(glyph: String, tint: Color, onClick: () -> Unit) {
    Box(
        LocalButtonPop.current.pressable(onClick = onClick).clip(Shapes.capsule).height(CHIP_HEIGHT).width(GLYPH_WIDTH),
        contentAlignment = Alignment.Center,
    ) { Glyph(glyph, tint, size = 20.dp) }
}

@Composable
private fun StripDivider() {
    Spacer(LocalButtonPop.current.padding(horizontal = 4.dp).width(1.dp).height(DIVIDER_HEIGHT).background(Palette.divider))
}

private val STRIP_ROOM = 48.dp
private val CHIP_HEIGHT = 48.dp
private val GLYPH_WIDTH = 44.dp
private val DIVIDER_HEIGHT = 18.dp
private const val CHIP_WASH = 0.16f
private const val TOGGLE_TURN = 180f
