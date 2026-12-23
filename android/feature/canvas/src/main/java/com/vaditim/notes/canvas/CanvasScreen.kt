package com.vaditim.notes.canvas

import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.PaperTone
import com.vaditim.notes.design.Preferences
import com.vaditim.notes.ui.ActionRow
import com.vaditim.notes.ui.ChoiceRow
import com.vaditim.notes.ui.ChromePage
import com.vaditim.notes.ui.CreateRequest
import com.vaditim.notes.ui.CreateSheet
import com.vaditim.notes.ui.PublishChrome
import com.vaditim.notes.ui.TopAction
import com.vaditim.notes.ui.SettingsSection
import com.vaditim.notes.ui.ToggleRow
import com.vaditim.notes.ui.NavBar
import com.vaditim.notes.ui.BarButton
import com.vaditim.notes.ui.LocalChrome
import com.vaditim.notes.ui.TopEnter
import com.vaditim.notes.ui.TopExit
import com.vaditim.notes.design.Haptics
import com.vaditim.notes.design.LocalBannerCuts
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.glass
import com.vaditim.notes.design.pressable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vaditim.notes.canvas.PageRenderer.drawLive
import com.vaditim.notes.canvas.PageRenderer.drawPage
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Type
import com.vaditim.notes.ui.InfoRow
import com.vaditim.notes.ui.LocalSync
import com.vaditim.notes.ui.rememberNoteDates
import com.vaditim.notes.vault.CodecException
import com.vaditim.notes.vault.Page
import com.vaditim.notes.vault.Vault
import com.vaditim.notes.vault.VaultPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun CanvasScreen(vault: Vault, path: VaultPath, owner: Any, onBack: () -> Unit, onRenamed: (VaultPath) -> Unit, onGraph: () -> Unit) {
    var state by remember(path) { mutableStateOf<CanvasState?>(null) }
    var problem by remember(path) { mutableStateOf<String?>(null) }
    var savedRevision by remember(path) { mutableStateOf(0) }
    var renaming by remember { mutableStateOf<CreateRequest?>(null) }
    var isEditing by remember(path) { mutableStateOf(false) }
    var isWheelOpen by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    val currentPath by rememberUpdatedState(path)
    val context = LocalContext.current
    val chrome = LocalChrome.current
    val measurer = rememberTextMeasurer()
    val imports = remember(vault.root) { ImportPages(java.io.File(vault.root, ".vados/assets")) }
    val coroutines = rememberCoroutineScope()

    LaunchedEffect(path) {
        try {
            val page = withContext(Dispatchers.IO) { vault.readPage(path) }
            state = CanvasState(page, vault.device)
        } catch (exception: CodecException.UnsupportedSchemaVersion) {
            problem = "Written by a newer version (schema ${exception.version}). Read only."
        } catch (exception: Exception) {
            problem = exception.message ?: "This note cannot be read."
        }
    }

    fun saveNow() {
        val current = state ?: return
        if (current.revision == savedRevision) return
        vault.writePage(currentPath, current.page)
        savedRevision = current.revision
    }

    val arrival = LocalSync.current?.arrival
    LaunchedEffect(arrival) {
        if (arrival == null || path.value !in arrival.paths) return@LaunchedEffect
        val page = runCatching { withContext(Dispatchers.IO) { vault.readPage(path) } }.getOrNull() ?: return@LaunchedEffect
        val open = state ?: return@LaunchedEffect
        if (open.revision != savedRevision || open.live.isNotEmpty()) return@LaunchedEffect
        savedRevision = 0
        state = CanvasState(page, vault.device).also {
            it.tool = open.tool
            it.hasSeenStylus = open.hasSeenStylus
            it.scale = open.scale
            it.offset = open.offset
        }
    }

    val dates = rememberNoteDates(vault, path, savedRevision)
    val revision = state?.revision
    LaunchedEffect(revision) {
        val current = state ?: return@LaunchedEffect
        if (current.revision == savedRevision || current.live.isNotEmpty()) return@LaunchedEffect
        delay(Motion.SAVE_IDLE_MILLISECONDS)
        val page: Page = current.page
        val saving = current.revision
        withContext(Dispatchers.IO) { vault.writePage(currentPath, page) }
        savedRevision = saving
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

    val tone by Preferences.paperTone
    val showsGuides by Preferences.showsGuides
    val style = PaperStyle.of(tone)
    val current = state
    val export = {
        val exporting = state
        if (exporting != null && !isExporting) {
            isExporting = true
            coroutines.launch {
                notice = try {
                    val saved = withContext(Dispatchers.IO) { PdfExport.save(context, currentPath.fileName.removeSuffix(".vnote"), exporting.page, style, measurer, imports) }
                    Haptics.confirm(context)
                    "Saved to $saved"
                } catch (exception: Exception) {
                    exception.message ?: "Export failed"
                }
                isExporting = false
            }
        }
    }
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        delay(Motion.undo.toLong() * 2)
        notice = null
    }
    PublishChrome(
        owner,
        ChromePage(
            title = path.fileName.removeSuffix(".vnote"),
            caption = path.parent.trail(),
            onTitle = {
                renaming = CreateRequest(
                    title = "Rename",
                    place = path.parent.value.ifEmpty { "Cloud" },
                    action = "Rename",
                    initialName = path.fileName.removeSuffix(".vnote"),
                    allowsEmpty = false,
                    onConfirm = { _, name ->
                        saveNow()
                        onRenamed(vault.rename(path, name))
                    },
                )
            },
            onBack = leave,
            modeAction = if (current != null) TopAction(if (isEditing) "book" else "pencil", if (isEditing) Palette.textBright else Palette.edit) {
                isWheelOpen = false
                isEditing = !isEditing
                if (!isEditing) saveNow()
            } else null,
            action = TopAction("graph", Palette.textBright) {
                saveNow()
                onGraph()
            },
            settingsTitle = "Canvas",
            settings = {
                SettingsSection("Canvas") {
                    ChoiceRow("Paper", PaperTone.entries, tone, labelOf = { it.name }, onSelect = Preferences::setPaperTone)
                    ToggleRow("Guides", showsGuides, Preferences::setShowsGuides)
                    if (current != null) {
                        ActionRow("add_column", "Add a column", Palette.create, onClick = { current.addColumn() })
                        ActionRow("add_row", "Add a row", Palette.create, onClick = { current.addRow() })
                    }
                    if (dates != null) {
                        InfoRow("Created", dates.created)
                        InfoRow("Last edited", dates.edited)
                    }
                }
            },
            barKey = when {
                current == null -> null
                isEditing -> TOOLS_BAR
                else -> READ_BAR
            },
            bar = {
                if (current != null && isEditing) {
                    NavBar(CanvasTool.entries, current.tool, onSelect = {
                        isWheelOpen = false
                        current.tool = it
                    }, hasGlass = false) { tool ->
                        val tint = when (tool) {
                            CanvasTool.PEN -> Palette.textBright
                            CanvasTool.MARKER -> Palette.markerTint
                            CanvasTool.ERASER -> Palette.destructive
                        }
                        Glyph(tool.glyph, tint)
                    }
                } else if (current != null) {
                    BarButton("export", if (isExporting) Palette.textFaint else Palette.navigation, onClick = export)
                }
            },
            leadKey = if (isEditing && current?.tool?.ink != null) INK_LEAD else null,
            lead = {
                val ink = current?.tool?.ink
                if (current != null && ink != null) {
                    Box(Modifier.pressable(onClick = { isWheelOpen = !isWheelOpen }), contentAlignment = Alignment.Center) {
                        InkDot(InkTools.displayed(current.colors.getValue(ink), style.isDark), isWheelOpen)
                    }
                }
            },
            overlay = {
                val ink = current?.tool?.ink
                ColorWheel(
                    isOpen = isWheelOpen && isEditing && ink != null,
                    anchor = chrome?.leadBounds ?: Rect.Zero,
                    selected = ink?.let { current.colors[it] }?.let { InkTools.shownHex(it, style.isDark) },
                    presets = if (ink != null) InkTools.colors(ink).take(WHEEL_PRESETS).map { InkTools.shownHex(it, style.isDark) } else emptyList(),
                    onPick = { hex -> if (current != null && ink != null) current.colors[ink] = InkTools.shownHex(hex, style.isDark) },
                    onDismiss = { isWheelOpen = false },
                )
                CreateSheet(renaming, onDismiss = { renaming = null })
                ExportNotice(notice)
            },
        ),
    )
    Box(Modifier.fillMaxSize()) {
        current?.let { Surface(it, style, showsGuides, isReading = !isEditing, imports = imports) }
        problem?.let { message ->
            BasicText(message.uppercase(), style = Type.microLabel.copy(color = Palette.destructive), modifier = Modifier.align(Alignment.Center).padding(32.dp))
        }
    }
}

@Composable
private fun ExportNotice(notice: String?) {
    var shown by remember { mutableStateOf(notice) }
    if (notice != null) shown = notice
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = NOTICE_TOP), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(notice != null, enter = TopEnter, exit = TopExit) {
            BasicText(
                (shown ?: "").uppercase(),
                style = Type.microLabel.copy(color = Palette.textBright),
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 24.dp).glass(Shapes.capsule).padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun Surface(state: CanvasState, style: PaperStyle, showsGuides: Boolean, isReading: Boolean, imports: ImportPages) {
    val measurer = rememberTextMeasurer()
    val paths = remember { HashMap<String, Path>() }
    val density = LocalDensity.current
    val tapSlop = with(density) { TAP_SLOP.dp.toPx() }
    val margin = with(density) { FIT_MARGIN.dp.toPx() }
    var fitScale by remember { mutableStateOf(1f) }
    val reading by rememberUpdatedState(isReading)
    val cuts = LocalBannerCuts.current
    val cutKey = remember { Any() }
    val canvasOrigin = remember { arrayOf(Offset.Zero) }
    DisposableEffect(cuts) { onDispose { cuts?.remove(cutKey) } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        LaunchedEffect(width, height) {
            if (state.scale == 0f) state.fit(width, height, margin)
            fitScale = minOf(width / (PaperStyle.cellWidth + margin), height / (PaperStyle.cellHeight + margin))
        }
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(state) {
                    canvasGestures(
                        state,
                        minimumScale = { fitScale * MINIMUM_ZOOM },
                        maximumScale = { fitScale * MAXIMUM_ZOOM },
                        tapMilliseconds = Motion.undoTap.toLong(),
                        tapSlop = tapSlop,
                        isReading = { reading },
                    )
                }
                .onGloballyPositioned { canvasOrigin[0] = it.positionInRoot() },
        ) {
            if (state.scale == 0f) return@Canvas
            if (cuts != null) {
                val extent = state.page.header.extent
                val pageSize = Size(extent.columns * PaperStyle.cellWidth * state.scale, extent.rows * PaperStyle.cellHeight * state.scale)
                cuts.place(cutKey, listOf(Rect(canvasOrigin[0] + state.offset, pageSize)))
            }
            val revision = state.revision
            translate(state.offset.x, state.offset.y) {
                scale(state.scale, state.scale, pivot = Offset.Zero) {
                    if (revision >= 0) drawPage(state.page, style, measurer, showGuides = showsGuides, pathCache = paths, imports = imports)
                    val ink = state.tool.ink
                    if (ink != null) drawLive(state.live.toList(), ink, state.colors.getValue(ink), style)
                }
            }
        }
    }
}

private const val TOOLS_BAR = "canvas-tools"
private const val READ_BAR = "canvas-read"
private const val INK_LEAD = "canvas-ink"
private const val WHEEL_PRESETS = 6
private val NOTICE_TOP = 64.dp
private const val TAP_SLOP = 24
private const val FIT_MARGIN = 16
private const val MINIMUM_ZOOM = 0.4f
private const val MAXIMUM_ZOOM = 14f
