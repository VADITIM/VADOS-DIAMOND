package com.vaditim.notes.markdown

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import com.vaditim.notes.design.Preferences
import com.vaditim.notes.design.LineSpacing
import com.vaditim.notes.design.Faces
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
import com.vaditim.notes.vault.ImageAlignment
import com.vaditim.notes.vault.InlineImage
import com.vaditim.notes.design.Haptics
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.zIndex
import com.vaditim.notes.vault.MarkdownImages
import com.vaditim.notes.vault.Vault
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch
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
    val isStyled = true
    val isRendered by Preferences.isMarkdownRendered
    val lineSpacing by Preferences.lineSpacing
    val editing = value?.let { editingLine(it) } ?: IntRange.EMPTY
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aspects = remember(path) { mutableStateMapOf<String, Float>() }
    val available = LocalConfiguration.current.screenWidthDp.toFloat() - TEXT_SIDE.value * 2
    val sizing = PictureSizing(aspects.toMap(), emptyMap(), available)
    val text = value?.text ?: ""
    val images = remember(text) { MarkdownImages.find(text) }
    val pictureLines = remember(text, images, sizing) { Pictures.lines(text, images, sizing) }
    val collapses = remember(images, pictureLines, density.fontScale) { Pictures.collapses(images, pictureLines, density.fontScale) }
    val transformation = remember(accent, isStyled, isRendered, editing, collapses) { MarkdownTransformation(accent, isStyled, isRendered, editing, collapses) }
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        if (picked != null) scope.launch {
            val picture = Pictures.encode(context, picked) ?: return@launch
            val current = value ?: return@launch
            value = Pictures.insert(current, picture, density.density, sizing)
        }
    }
    PublishChrome(
        owner,
        ChromePage(
            title = path.fileName.removeSuffix(".md"),
            caption = path.parent.trail(),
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
                    ToggleRow("Rendered", isRendered, Preferences::setMarkdownRendered)
                    ChoiceRow("Spacing", LineSpacing.entries, lineSpacing, labelOf = { it.name.take(1) }, onSelect = Preferences::setLineSpacing)
                }
            },
            overlay = {
                MarkdownControls(
                    onPicture = { pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onEdit = { edit -> value?.let { current -> value = edit(current) } },
                )
                CreateSheet(renaming, onDismiss = { renaming = null })
            },
        ),
    )

    val current = value
    if (current != null) {
        val scroll = rememberScrollState()
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TEXT_TOP
        val placement = remember { LinePlacement() }
        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
        val cuts = LocalBannerCuts.current
        val cutKey = remember { Any() }
        val screenHeight = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
        DisposableEffect(cuts) { onDispose { cuts?.remove(cutKey) } }
        val pressTracker = remember { PressTracker() }
        val platformToolbar = LocalTextToolbar.current
        val quietToolbar = remember(platformToolbar) { QuietToolbar(platformToolbar, pressTracker) }
        val moveImage = { image: InlineImage, dropY: Float ->
            val result = layout
            val now = value
            if (result != null && now != null) {
                val shown = result.getOffsetForPosition(Offset(0f, dropY.coerceIn(0f, result.size.height.toFloat())))
                val target = CollapseMapping(collapses).transformedToOriginal(shown)
                Pictures.move(now.text, image, target)?.let { moved ->
                    value = TextFieldValue(moved, TextRange(moved.length.coerceAtMost(now.selection.max)))
                    Haptics.confirm(context)
                }
            }
        }
        PullToSync(Modifier.fillMaxSize()) {
          CompositionLocalProvider(LocalTextToolbar provides quietToolbar) {
            BasicTextField(
                value = current,
                onValueChange = { next ->
                    val repaired = MarkdownImages.protect(current.text, next.text, images)?.let { TextFieldValue(it.text, TextRange(it.cursor)) } ?: next
                    value = MarkdownEditing.closeFence(current, MarkdownEditing.continueList(current, repaired))
                },
                textStyle = Type.body.copy(
                    fontFamily = Faces.sans,
                    fontSize = Type.body.fontSize * textSize.scale,
                    lineHeight = Type.body.lineHeight * textSize.scale * lineSpacing.scale,
                ),
                cursorBrush = SolidColor(accent),
                visualTransformation = transformation,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                onTextLayout = { result ->
                    placement.text = result
                    layout = result
                    if (cuts != null) cuts.place(cutKey, lineAreas(result, placement.origin, screenHeight))
                },
                decorationBox = { inner ->
                    Box(
                        if (cuts == null) Modifier else Modifier.onGloballyPositioned { coordinates ->
                            placement.origin = coordinates.positionInRoot()
                            val text = placement.text ?: return@onGloballyPositioned
                            cuts.place(cutKey, lineAreas(text, placement.origin, screenHeight))
                        },
                    ) {
                        inner()
                        PictureOverlay(current.text, pictureLines, collapses, layout, available, onAspect = { key, aspect -> if (aspects[key] != aspect) aspects[key] = aspect }, onMove = moveImage)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                pressTracker.track(event.changes.any { it.pressed }, viewConfiguration.longPressTimeoutMillis)
                            }
                        }
                    }
                    .imePadding()
                    .verticalScroll(scroll)
                    .padding(start = TEXT_SIDE, end = TEXT_SIDE, top = top, bottom = TEXT_BOTTOM),
            )
          }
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
@Composable
private fun PictureOverlay(text: String, lines: List<PictureLine>, collapses: List<Collapse>, layout: TextLayoutResult?, available: Float, onAspect: (String, Float) -> Unit, onMove: (InlineImage, Float) -> Unit) {
    if (layout == null || lines.isEmpty()) return
    val mapping = remember(collapses) { CollapseMapping(collapses) }
    val density = LocalDensity.current
    val shownLength = layout.layoutInput.text.length
    for (line in lines) {
        val shown = mapping.originalToTransformed(line.row.lineStart)
        if (shown >= shownLength) continue
        val top = with(density) { layout.getLineTop(layout.getLineForOffset(shown)).toDp() } + Pictures.GAP.dp
        val rowWidth = line.frames.sumOf { it.width.toDouble() }.toFloat() + Pictures.GAP * (line.frames.size - 1)
        var left = when (line.row.alignment) {
            ImageAlignment.START -> 0f
            ImageAlignment.CENTER -> (available - rowWidth) / 2f
            ImageAlignment.END -> available - rowWidth
        }.coerceAtLeast(0f)
        for (frame in line.frames) {
            key(frame.key) { PictureFrameView(text, frame, left.dp, top, onAspect, onMove) }
            left += frame.width + Pictures.GAP
        }
    }
}

@Composable
private fun PictureFrameView(text: String, frame: PictureFrame, left: Dp, top: Dp, onAspect: (String, Float) -> Unit, onMove: (InlineImage, Float) -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lift = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var dragY by remember { mutableStateOf(0f) }
    var dragX by remember { mutableStateOf(0f) }
    val move by rememberUpdatedState(onMove)
    val image by rememberUpdatedState(frame.image)
    val bitmap by produceState(Pictures.cached(frame.key), frame.key) {
        if (value == null) value = Pictures.decode(frame.key, frame.image.data(text))
    }
    val shown = bitmap
    LaunchedEffect(shown) { if (shown != null && shown.height > 0) onAspect(frame.key, shown.width.toFloat() / shown.height) }
    val modifier = Modifier
        .offset(left, top)
        .zIndex(if (lift.value > 0f) 1f else 0f)
        .graphicsLayer {
            translationX = dragX
            translationY = dragY
            val scale = 1f + LIFT_SWELL * lift.value
            scaleX = scale
            scaleY = scale
            shadowElevation = LIFT_SHADOW * lift.value * density.density
            shape = RoundedCornerShape(PICTURE_CORNER)
        }
        .pointerInput(frame.key) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    Haptics.tick(context)
                    scope.launch { lift.animateTo(1f, spring(LIFT_DAMPING, LIFT_STIFFNESS)) }
                },
                onDrag = { change, amount ->
                    change.consume()
                    dragX += amount.x
                    dragY += amount.y
                },
                onDragEnd = {
                    val dropY = with(density) { (top + frame.height.dp / 2).toPx() } + dragY
                    move(image, dropY)
                    dragX = 0f
                    dragY = 0f
                    scope.launch { lift.animateTo(0f, tween(Motion.release, easing = Motion.powerTwoOut)) }
                },
                onDragCancel = {
                    dragX = 0f
                    dragY = 0f
                    scope.launch { lift.animateTo(0f, tween(Motion.release, easing = Motion.powerTwoOut)) }
                },
            )
        }
        .size(frame.width.dp, frame.height.dp)
        .clip(RoundedCornerShape(PICTURE_CORNER))
    if (shown == null) Box(modifier.background(Palette.sunken))
    else Image(shown, frame.image.label, modifier, contentScale = ContentScale.Crop)
}

private class PressTracker {
    private var downAt = -1L
    private var longEndedAt = -1L

    fun track(isPressed: Boolean, longPress: Long) {
        val now = SystemClock.uptimeMillis()
        if (isPressed && downAt < 0) downAt = now
        if (!isPressed && downAt >= 0) {
            if (now - downAt >= longPress) longEndedAt = now
            downAt = -1
        }
        threshold = longPress
    }

    private var threshold = 500L

    val isLongPress: Boolean
        get() {
            val now = SystemClock.uptimeMillis()
            return (downAt >= 0 && now - downAt >= threshold) || (longEndedAt >= 0 && now - longEndedAt < AFTER_LONG_PRESS)
        }
}

private class QuietToolbar(private val platform: TextToolbar, private val tracker: PressTracker) : TextToolbar {
    override val status: TextToolbarStatus get() = platform.status

    override fun hide() = platform.hide()

    override fun showMenu(rect: Rect, onCopyRequested: (() -> Unit)?, onPasteRequested: (() -> Unit)?, onCutRequested: (() -> Unit)?, onSelectAllRequested: (() -> Unit)?) {
        val hasSelection = onCopyRequested != null || onCutRequested != null
        if (hasSelection || tracker.isLongPress) platform.showMenu(rect, onCopyRequested, onPasteRequested, onCutRequested, onSelectAllRequested)
        else if (platform.status == TextToolbarStatus.Shown) platform.hide()
    }
}

private const val AFTER_LONG_PRESS = 700L
private const val LIFT_SWELL = 0.06f
private const val LIFT_SHADOW = 18f
private const val LIFT_DAMPING = 0.5f
private const val LIFT_STIFFNESS = 600f
private val PICTURE_CORNER = 10.dp
private val TEXT_SIDE = 20.dp
private val TEXT_TOP = 72.dp
private val TEXT_BOTTOM = 160.dp
