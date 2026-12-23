package com.vaditim.notes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Clipboard
import com.vaditim.notes.design.Faces
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.Haptics
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.pressable
import kotlinx.coroutines.delay

@Composable
fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(title.uppercase(), style = Type.microLabel.copy(color = LocalAccent.current), modifier = Modifier.padding(bottom = 4.dp))
        content()
    }
}

@Composable
private fun SettingRow(label: String, onClick: (() -> Unit)? = null, note: String? = null, trailing: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressable(onClick = onClick, pressedScale = ROW_PRESS) else Modifier)
            .clip(Shapes.field)
            .background(Palette.sunken)
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText(label, style = Type.row.copy(fontSize = Type.row.fontSize * LABEL_SCALE))
            if (note != null) BasicText(note.uppercase(), style = Type.microLabel)
        }
        trailing()
    }
}

@Composable
fun ToggleRow(label: String, isOn: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(label, onClick = { onChange(!isOn) }) { Switch(isOn) }
}

@Composable
private fun Switch(isOn: Boolean) {
    val accent = LocalAccent.current
    val travel by animateFloatAsState(if (isOn) 1f else 0f, tween(Motion.state, easing = Motion.powerThreeInOut), label = "switch-travel")
    val track by animateColorAsState(if (isOn) accent else Palette.raised, tween(Motion.state), label = "switch-track")
    val knob by animateColorAsState(if (isOn) Palette.sunkenDeep else Palette.textMuted, tween(Motion.state), label = "switch-knob")
    Box(Modifier.size(width = SWITCH_WIDTH, height = SWITCH_HEIGHT).clip(Shapes.capsule).background(track).padding(SWITCH_INSET)) {
        Box(Modifier.offset(x = (SWITCH_WIDTH - SWITCH_HEIGHT) * travel).size(SWITCH_HEIGHT - SWITCH_INSET * 2).clip(Shapes.capsule).background(knob))
    }
}

@Composable
fun <Option> ChoiceRow(label: String, options: List<Option>, selected: Option, labelOf: (Option) -> String, onSelect: (Option) -> Unit) {
    SettingRow(label) {
        Box(Modifier.clip(Shapes.capsule).background(Palette.sunkenDeep)) {
            NavBar(options, selected, onSelect, hasGlass = false, washAlpha = { 1f }, outerPadding = CHOICE_PADDING, itemPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)) { option ->
                BasicText(labelOf(option).uppercase(), style = Type.action.copy(color = if (option == selected) LocalAccent.current else Palette.textMuted))
            }
        }
    }
}

@Composable
fun SwatchRow(label: String, colors: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(Shapes.field).background(Palette.sunken).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
    ) {
        BasicText(label, style = Type.row.copy(fontSize = Type.row.fontSize * LABEL_SCALE))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            colors.forEach { hex ->
                ColorDot(Color(com.vaditim.notes.vault.Tokens.parseColor(hex)), isActive = hex.equals(selected, ignoreCase = true), onClick = { onSelect(hex) }, diameter = 22.dp)
            }
        }
    }
}

@Composable
fun StepperRow(label: String, value: String, onLess: () -> Unit, onMore: () -> Unit) {
    SettingRow(label) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton("minus", onLess)
            BasicText(value, style = Type.value.copy(color = Palette.textBright), modifier = Modifier.padding(horizontal = 6.dp))
            StepButton("plus", onMore)
        }
    }
}

@Composable
private fun StepButton(glyph: String, onClick: () -> Unit) {
    Box(Modifier.pressable(onClick = onClick).clip(Shapes.capsule).background(Palette.raised).size(36.dp), contentAlignment = Alignment.Center) {
        Glyph(glyph, Palette.textBright, size = 16.dp)
    }
}

@Composable
fun FieldRow(label: String, value: String, placeholder: String, onCommit: (String) -> Unit, isCopyable: Boolean = false) {
    var text by remember(value) { mutableStateOf(value) }
    Column(
        Modifier.fillMaxWidth().clip(Shapes.field).background(Palette.sunken).padding(start = 16.dp, end = if (isCopyable) 6.dp else 16.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(label.uppercase(), style = Type.microLabel, modifier = Modifier.weight(1f))
            if (isCopyable && text.isNotEmpty()) CopyButton(label, text)
        }
        Box(Modifier.padding(end = if (isCopyable) 10.dp else 0.dp)) {
            if (text.isEmpty()) BasicText(placeholder, style = Type.value.copy(color = Palette.textFaint))
            BasicTextField(
                value = text,
                onValueChange = {
                    text = it
                    onCommit(it)
                },
                singleLine = !isCopyable,
                maxLines = if (isCopyable) COPYABLE_LINES else 1,
                textStyle = (if (isCopyable) Type.value.copy(fontFamily = Faces.code) else Type.value).copy(color = Palette.textBright),
                cursorBrush = SolidColor(LocalAccent.current),
                keyboardOptions = KeyboardOptions(keyboardType = if (isCopyable) KeyboardType.Ascii else KeyboardType.Uri, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun CopyButton(label: String, text: String) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (!copied) return@LaunchedEffect
        delay(COPIED_MILLISECONDS)
        copied = false
    }
    Row(
        Modifier.pressable(onClick = {
            Clipboard.copy(context, label, text, isSensitive = true)
            Haptics.confirm(context)
            copied = true
        }).clip(Shapes.capsule).background(Palette.raised).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Glyph(if (copied) "check" else "copy", if (copied) Palette.create else Palette.textBright, size = 15.dp)
        BasicText(if (copied) "COPIED" else "COPY", style = Type.action.copy(color = if (copied) Palette.create else Palette.textBright))
    }
}

@Composable
fun FoldRow(
    label: String,
    summary: String,
    tag: String? = null,
    onFold: (Boolean) -> Unit = {},
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (isOpen) 90f else 0f, tween(Motion.state, easing = Motion.powerThreeInOut), label = "fold-turn")
    val accent = LocalAccent.current
    Column(Modifier.fillMaxWidth().clip(Shapes.field).background(Palette.sunken)) {
        Row(
            Modifier
                .fillMaxWidth()
                .pressable(onClick = {
                    isOpen = !isOpen
                    onFold(isOpen)
                }, pressedScale = ROW_PRESS)
                .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicText(label.uppercase(), style = Type.microLabel)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicText(summary, style = Type.value.copy(color = Palette.textBright), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (tag != null) {
                        Row(
                            Modifier.clip(Shapes.capsule).background(accent.copy(alpha = TAG_WASH)).padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Glyph("branch", accent, size = 11.dp)
                            BasicText(tag.uppercase(), style = Type.microLabel.copy(color = accent, fontSize = Type.microLabel.fontSize * TAG_SCALE, letterSpacing = Type.microLabel.letterSpacing * TAG_SCALE))
                        }
                    }
                }
            }
            trailing()
            Glyph("chevron", Palette.textFaint, Modifier.padding(start = 8.dp).graphicsLayer { rotationZ = turn }, size = 18.dp)
        }
        AnimatedVisibility(
            isOpen,
            enter = expandVertically(tween(Motion.state, easing = Motion.powerTwoOut), expandFrom = Alignment.Top) + fadeIn(tween(Motion.state, Motion.press, Motion.powerTwoOut)),
            exit = shrinkVertically(tween(Motion.release, easing = Motion.powerTwoIn), shrinkTowards = Alignment.Top) + fadeOut(tween(Motion.press)),
        ) {
            Column(Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
        }
    }
}

@Composable
fun ActionRow(glyph: String, label: String, tint: Color, onClick: () -> Unit, detail: String? = null, note: String? = null) {
    SettingRow(label, onClick = onClick, note = note) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(end = 8.dp)) {
            if (detail != null) BasicText(detail.uppercase(), style = Type.microLabel)
            Glyph(glyph, tint, size = 20.dp)
        }
    }
}

@Composable
fun InfoRow(label: String, detail: String) {
    SettingRow(label) { BasicText(detail.uppercase(), Modifier.padding(end = 8.dp), style = Type.microLabel) }
}

private const val LABEL_SCALE = 0.92f
private const val ROW_PRESS = 0.98f
private val SWITCH_WIDTH = 46.dp
private val SWITCH_HEIGHT = 28.dp
private val SWITCH_INSET = 3.dp
private val CHOICE_PADDING = 4.dp
private const val COPIED_MILLISECONDS = 1600L
private const val COPYABLE_LINES = 4
private const val TAG_WASH = 0.16f
private const val TAG_SCALE = 0.85f
