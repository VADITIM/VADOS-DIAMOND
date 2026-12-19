package com.vaditim.notes.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.pressable
import com.vaditim.notes.vault.FileNames

class CreateKind(val key: String, val glyph: String, val label: String, val tint: Color, val suffix: String = "")

class CreateRequest(
    val title: String,
    val place: String,
    val action: String,
    val kinds: List<CreateKind> = emptyList(),
    val initialKind: CreateKind? = kinds.firstOrNull(),
    val initialName: String = "",
    val allowsEmpty: Boolean = true,
    val onConfirm: (CreateKind?, String) -> Unit,
)

@Composable
fun CreateSheet(request: CreateRequest?, onDismiss: () -> Unit) {
    var kept by remember { mutableStateOf(request) }
    if (request != null) kept = request
    GlassSheet(isShown = request != null, onDismiss = onDismiss) {
        val shown = kept ?: return@GlassSheet
        CreateContent(shown, isLive = request === shown, onDismiss)
    }
}

@Composable
private fun CreateContent(request: CreateRequest, isLive: Boolean, onDismiss: () -> Unit) {
    val accent = LocalAccent.current
    val keyboard = LocalSoftwareKeyboardController.current
    var kind by remember(request) { mutableStateOf(request.initialKind) }
    var field by remember(request) { mutableStateOf(TextFieldValue(request.initialName, TextRange(0, request.initialName.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(request) { focus.requestFocus() }
    val name = field.text.trim()
    val isValid = if (name.isEmpty()) request.allowsEmpty else FileNames.isValid(name)
    val confirm = {
        if (isValid && isLive) {
            keyboard?.hide()
            request.onConfirm(kind, name)
            onDismiss()
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(request.title.uppercase(), style = Type.microLabel.copy(color = accent), modifier = Modifier.weight(1f))
        BasicText(request.place.uppercase(), style = Type.microLabel.copy(color = Palette.textFaint), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (request.kinds.size > 1) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            request.kinds.forEach { option -> KindTile(option, isSelected = option == kind, onClick = { kind = option }, modifier = Modifier.weight(1f)) }
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(Shapes.field).background(Palette.sunkenDeep).border(1.dp, Palette.border, Shapes.field).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (field.text.isEmpty()) BasicText(PLACEHOLDER, style = FIELD_STYLE.copy(color = Palette.textFaint))
            BasicTextField(
                value = field,
                onValueChange = { field = it },
                singleLine = true,
                textStyle = FIELD_STYLE,
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        val suffix = kind?.suffix.orEmpty()
        if (suffix.isNotEmpty()) BasicText(suffix, style = Type.value.copy(color = Palette.textFaint), modifier = Modifier.padding(start = 8.dp))
    }
    val fill by animateColorAsState(if (isValid) accent else Palette.raised, tween(Motion.state), label = "create-fill")
    Box(
        Modifier.fillMaxWidth().pressable(onClick = confirm, isEnabled = isValid, pressedScale = ACTION_PRESS).clip(Shapes.capsule).background(fill).height(ACTION_HEIGHT),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(request.action.uppercase(), style = Type.action.copy(color = if (isValid) Palette.sunkenDeep else Palette.textFaint))
    }
}

@Composable
private fun KindTile(kind: CreateKind, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val ground by animateColorAsState(if (isSelected) Palette.raised else Palette.sunken, tween(Motion.state), label = "kind-ground")
    val edge by animateColorAsState(if (isSelected) kind.tint else Color.Transparent, tween(Motion.state), label = "kind-edge")
    val ink by animateColorAsState(if (isSelected) Palette.textBright else Palette.textMuted, tween(Motion.state), label = "kind-ink")
    Column(
        modifier.pressable(onClick = onClick).clip(Shapes.field).background(ground).border(1.dp, edge, Shapes.field).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Glyph(kind.glyph, kind.tint.copy(alpha = if (isSelected) 1f else UNSELECTED_TINT), size = 22.dp)
        BasicText(kind.label.uppercase(), style = Type.microLabel.copy(color = ink, letterSpacing = Type.microLabel.letterSpacing * TILE_SPACING))
    }
}

private const val PLACEHOLDER = "Untitled"
private const val ACTION_PRESS = 0.97f
private const val TILE_SPACING = 0.6f
private const val UNSELECTED_TINT = 0.7f
private val ACTION_HEIGHT = 52.dp
private const val FIELD_SCALE = 1.15f
private val FIELD_STYLE by lazy { Type.row.copy(fontSize = Type.row.fontSize * FIELD_SCALE, color = Palette.textBright) }
