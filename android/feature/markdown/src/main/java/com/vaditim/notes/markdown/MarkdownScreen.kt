package com.vaditim.notes.markdown

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.text.input.VisualTransformation
import com.vaditim.notes.design.Preferences
import com.vaditim.notes.design.LineSpacing
import com.vaditim.notes.design.TextFace
import com.vaditim.notes.design.TextSize
import com.vaditim.notes.ui.ChoiceRow
import com.vaditim.notes.ui.ChromePage
import com.vaditim.notes.ui.CreateRequest
import com.vaditim.notes.ui.CreateSheet
import com.vaditim.notes.ui.PublishChrome
import com.vaditim.notes.ui.PullToSync
import com.vaditim.notes.design.LocalBannerCuts
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import com.vaditim.notes.ui.TopAction
import com.vaditim.notes.ui.SettingsSection
import com.vaditim.notes.ui.ToggleRow
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Type
import com.vaditim.notes.vault.Vault
import com.vaditim.notes.vault.VaultPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun MarkdownScreen(vault: Vault, path: VaultPath, owner: Any, onBack: () -> Unit, onRenamed: (VaultPath) -> Unit, onGraph: () -> Unit) {
    val accent = LocalAccent.current
    var value by remember(path) { mutableStateOf<TextFieldValue?>(null) }
    var savedText by remember(path) { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<CreateRequest?>(null) }
    val currentPath by rememberUpdatedState(path)

    LaunchedEffect(path) {
        val text = withContext(Dispatchers.IO) { if (vault.exists(path)) vault.readText(path) else "" }
        value = TextFieldValue(text)
        savedText = text
    }

    fun saveNow() {
        val text = value?.text ?: return
        if (text == savedText) return
        vault.writeText(currentPath, text)
        savedText = text
    }

    LaunchedEffect(value?.text) {
        val text = value?.text ?: return@LaunchedEffect
        if (text == savedText) return@LaunchedEffect
        delay(Motion.SAVE_IDLE_MILLISECONDS)
        withContext(Dispatchers.IO) { vault.writeText(currentPath, text) }
        savedText = text
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, path) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) saveNow() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            saveNow()
        }
    }

    val leave = {
        saveNow()
        onBack()
    }
    BackHandler(onBack = leave)

    val textSize by Preferences.textSize
    val isStyled by Preferences.isStyledWhileTyping
    val isRendered by Preferences.isMarkdownRendered
    val textFace by Preferences.textFace
    val lineSpacing by Preferences.lineSpacing
    val editing = value?.let { editingLine(it) } ?: IntRange.EMPTY
    val transformation = remember(accent, isRendered, editing) { MarkdownTransformation(accent, isRendered, editing) }
    PublishChrome(
        owner,
        ChromePage(
            title = path.fileName.removeSuffix(".md"),
            caption = path.parent.fileName.ifEmpty { "Cloud" },
            onTitle = {
                renaming = CreateRequest(
                    title = "Rename",
                    place = path.parent.value.ifEmpty { "Cloud" },
                    action = "Rename",
                    initialName = path.fileName.removeSuffix(".md"),
                    allowsEmpty = false,
                    onConfirm = { _, name ->
                        saveNow()
                        onRenamed(vault.rename(path, name))
                    },
                )
            },
            onBack = leave,
            action = TopAction("graph", Palette.textBright) {
                saveNow()
                onGraph()
            },
            settingsTitle = "Text note",
            settings = {
                SettingsSection("Text note") {
                    ChoiceRow("Text size", TextSize.entries, textSize, labelOf = { it.name.take(1) }, onSelect = Preferences::setTextSize)
                    ToggleRow("Style while typing", isStyled, Preferences::setStyledWhileTyping)
                    ToggleRow("Rendered", isRendered, Preferences::setMarkdownRendered)
                    ChoiceRow("Face", TextFace.entries, textFace, labelOf = { it.name }, onSelect = Preferences::setTextFace)
                    ChoiceRow("Spacing", LineSpacing.entries, lineSpacing, labelOf = { it.name.take(1) }, onSelect = Preferences::setLineSpacing)
                }
            },
            overlay = {
                MarkdownControls()
                CreateSheet(renaming, onDismiss = { renaming = null })
            },
        ),
    )

    val current = value
    if (current != null) {
        val scroll = rememberScrollState()
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TEXT_TOP
        val placement = remember { LinePlacement() }
        val cuts = LocalBannerCuts.current
        val cutKey = remember { Any() }
        val screenHeight = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
        DisposableEffect(cuts) { onDispose { cuts?.remove(cutKey) } }
        PullToSync(Modifier.fillMaxSize()) {
            BasicTextField(
                value = current,
                onValueChange = { next -> value = MarkdownEditing.continueList(current, next) },
                textStyle = Type.body.copy(
                    fontFamily = faceOf(textFace),
                    fontSize = Type.body.fontSize * textSize.scale,
                    lineHeight = Type.body.lineHeight * textSize.scale * lineSpacing.scale,
                ),
                cursorBrush = SolidColor(accent),
                visualTransformation = if (isStyled || isRendered) transformation else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                onTextLayout = { text ->
                    placement.text = text
                    if (cuts != null) cuts.place(cutKey, lineAreas(text, placement.origin, screenHeight))
                },
                decorationBox = { inner ->
                    Box(
                        if (cuts == null) Modifier else Modifier.onGloballyPositioned { coordinates ->
                            placement.origin = coordinates.positionInRoot()
                            val text = placement.text ?: return@onGloballyPositioned
                            cuts.place(cutKey, lineAreas(text, placement.origin, screenHeight))
                        },
                    ) { inner() }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(scroll)
                    .padding(start = 20.dp, end = 20.dp, top = top, bottom = TEXT_BOTTOM),
            )
        }
    }
}

private fun editingLine(value: TextFieldValue): IntRange {
    val text = value.text
    val start = text.lastIndexOf('\n', (value.selection.min - 1).coerceAtLeast(0)).let { if (value.selection.min == 0 || it < 0) 0 else it + 1 }
    val end = text.indexOf('\n', value.selection.max).let { if (it < 0) text.length else it }
    return start..end
}

private class LinePlacement {
    var text: TextLayoutResult? = null
    var origin = Offset.Zero
}

private fun lineAreas(text: TextLayoutResult, origin: Offset, screenHeight: Float): List<Rect> = buildList {
    for (line in 0 until text.lineCount) {
        val top = origin.y + text.getLineTop(line)
        val bottom = origin.y + text.getLineBottom(line)
        if (bottom < 0f || top > screenHeight) continue
        val left = text.getLineLeft(line)
        val right = text.getLineRight(line)
        if (right - left < 1f) continue
        add(Rect(origin.x + left, top, origin.x + right, bottom))
    }
}
private val TEXT_TOP = 72.dp
private val TEXT_BOTTOM = 160.dp
