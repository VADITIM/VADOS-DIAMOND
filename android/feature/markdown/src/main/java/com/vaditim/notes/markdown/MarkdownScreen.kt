package com.vaditim.notes.markdown

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vaditim.notes.design.Faces
import com.vaditim.notes.design.Haptics
import com.vaditim.notes.design.LineSpacing
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.LocalBannerCuts
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Preferences
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.TextSize
import com.vaditim.notes.design.Type
import com.vaditim.notes.ui.ChoiceRow
import com.vaditim.notes.ui.ChromePage
import com.vaditim.notes.ui.CreateRequest
import com.vaditim.notes.ui.CreateSheet
import com.vaditim.notes.ui.LocalSync
import com.vaditim.notes.ui.PublishChrome
import com.vaditim.notes.ui.PullToSync
import com.vaditim.notes.ui.SettingsSection
import com.vaditim.notes.ui.SwipeBack
import com.vaditim.notes.ui.ToggleRow
import com.vaditim.notes.ui.TopAction
import com.vaditim.notes.ui.rememberNoteDates
import com.vaditim.notes.vault.ImageAlignment
import com.vaditim.notes.vault.InlineImage
import com.vaditim.notes.vault.MarkdownImages
import com.vaditim.notes.vault.Vault
import com.vaditim.notes.vault.VaultPath
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MarkdownScreen(vault: Vault, path: VaultPath, owner: Any, onBack: () -> Unit, onRenamed: (VaultPath) -> Unit, onGraph: () -> Unit) {
    val accent = LocalAccent.current
    var value by remember(path) { mutableStateOf<TextFieldValue?>(null) }
    var savedText by remember(path) { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<CreateRequest?>(null) }
    val currentPath by rememberUpdatedState(path)

    var caret by rememberSaveable(path.value) { mutableIntStateOf(0) }

    LaunchedEffect(path) {
        val text = withContext(Dispatchers.IO) { if (vault.exists(path)) vault.readText(path) else "" }
        value = TextFieldValue(text, TextRange(caret.coerceAtMost(text.length)))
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

    LaunchedEffect(value?.selection) { value?.let { caret = it.selection.end } }

    val arrival = LocalSync.current?.arrival
    LaunchedEffect(arrival) {
        if (arrival == null || path.value !in arrival.paths) return@LaunchedEffect
        val text = withContext(Dispatchers.IO) { if (vault.exists(path)) vault.readText(path) else null } ?: return@LaunchedEffect
        val open = value ?: return@LaunchedEffect
        if (open.text != savedText || open.text == text) return@LaunchedEffect
        savedText = text
        value = TextFieldValue(text, TextRange(open.selection.start.coerceAtMost(text.length), open.selection.end.coerceAtMost(text.length)))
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
    val isRendered by Preferences.isMarkdownRendered
    val lineSpacing by Preferences.lineSpacing
    val isBionic by Preferences.isBionicReading
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var panel by remember { mutableStateOf<MarkdownPanel?>(null) }
    val focusManager = LocalFocusManager.current
    var selectedKey by remember(path) { mutableStateOf<String?>(null) }
    val aspects = remember(path) { mutableStateMapOf<String, Float>() }
    val dragWidths = remember(path) { mutableStateMapOf<String, Int>() }
    val available = LocalConfiguration.current.screenWidthDp.toFloat() - TEXT_SIDE.value * 2
    val sizing = PictureSizing(aspects.toMap(), dragWidths.toMap(), available)
    val text = value?.text.orEmpty()
    val images = remember(text) { MarkdownImages.find(text) }
    val selectedImage = selectedKey?.let { key -> images.firstOrNull { it.key(text) == key } }
    val editing = value?.let { editingLine(it) } ?: IntRange.EMPTY
    val look = MarkdownLook(accent, isRendered, if (isRendered) editing else IntRange.EMPTY, isBionic, sizing, density.fontScale)
    val transformation = remember(look) { MarkdownTransformation(look) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val picture = Pictures.encode(context, uri) ?: return@launch
            val current = value ?: return@launch
            value = Pictures.insert(current, picture, density.density, sizing)
        }
    }
    fun change(next: String, cursor: Int? = null) {
        val current = value ?: return
        value = TextFieldValue(next, cursor?.let { TextRange(it) } ?: TextRange(current.selection.start.coerceAtMost(next.length), current.selection.end.coerceAtMost(next.length)))
    }
    fun align(image: InlineImage, alignment: ImageAlignment) {
        val row = MarkdownImages.rows(text, images).firstOrNull { image in it.images }?.images ?: listOf(image)
        var next = text
        row.sortedByDescending { it.start }.forEach { next = MarkdownImages.rewrite(next, it, alignment = alignment) }
        change(next)
    }
    fun delete(image: InlineImage) {
        val row = MarkdownImages.rows(text, images).firstOrNull { image in it.images }
        val isAlone = row != null && row.images.size == 1
        val start = if (isAlone) row!!.lineStart else image.start
        val end = if (isAlone) (row!!.lineEnd + 1).coerceAtMost(text.length) else image.end
        selectedKey = null
        change(text.removeRange(start, end), start)
    }
    fun move(image: InlineImage, target: Int, isBelow: Boolean) {
        val next = MarkdownImages.move(text, image, target, isBelow, images)
        if (next == text) return
        selectedKey = image.key(text)
        change(next, (value?.selection?.start ?: 0).coerceAtMost(next.length))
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
                    ToggleRow("Bionic Reading", isBionic, Preferences::setBionicReading)
                    ChoiceRow("Spacing", LineSpacing.entries, lineSpacing, labelOf = { it.name.take(1) }, onSelect = Preferences::setLineSpacing)
                }
            },
            barKey = MARKDOWN_BAR,
            bar = { MarkdownBar(panel, onPanel = { panel = it; selectedKey = null }) },
            upperKey = when {
                selectedImage != null -> PICTURE_UPPER
                panel == MarkdownPanel.TEXT -> TEXT_UPPER
                panel == MarkdownPanel.SYMBOLS -> SYMBOL_UPPER
                else -> null
            },
            upper = when {
                selectedImage != null -> {
                    {
                        PictureStrip(
                            selectedImage.alignment,
                            onAlign = { align(selectedImage, it) },
                            onDelete = { delete(selectedImage) },
                        )
                    }
                }
                panel == MarkdownPanel.TEXT -> {
                    { TextStrip() }
                }
                panel == MarkdownPanel.SYMBOLS -> {
                    {
                        SymbolStrip(
                            onSymbol = { symbol -> value?.let { value = symbol.apply(it) } },
                            onImage = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        )
                    }
                }
                else -> {
                    {}
                }
            },
            upperPopsItems = true,
            trailKey = RENDER_TRAIL,
            trail = { RenderToggle() },
            overlay = {
                CreateSheet(renaming, onDismiss = { renaming = null })
            },
        ),
    )

    val current = value
    if (current != null) {
        val scroll = rememberSaveable(path.value, saver = ScrollState.Saver) { ScrollState(0) }
        val dates = rememberNoteDates(vault, path, savedText)
        val collapsed = remember(current.text, images) { MarkdownTransformation.collapse(current.text, images) }
        val listLines = remember(collapsed) { MarkdownTransformation.listItems(collapsed) }
        val measurer = rememberTextMeasurer()
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TEXT_TOP
        val placement = remember { LinePlacement() }
        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
        val cuts = LocalBannerCuts.current
        val cutKey = remember { Any() }
        val screenHeight = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
        val textStart = top + DATES_ROOM
        val viewport = LocalConfiguration.current.screenHeightDp.dp - textStart - TEXT_BOTTOM
        val isUpperShown = selectedImage != null || panel != null
        val bottomRoom by animateDpAsState(if (isUpperShown) TEXT_BOTTOM + UPPER_ROOM else TEXT_BOTTOM, tween(Motion.state * 2, easing = Motion.powerThreeInOut), label = "bottom-room")
        DisposableEffect(cuts) { onDispose { cuts?.remove(cutKey) } }
        val pressTracker = remember { PressTracker() }
        val platformToolbar = LocalTextToolbar.current
        val quietToolbar = remember(platformToolbar) { QuietToolbar(platformToolbar, pressTracker) }
        val platformTouch = LocalViewConfiguration.current
        val root = LocalView.current as? RootForTest
        val laidOut by rememberUpdatedState(layout)
        var isFocused by remember { mutableStateOf(false) }
        val held = remember { HeldPosition() }
        KeepPosition(scroll, held, pressTracker)
        KeepCaretVisible(
            scroll = scroll,
            held = held,
            tracker = pressTracker,
            isFocused = isFocused,
            selection = current.selection,
            caret = Pictures.collapsed(images, current.selection.end),
            shownLength = collapsed.length,
            layout = layout,
            textStart = textStart,
            topRoom = top,
            bottomRoom = if (isUpperShown) BAR_ROOM + UPPER_ROOM else BAR_ROOM,
        )
        CompositionLocalProvider(LocalBringIntoViewSpec provides StillView) {
            SwipeBack(leave, Modifier.fillMaxSize()) {
                PullToSync(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().imePadding().verticalScroll(scroll)) {
                        if (dates != null) BasicText(
                            "Created ${dates.created}\nEdited ${dates.edited}".uppercase(),
                            Modifier.padding(start = TEXT_SIDE, end = TEXT_SIDE, top = top),
                            style = Type.microLabel.copy(color = Palette.textFaint),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(Modifier.padding(start = TEXT_SIDE, end = TEXT_SIDE, top = textStart, bottom = bottomRoom)) {
                            CompositionLocalProvider(LocalTextToolbar provides quietToolbar) {
                                BasicTextField(
                                    value = current,
                                    onValueChange = { next ->
                                        if (next.text != current.text || next.selection != current.selection) selectedKey = null
                                        val tap = pressTracker.tap
                                        val laid = laidOut
                                        if (tap != null && laid != null && next.text == current.text && next.selection.collapsed && laid.getOffsetForPosition(tap) != laid.offsetAt(tap)) {
                                            value = next.copy(selection = TextRange((next.selection.start - 1).coerceAtLeast(0)))
                                            return@BasicTextField
                                        }
                                        val repaired = MarkdownImages.protect(current.text, next.text, images)?.let { TextFieldValue(it.text, TextRange(it.cursor)) } ?: next
                                        value = MarkdownEditing.closeFence(current, MarkdownEditing.deepenList(current, MarkdownEditing.continueList(current, repaired)))
                                    },
                                    textStyle = Type.body.copy(
                                        fontFamily = Faces.sans,
                                        fontSize = Type.body.fontSize * textSize.scale,
                                        lineHeight = Type.body.lineHeight * textSize.scale * lineSpacing.scale,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                                    ),
                                    cursorBrush = SolidColor(accent),
                                    visualTransformation = transformation,
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                    onTextLayout = { laid ->
                                        placement.text = laid
                                        layout = laid
                                        if (cuts != null) cuts.place(cutKey, lineAreas(laid, placement.origin, screenHeight))
                                    },
                                    decorationBox = { inner ->
                                        Box(
                                            Modifier
                                                .then(
                                                    if (cuts == null) Modifier else Modifier.onGloballyPositioned { coordinates ->
                                                        placement.origin = coordinates.positionInRoot()
                                                        val text = placement.text ?: return@onGloballyPositioned
                                                        cuts.place(cutKey, lineAreas(text, placement.origin, screenHeight))
                                                    },
                                                )
                                                .drawBehind { layout?.let { laid -> with(ListMarkers) { drawMarkers(listLines, collapsed, laid, measurer, accent) } } },
                                        ) {
                                            inner()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = viewport)
                                        .testTag(NOTE_FIELD)
                                        .onFocusChanged { isFocused = it.isFocused }
                                        .pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                                    val tapped = pressTracker.track(event.changes.firstOrNull { it.pressed }?.position, platformTouch) ?: continue
                                                    val laid = laidOut ?: continue
                                                    event.changes.forEach { it.consume() }
                                                    root?.selectWord(laid.getWordBoundary(laid.offsetAt(tapped)))
                                                }
                                            }
                                        },
                                )
                            }
                            layout?.let { laid ->
                                PictureLayer(
                                    text = current.text,
                                    images = images,
                                    sizing = sizing,
                                    layout = laid,
                                    selectedKey = selectedKey,
                                    onSelect = {
                                        focusManager.clearFocus()
                                        selectedKey = it
                                    },
                                    onAspect = { key, aspect -> if (aspects[key] != aspect) aspects[key] = aspect },
                                    onResize = { key, width -> dragWidths[key] = width },
                                    onMove = ::move,
                                    onResized = { image, key ->
                                        val width = dragWidths[key]
                                        if (width != null) {
                                            change(MarkdownImages.rewrite(current.text, image, width = width))
                                            selectedKey = MarkdownImages.find(value?.text.orEmpty()).firstOrNull { it.start == image.start }?.key(value?.text.orEmpty())
                                            dragWidths.remove(key)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private object StillView : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

private class HeldPosition {
    var position: Int? = null
}

@Composable
private fun KeepPosition(scroll: ScrollState, held: HeldPosition, tracker: PressTracker) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    DisposableEffect(lifecycle, scroll) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) held.position = scroll.value
            if (event == Lifecycle.Event.ON_RESUME && held.position != null) scope.launch {
                val until = SystemClock.uptimeMillis() + HOLD_POSITION
                while (SystemClock.uptimeMillis() < until && !tracker.isPressed) {
                    withFrameMillis {}
                    val position = held.position ?: break
                    if (scroll.value != position) scroll.dispatchRawDelta((position - scroll.value).toFloat())
                }
                held.position = null
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}

private class CaretReading(val viewport: Int, val selection: TextRange, val caret: Int, val shownLength: Int, val layout: TextLayoutResult?, val isFocused: Boolean, val bottomRoom: Dp)

@Composable
private fun KeepCaretVisible(
    scroll: ScrollState,
    held: HeldPosition,
    tracker: PressTracker,
    isFocused: Boolean,
    selection: TextRange,
    caret: Int,
    shownLength: Int,
    layout: TextLayoutResult?,
    textStart: Dp,
    topRoom: Dp,
    bottomRoom: Dp,
) {
    val density = LocalDensity.current
    val latest = rememberUpdatedState(CaretReading(0, selection, caret, shownLength, layout, isFocused, bottomRoom))
    LaunchedEffect(scroll, density) {
        var viewport = scroll.viewportSize
        var selected = latest.value.selection
        var room = latest.value.bottomRoom
        var isPending = false
        snapshotFlow { scroll.viewportSize to latest.value }.collect { (height, reading) ->
            if (height < viewport || reading.bottomRoom > room || reading.selection != selected && reading.selection.collapsed) isPending = true
            viewport = height
            selected = reading.selection
            room = reading.bottomRoom
            if (!isPending || reading.layout?.layoutInput?.text?.length != reading.shownLength) return@collect
            while (tracker.isPressed || tracker.isBetweenTaps) delay(TAP_CHECK)
            val settled = latest.value
            val laid = settled.layout ?: return@collect
            if (laid.layoutInput.text.length != settled.shownLength) return@collect
            isPending = false
            viewport = scroll.viewportSize
            selected = settled.selection
            if (!settled.isFocused || held.position != null) return@collect
            val line = laid.getCursorRect(settled.caret.coerceIn(0, settled.shownLength))
            with(density) {
                val above = textStart.toPx() + line.top - topRoom.toPx() - scroll.value
                val below = textStart.toPx() + line.bottom + settled.bottomRoom.toPx() - scroll.viewportSize - scroll.value
                if (below > 0f) scroll.dispatchRawDelta(below) else if (above < 0f) scroll.dispatchRawDelta(above)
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
private fun PictureLayer(
    text: String,
    images: List<InlineImage>,
    sizing: PictureSizing,
    layout: TextLayoutResult,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    onAspect: (String, Float) -> Unit,
    onResize: (String, Int) -> Unit,
    onMove: (InlineImage, Int, Boolean) -> Unit,
    onResized: (InlineImage, String) -> Unit,
) {
    val density = LocalDensity.current
    val lineAt: (Float) -> Int = { y -> layout.getLineForVerticalPosition(y) }
    val length = layout.layoutInput.text.length
    val fullWidth = layout.size.width.toFloat()
    for (line in Pictures.lines(text, images, sizing)) {
        val at = Pictures.collapsed(images, line.row.lineStart).coerceIn(0, length)
        val lineIndex = layout.getLineForOffset(at)
        val top = layout.getLineTop(lineIndex) + with(density) { Pictures.GAP.dp.toPx() }
        val gap = with(density) { Pictures.GAP.dp.toPx() }
        val total = line.frames.sumOf { with(density) { it.width.dp.toPx() }.toDouble() }.toFloat() + gap * (line.frames.size - 1)
        var x = when (line.row.alignment) {
            ImageAlignment.START -> 0f
            ImageAlignment.CENTER -> (fullWidth - total) / 2f
            ImageAlignment.END -> fullWidth - total
        }.coerceAtLeast(0f)
        for (frame in line.frames) {
            val left = x
            val bottomOffset = with(density) { (line.height - frame.height).dp.toPx() }
            PictureView(
                frame = frame,
                text = text,
                position = IntOffset(left.roundToInt(), (top + bottomOffset).roundToInt()),
                isSelected = frame.key == selectedKey,
                available = sizing.available,
                onSelect = { onSelect(frame.key) },
                onAspect = { onAspect(frame.key, it) },
                onResize = { onResize(frame.key, it) },
                lineAt = lineAt,
                onDrop = { centre, isBelow ->
                    val target = Pictures.expanded(images, layout.getLineStart(lineAt(centre)))
                    onMove(frame.image, target, isBelow)
                },
                onResized = { onResized(frame.image, frame.key) },
            )
            x += with(density) { frame.width.dp.toPx() } + gap
        }
    }
}

@Composable
private fun PictureView(
    frame: PictureFrame,
    text: String,
    position: IntOffset,
    isSelected: Boolean,
    available: Float,
    onSelect: () -> Unit,
    onAspect: (Float) -> Unit,
    onResize: (Int) -> Unit,
    lineAt: (Float) -> Int,
    onDrop: (Float, Boolean) -> Unit,
    onResized: () -> Unit,
) {
    val accent = LocalAccent.current
    val context = LocalContext.current
    val currentLineAt by rememberUpdatedState(lineAt)
    val currentDrop by rememberUpdatedState(onDrop)
    val currentPosition by rememberUpdatedState(position)
    val lift = remember(frame.key) { Animatable(1f) }
    var travel by remember(frame.key) { mutableFloatStateOf(0f) }
    var isCarried by remember(frame.key) { mutableStateOf(false) }
    val liftScope = rememberCoroutineScope()
    var bitmap by remember(frame.key) { mutableStateOf<ImageBitmap?>(Pictures.cached(frame.key)) }
    val currentText by rememberUpdatedState(text)
    val currentFrame by rememberUpdatedState(frame)
    val currentSelect by rememberUpdatedState(onSelect)
    val currentResize by rememberUpdatedState(onResize)
    val currentResized by rememberUpdatedState(onResized)
    LaunchedEffect(frame.key) {
        val decoded = bitmap ?: Pictures.decode(frame.key, frame.image.data(currentText))
        bitmap = decoded
        if (decoded != null && decoded.height > 0) onAspect(decoded.width.toFloat() / decoded.height)
    }
    val density = LocalDensity.current
    Box(
        Modifier
            .offset { IntOffset(position.x, position.y + travel.roundToInt()) }
            .zIndex(if (isCarried) 1f else 0f)
            .size(frame.width.dp, frame.height.dp)
            .graphicsLayer {
                scaleX = lift.value
                scaleY = lift.value
                shadowElevation = (lift.value - 1f).coerceAtLeast(0f) * CARRY_SHADOW
                shape = Shapes.field
                clip = true
            }
            .background(Palette.sunken)
            .then(if (isSelected) Modifier.border(2.dp, accent, Shapes.field) else Modifier)
            .pointerInput(frame.key) { detectTapGestures(onTap = { currentSelect() }) }
            .pointerInput(frame.key) {
                var line = 0
                val half = { currentFrame.height.dp.toPx() / 2f }
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        Haptics.confirm(context)
                        isCarried = true
                        travel = 0f
                        line = currentLineAt(currentPosition.y + half())
                        liftScope.launch { lift.animateTo(CARRY_SCALE, tween(Motion.state, easing = Motion.backOut)) }
                    },
                    onDragEnd = {
                        val centre = currentPosition.y + travel + half()
                        val isBelow = travel > 0f
                        isCarried = false
                        travel = 0f
                        liftScope.launch { lift.animateTo(1f, tween(Motion.state, easing = Motion.powerTwoOut)) }
                        currentDrop(centre, isBelow)
                    },
                    onDragCancel = {
                        isCarried = false
                        travel = 0f
                        liftScope.launch { lift.animateTo(1f, tween(Motion.state, easing = Motion.powerTwoOut)) }
                    },
                ) { change, drag ->
                    change.consume()
                    travel += drag.y
                    val crossed = currentLineAt(currentPosition.y + travel + half())
                    if (crossed != line) {
                        line = crossed
                        Haptics.tick(context)
                    }
                }
            },
    ) {
        bitmap?.let { Image(it, contentDescription = frame.image.label.ifEmpty { null }, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
    if (isSelected && !isCarried) {
        var width by remember(frame.key) { mutableStateOf(frame.width) }
        val handle = HANDLE_SIZE
        Box(
            Modifier
                .offset {
                    IntOffset(
                        position.x + with(density) { (frame.width.dp - handle / 2).roundToPx() },
                        position.y + with(density) { (frame.height.dp - handle / 2).roundToPx() },
                    )
                }
                .size(handle)
                .clip(CircleShape)
                .background(accent)
                .pointerInput(frame.key) {
                    detectDragGestures(
                        onDragStart = { width = currentFrame.width },
                        onDragEnd = { currentResized() },
                        onDragCancel = { currentResized() },
                    ) { change, drag ->
                        change.consume()
                        width = (width + drag.x / density.density).coerceIn(Pictures.MINIMUM_WIDTH.toFloat(), available)
                        currentResize(width.roundToInt())
                    }
                },
        )
    }
}

private class PressTracker {
    private var downAt = -1L
    private var longEndedAt = -1L
    private var downPosition = Offset.Zero
    private var tapEndedAt = -1L
    private var tapPosition = Offset.Zero

    private var isSecondTap = false

    val isPressed: Boolean get() = downAt >= 0

    val isBetweenTaps: Boolean get() = tapEndedAt >= 0 && SystemClock.uptimeMillis() - tapEndedAt < BETWEEN_TAPS

    fun track(position: Offset?, touch: ViewConfiguration): Offset? {
        var doubleTapped: Offset? = null
        val now = SystemClock.uptimeMillis()
        val isPressed = position != null
        val longPress = touch.longPressTimeoutMillis
        if (position != null && downAt < 0) {
            downPosition = position
            isSecondTap = tapEndedAt >= 0 && now - tapEndedAt <= touch.doubleTapTimeoutMillis && (position - tapPosition).getDistance() <= touch.touchSlop * DOUBLE_TAP_REACH
            tapEndedAt = -1
        }
        if (position != null && downPosition.isSpecified && (position - downPosition).getDistance() > touch.touchSlop) downPosition = Offset.Unspecified
        if (position == null && downAt >= 0) {
            if (downPosition.isSpecified && now - downAt < longPress) {
                if (isSecondTap) doubleTapped = downPosition
                else {
                    tapEndedAt = now
                    tapPosition = downPosition
                }
            }
            isSecondTap = false
        }
        if (isPressed && downAt < 0) downAt = now
        if (!isPressed && downAt >= 0) {
            if (now - downAt >= longPress) longEndedAt = now
            downAt = -1
        }
        threshold = longPress
        return doubleTapped
    }

    val tap: Offset? get() = tapPosition.takeIf { isBetweenTaps }

    private var threshold = 500L

    val isLongPress: Boolean
        get() {
            val now = SystemClock.uptimeMillis()
            return (downAt >= 0 && now - downAt >= threshold) || (longEndedAt >= 0 && now - longEndedAt < AFTER_LONG_PRESS)
        }
}

private fun TextLayoutResult.offsetAt(position: Offset): Int {
    val offset = getOffsetForPosition(position)
    val line = getLineForVerticalPosition(position.y)
    return if (offset > 0 && line < lineCount - 1 && offset == getLineStart(line + 1) && position.y < getLineBottom(line) && getLineForOffset(offset) > line) offset - 1 else offset
}

private fun RootForTest.selectWord(word: TextRange) {
    val nodes = ArrayDeque(listOf(semanticsOwner.unmergedRootSemanticsNode))
    while (nodes.isNotEmpty()) {
        val node = nodes.removeFirst()
        if (node.config.getOrNull(SemanticsProperties.TestTag) == NOTE_FIELD) {
            node.config.getOrNull(SemanticsActions.SetSelection)?.action?.invoke(word.start, word.end, false)
            return
        }
        nodes.addAll(node.children)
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
private const val BETWEEN_TAPS = 320L
private const val TAP_CHECK = 16L
private const val NOTE_FIELD = "note-field"
private const val DOUBLE_TAP_REACH = 4f
private const val HOLD_POSITION = 900L
private val BAR_ROOM = 104.dp
private val DATES_ROOM = 44.dp
private val TEXT_TOP = 72.dp
private val TEXT_SIDE = 20.dp
private val HANDLE_SIZE = 22.dp
private val MARKDOWN_BAR = Any()
private val TEXT_UPPER = Any()
private val SYMBOL_UPPER = Any()
private val PICTURE_UPPER = Any()
private val TEXT_BOTTOM = 160.dp
private val UPPER_ROOM = 72.dp
private val RENDER_TRAIL = Any()
private const val CARRY_SCALE = 1.06f
private const val CARRY_SHADOW = 240f
