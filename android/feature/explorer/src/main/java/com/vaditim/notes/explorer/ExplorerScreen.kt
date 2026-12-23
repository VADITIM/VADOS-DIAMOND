package com.vaditim.notes.explorer

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.Haptics
import com.vaditim.notes.design.LabelReveal
import com.vaditim.notes.design.RevealTempo
import com.vaditim.notes.design.bannerCut
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Preferences
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.glass
import com.vaditim.notes.ui.ActionPill
import com.vaditim.notes.ui.BarButton
import com.vaditim.notes.ui.ChromePage
import com.vaditim.notes.ui.CreateKind
import com.vaditim.notes.ui.CreateRequest
import com.vaditim.notes.ui.CreateSheet
import com.vaditim.notes.ui.HoldMenuHost
import com.vaditim.notes.ui.HoldMenuOption
import com.vaditim.notes.ui.HoldMenuRequest
import com.vaditim.notes.ui.NavBar
import com.vaditim.notes.ui.PublishChrome
import com.vaditim.notes.ui.PullToSync
import com.vaditim.notes.ui.SettingsSection
import com.vaditim.notes.ui.ToggleRow
import com.vaditim.notes.ui.TopAction
import com.vaditim.notes.ui.UndoContent
import com.vaditim.notes.ui.SymbolText
import com.vaditim.notes.ui.liftOnHold
import com.vaditim.notes.ui.rememberLiftCharge
import com.vaditim.notes.vault.NoteKind
import com.vaditim.notes.vault.Tokens
import com.vaditim.notes.vault.VaultEntry
import com.vaditim.notes.vault.VaultNode
import com.vaditim.notes.vault.VaultPath
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import com.vaditim.notes.design.pressable
import com.vaditim.notes.ui.ActionRow
import com.vaditim.notes.ui.CopyButton
import com.vaditim.notes.ui.FieldRow
import com.vaditim.notes.ui.FoldRow
import com.vaditim.notes.ui.LocalChrome
import com.vaditim.notes.ui.LocalSync
import com.vaditim.notes.ui.rememberNoteDates
import com.vaditim.notes.ui.SettingsPanel
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class CloudInfo(val repository: String, val storage: String, val onAllowSharedStorage: (() -> Unit)?, val onOpenStorage: () -> Unit = {})

@Composable
fun ExplorerScreen(
    state: ExplorerState,
    scope: VaultPath,
    owner: Any,
    cloud: CloudInfo,
    onOpenNote: (VaultEntry.Note) -> Unit,
    onOpenVault: (VaultPath) -> Unit,
    onBack: (() -> Unit)?,
    onScopeRenamed: (VaultPath) -> Unit,
    onGraph: () -> Unit,
) {
    LaunchedEffect(scope) { state.refresh(scope) }
    LaunchedEffect(state.query, state.section, scope) { if (state.section == ExplorerSection.SEARCH) state.search(scope) }
    val context = LocalContext.current
    val isCloud = scope.isRoot
    val accent = LocalAccent.current
    var create by remember { mutableStateOf<CreateRequest?>(null) }
    val showsAttachments by Preferences.showsAttachments
    val showsExtensions by Preferences.showsExtensions
    val hidden by Preferences.hiddenPaths
    var isCloudOpen by remember { mutableStateOf(false) }
    var isTrashOpen by remember { mutableStateOf(false) }
    var iconFor by remember { mutableStateOf<VaultEntry.Folder?>(null) }
    var isIconOpen by remember { mutableStateOf(false) }
    var arranging by remember { mutableStateOf<List<VaultPath>?>(null) }
    val drag = remember { VaultDrag() }
    val filterPop = remember(scope) { FilterPop() }
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        val folder = iconFor ?: return@rememberLauncherForActivityResult
        if (picked == null) return@rememberLauncherForActivityResult
        val picture = IconImage.shrink(context, picked) ?: return@rememberLauncherForActivityResult
        state.setImageIcon(scope, folder, picture)
        isIconOpen = false
    }
    remember(scope, state.section) { state.markReveal() }
    LaunchedEffect(isTrashOpen) { if (isTrashOpen) state.loadTrash(scope) }
    val chrome = LocalChrome.current
    LaunchedEffect(scope) {
        state.isShowingHidden = false
        state.filters = emptySet()
    }

    BackHandler(enabled = state.moving != null || state.section != ExplorerSection.FILES) {
        if (state.moving != null) state.cancelMoving() else state.section = ExplorerSection.FILES
    }

    fun renameRequest(entry: VaultEntry, then: (VaultPath) -> Unit = {}) = CreateRequest(
        title = "Rename",
        place = entry.path.parent.value.ifEmpty { "Cloud" },
        action = "Rename",
        initialName = entry.name,
        allowsEmpty = false,
        onConfirm = { _, name -> state.rename(scope, entry, name, then)?.let(then) },
    )

    fun createRequest(parent: VaultPath): CreateRequest = if (isCloud) {
        CreateRequest(
            title = "New vault",
            place = cloud.repository,
            action = "Create",
            kinds = listOf(CreateKind("vault", "vault", "Vault", accent)),
            onConfirm = { _, name -> state.createFolder(scope, scope, name) },
        )
    } else {
        CreateRequest(
            title = "New",
            place = "In " + parent.fileName,
            action = "Create",
            kinds = listOf(
                CreateKind(TEXT, "note", "Text", Palette.kindNote, ".md"),
                CreateKind(CANVAS, "pen", "Canvas", Palette.kindCanvas, ".vnote"),
                CreateKind(FOLDER, "folder", "Folder", Palette.kindFolder),
            ),
            onConfirm = { kind, name ->
                val created = when (kind?.key) {
                    FOLDER -> state.createFolder(scope, parent, name)
                    CANVAS -> state.createCanvas(scope, parent, name)
                    else -> state.createText(scope, parent, name)
                }
                if (kind?.key != FOLDER) created?.let { state.vault.entry(it) as? VaultEntry.Note }?.let(onOpenNote)
            },
        )
    }

    val undo = state.undo
    LaunchedEffect(undo) {
        if (undo == null) return@LaunchedEffect
        delay(undo.durationMilliseconds.toLong())
        if (state.undo === undo) state.undo = null
    }

    PublishChrome(
        owner,
        ChromePage(
            title = if (isCloud) "Cloud" else scope.fileName,
            caption = if (isCloud || scope.parent.isRoot) "" else scope.parent.trail(),
            onTitle = if (isCloud) ({ isCloudOpen = !isCloudOpen }) else ({ state.vault.entry(scope)?.let { entry -> create = renameRequest(entry, onScopeRenamed) } }),
            onBack = onBack,
            modeAction = if (state.moving == null && arranging == null && state.section != ExplorerSection.FILES) TopAction("trash", Palette.textBright) { isTrashOpen = !isTrashOpen } else null,
            action = if (state.moving != null) null else TopAction("graph", Palette.textBright, onGraph),
            settingsTitle = if (isCloud) "Cloud" else "Vault",
            settings = {
                SettingsSection(if (isCloud) "Cloud" else "Vault") {
                    ToggleRow("Show attachments", showsAttachments, Preferences::setShowsAttachments)
                    ToggleRow("Show file extensions", showsExtensions, Preferences::setShowsExtensions)
                }
            },
            barKey = if (arranging != null) ARRANGE_BAR else if (state.moving != null) MOVE_BAR else SECTIONS_BAR,
            bar = {
                if (arranging != null) {
                    Box(Modifier.padding(start = 18.dp, end = 8.dp)) {
                        BasicText("DRAG TO ARRANGE", style = Type.action.copy(color = Palette.navigation), maxLines = 1)
                    }
                    BarButton("check", Palette.navigation, onClick = {
                        Haptics.confirm(context)
                        arranging = null
                    })
                } else if (state.moving != null) {
                    BarButton("close", Palette.textMuted, onClick = { state.cancelMoving() })
                    Box(Modifier.padding(horizontal = 8.dp)) {
                        BasicText(("Into " + state.selectedFolder(scope).fileName.ifEmpty { "Cloud" }).uppercase(), style = Type.action.copy(color = Palette.navigation), maxLines = 1)
                    }
                    BarButton("check", Palette.navigation, onClick = {
                        Haptics.confirm(context)
                        state.finishMoving(scope)
                    })
                } else {
                    SectionNav(state.section) { state.section = it }
                    BarButton("plus_solid", LocalAccent.current, onClick = { create = createRequest(state.selectedFolder(scope)) })
                }
            },
            upperKey = undo,
            upperFill = Palette.panelSolid,
            upper = {
                val offer = undo
                if (offer != null) UndoContent(offer, onUndo = { if (state.undo === offer) state.undo = null }, modifier = Modifier.height(UNDO_HEIGHT))
            },
            overlay = {
                HoldMenuHost(
                    state.held?.let { held ->
                    remember(held) {
                        menuFor(
                            state, scope, held, isCloud, showsExtensions, held.entry.path.value in hidden, ::renameRequest, ::createRequest,
                            onIcon = { folder ->
                                iconFor = folder
                                isIconOpen = true
                            },
                            onArrange = { arranging = state.tree(scope).filter { it.entry is VaultEntry.Folder }.map { it.entry.path } },
                            onView = { entry ->
                                when (entry) {
                                    is VaultEntry.Folder -> onOpenVault(entry.path)
                                    is VaultEntry.Note -> onOpenNote(entry)
                                    is VaultEntry.Attachment -> Unit
                                }
                            },
                        ) { create = it }
                    }
                },
                    onDismiss = { state.held = null },
                    topRoom = MENU_TOP_ROOM.dp,
                    bottomRoom = MENU_BOTTOM_ROOM.dp,
                )
                CreateSheet(create, onDismiss = { create = null })
                FailureNote(state)
                if (isCloud && chrome != null) {
                    SettingsPanel(chrome, isShown = isCloudOpen, onDismiss = { isCloudOpen = false; Preferences.adoptRepositoryFolder() }, maximumHeight = CLOUD_PANEL_HEIGHT, fromTitle = false) {
                        CloudSettings(cloud)
                    }
                }
                if (chrome != null) {
                    SettingsPanel(chrome, isShown = isIconOpen, onDismiss = { isIconOpen = false }, maximumHeight = CLOUD_PANEL_HEIGHT) {
                        IconPicker(
                            iconFor,
                            iconFor?.let { rememberVaultImage(state.vault.root, it) },
                            onUpload = { pickIcon.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            onColor = { color -> iconFor?.let { state.setColor(scope, it, color); iconFor = (state.vault.entry(it.path) as? VaultEntry.Folder) ?: it } },
                        ) { glyph ->
                            iconFor?.let { state.setIcon(scope, it, glyph) }
                            isIconOpen = false
                        }
                    }
                    SettingsPanel(chrome, isShown = isTrashOpen, onDismiss = { isTrashOpen = false }, maximumHeight = TRASH_PANEL_HEIGHT) {
                        TrashList(
                            state.trash,
                            scope,
                            onRestore = { item, into -> state.restoreTrashed(scope, item, into) },
                            onPurge = { item -> state.purgeTrashed(scope, item) },
                        )
                    }
                }
            },
            isVeiled = state.held != null,
        ),
    )

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + LIST_TOP
    var cardStep by remember { mutableStateOf(1f) }
    val hold = { entry: VaultEntry, anchor: Rect, finger: Offset, isCard: Boolean ->
        state.lifted = entry.path
        state.held = HeldRow(entry, anchor, finger, isCard)
    }
    val holdRow = { row: ExplorerRow, anchor: Rect, finger: Offset ->
        state.lifted = row.entry.path
        state.held = HeldRow(row.entry, anchor, finger, caption = row.caption, counts = if (row.entry is VaultEntry.Folder) row.items to row.folders else null)
    }
    PullToSync(
        Modifier.fillMaxSize(),
        onPull = if (isCloud || state.section != ExplorerSection.FILES) null else ({ state.revealHidden() }),
        pullLabel = if (state.isShowingHidden) "Hide" else "Reveal",
        pullGlyph = if (state.isShowingHidden) "eye_off" else "eye",
    ) {
        AnimatedContent(
            targetState = state.section,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                fadeIn(tween(Motion.press, Motion.sectionEnterDelay))
                    .togetherWith(fadeOut(tween(Motion.sectionLeave, easing = Motion.powerTwoIn)))
            },
            label = "explorer-section",
        ) { section ->
            val rows = state.rows(scope, section, showsAttachments, hidden)
            var isSettled by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(Motion.entryRevealWindow.toLong())
                isSettled = true
            }
            val placement = if (isSettled) PLACEMENT else null
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top, bottom = LIST_BOTTOM),
            ) {
                if (section == ExplorerSection.SEARCH) item(key = "search") { SearchField(state) }
                if (isCloud && section == ExplorerSection.FILES) {
                    item(key = "cloud") { CloudNote(cloud) { isCloudOpen = true } }
                    val allVaults = state.tree(scope).filter { it.entry is VaultEntry.Folder }
                    val order = arranging
                    val vaults = if (order != null) order.mapNotNull { path -> allVaults.firstOrNull { it.entry.path == path } }
                    else allVaults
                    items(vaults, key = { "vault:" + it.entry.path.value }) { node ->
                        val isDragged = drag.path == node.entry.path
                        VaultCard(
                            node,
                            entrance = rememberEntrance(state, vaults.indexOf(node)),
                            isLifted = state.lifted == node.entry.path,
                            isArranging = order != null,
                            drag = drag,
                            onOpen = { onOpenVault(node.entry.path) },
                            onHold = { anchor, finger -> hold(node.entry, anchor, finger, true) },
                            onDragBy = { amount ->
                                val current = arranging ?: return@VaultCard
                                drag.offset += amount
                                val index = current.indexOf(node.entry.path)
                                val step = cardStep
                                if (drag.offset > step / 2f && index < current.lastIndex) {
                                    arranging = current.toMutableList().apply { add(index + 1, removeAt(index)) }
                                    drag.offset -= step
                                    Haptics.tick(context)
                                } else if (drag.offset < -step / 2f && index > 0) {
                                    arranging = current.toMutableList().apply { add(index - 1, removeAt(index)) }
                                    drag.offset += step
                                    Haptics.tick(context)
                                }
                            },
                            image = rememberVaultImage(state.vault.root, node.entry as VaultEntry.Folder),
                            onDragEnd = {
                                drag.path = null
                                drag.offset = 0f
                                arranging?.let { ordered -> state.reorder(scope, ordered.mapNotNull { path -> allVaults.firstOrNull { it.entry.path == path }?.entry as? VaultEntry.Folder }) }
                            },
                            modifier = Modifier
                                .zIndex(if (isDragged) 1f else 0f)
                                .animateItem(fadeInSpec = null, placementSpec = if (isDragged) null else placement, fadeOutSpec = FADE_OUT)
                                .onSizeChanged { cardStep = it.height.toFloat() },
                        )
                    }
                    if (allVaults.isEmpty() && state.isLoaded(scope)) item(key = "no-vaults") {
                        BasicText("NO VAULTS YET. + MAKES ONE.", style = Type.microLabel, modifier = Modifier.padding(start = 8.dp, top = 24.dp))
                    }
                    val loose = rows.filter { it.entry !is VaultEntry.Folder }
                    if (loose.isNotEmpty()) item(key = "loose-label") {
                        BasicText("LOOSE IN THE CLOUD", style = Type.microLabel, modifier = Modifier.padding(start = 8.dp, top = 28.dp, bottom = 8.dp))
                    }
                    items(loose, key = { it.entry.path.value }) { row ->
                        EntryRow(
                            modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = placement, fadeOutSpec = FADE_OUT),
                            row = row,
                            entrance = rememberEntrance(state, vaults.size + loose.indexOf(row)),
                            isSelected = false,
                            isDimmed = false,
                            isLifted = state.lifted == row.entry.path,
                            showsExtensions = showsExtensions,
                            onTap = { (row.entry as? VaultEntry.Note)?.let(onOpenNote) },
                            onHold = { anchor, finger -> holdRow(row, anchor, finger) },
                        )
                    }
                } else {
                    if (section == ExplorerSection.FILES) {
                        item(key = "filters") { FilterBar(state.filters, filterPop, state::toggleFilter) }
                        if (state.moving != null) item(key = "root") {
                            ScopeRow(scope.fileName, isSelected = state.selectedFolder(scope) == scope, isMoving = true) { state.select(scope, scope) }
                        }
                    }
                    items(rows, key = { it.entry.path.value }) { row ->
                        val rank = rows.indexOf(row)
                        val entrance = rememberEntrance(state, rank)
                        Column(Modifier.animateItem(fadeInSpec = null, placementSpec = placement, fadeOutSpec = FADE_OUT)) {
                        if (row.heading.isNotEmpty()) GroupHeading(row.heading, isFirst = rows.firstOrNull { it.heading.isNotEmpty() } === row, entrance = entrance)
                        EntryRow(
                            row = row,
                            entrance = entrance,
                            isSelected = row.entry is VaultEntry.Folder && row.entry.path == state.selectedFolder(scope),
                            isDimmed = state.moving != null && row.entry !is VaultEntry.Folder,
                            isLifted = state.lifted == row.entry.path,
                            showsExtensions = showsExtensions,
                            isHoldable = state.moving == null,
                            onTap = {
                                when (val entry = row.entry) {
                                    is VaultEntry.Folder -> if (state.moving == null && row.items == 0 && row.folders == 0) {
                                        state.select(scope, entry.path)
                                        create = createRequest(entry.path)
                                    } else if (section == ExplorerSection.FILES) state.toggle(scope, entry, rank) else {
                                        state.section = ExplorerSection.FILES
                                        state.toggle(scope, entry)
                                    }
                                    is VaultEntry.Note -> if (state.moving == null) onOpenNote(entry)
                                    is VaultEntry.Attachment -> Unit
                                }
                            },
                            onHold = { anchor, finger -> holdRow(row, anchor, finger) },
                            onIcon = if (row.entry is VaultEntry.Folder && state.moving == null) ({ onOpenVault(row.entry.path) }) else null,
                        )
                        }
                    }
                    if (rows.isEmpty() && state.isLoaded(scope) && !(section == ExplorerSection.SEARCH && state.query.isBlank())) item(key = "empty") {
                        BasicText(
                            when (section) {
                                ExplorerSection.SEARCH -> "NOTHING FOUND"
                                ExplorerSection.RECENT -> "NO NOTES YET"
                                ExplorerSection.FILES -> "NO CONTENT"
                            },
                            style = Type.microLabel.copy(textAlign = TextAlign.Center),
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionNav(active: ExplorerSection, onSelect: (ExplorerSection) -> Unit) {
    val accent = LocalAccent.current
    NavBar(ExplorerSection.entries, active, onSelect, hasGlass = false) { section ->
        val ink by animateColorAsState(if (section == active) accent else Palette.textMuted, tween(Motion.state), label = "section-ink")
        Glyph(section.glyph, ink)
    }
}

@Composable
private fun SearchField(state: ExplorerState) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier.padding(bottom = 12.dp).fillMaxWidth().glass(Shapes.capsule).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Glyph("search", LocalAccent.current, size = 18.dp)
        Box(Modifier.weight(1f)) {
            if (state.query.isEmpty()) BasicText("Search names and text", style = Type.row.copy(color = Palette.textFaint))
            BasicTextField(
                value = state.query,
                onValueChange = { state.query = it },
                singleLine = true,
                textStyle = Type.row.copy(color = Palette.textBright),
                cursorBrush = SolidColor(LocalAccent.current),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
    }
}

@Composable
private fun CloudNote(cloud: CloudInfo, onConnect: () -> Unit) {
    if (cloud.repository.isNotEmpty() && cloud.onAllowSharedStorage == null) return
    Row(Modifier.padding(bottom = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (cloud.repository.isEmpty()) ActionPill("github", "Connect GitHub", LocalAccent.current, onClick = onConnect)
        cloud.onAllowSharedStorage?.let { allow -> ActionPill("folder", "Use shared Documents", Palette.navigation, onClick = allow) }
    }
}

@Composable
private fun CloudSettings(cloud: CloudInfo) {
    val repository by Preferences.repository
    val branch by Preferences.branch
    val token by Preferences.token
    val sync = LocalSync.current
    SettingsSection("GitHub") {
        FoldRow(
            "Repository",
            repository.ifEmpty { "Not set" },
            tag = branch,
            onFold = { isOpen -> if (!isOpen) Preferences.adoptRepositoryFolder() },
        ) {
            FieldRow("Owner / name", repository, "owner/name", Preferences::setRepository)
            FieldRow("Branch", branch, "main", Preferences::setBranch)
        }
        FoldRow(
            "Access token",
            if (token.isEmpty()) "Not set" else TOKEN_MASK,
            trailing = { if (token.isNotEmpty()) CopyButton("Access token", token) },
        ) {
            FieldRow("Token", token, "Fine-grained, contents read and write", Preferences::setToken)
        }
        if (sync != null) {
            ActionRow(
                "sync",
                if (sync.isRunning) "Syncing…" else "Sync files",
                Palette.navigation,
                onClick = { if (sync.isRunning) sync.cancel() else sync.start() },
                detail = if (sync.isRunning) "Cancel" else null,
                note = sync.message,
            )
        }
        ActionRow("folder", cloud.storage, Palette.textMuted, onClick = { cloud.onAllowSharedStorage?.invoke() ?: cloud.onOpenStorage() }, detail = if (cloud.onAllowSharedStorage != null) "Share" else "Open")
    }
}

internal class FilterPop {
    var hasPopped = false
}

@Composable
private fun FilterBar(chosen: Set<EntryKind>, pop: FilterPop, onToggle: (EntryKind) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        EntryKind.entries.forEachIndexed { index, kind ->
            val isOn = kind in chosen
            val tint = kindTint(kind)
            val ground by animateColorAsState(if (isOn) tint.copy(alpha = CHIP_WASH) else Palette.card, tween(Motion.state), label = "filter-ground")
            val edge by animateColorAsState(if (isOn) tint.copy(alpha = CHIP_EDGE) else Palette.cardEdge, tween(Motion.state), label = "filter-edge")
            val arrival = remember { Animatable(if (pop.hasPopped) 1f else 0f) }
            val inner = remember { Animatable(if (pop.hasPopped) 1f else 0f) }
            LaunchedEffect(Unit) {
                if (arrival.value >= 1f) return@LaunchedEffect
                delay((Motion.sectionEnterDelay + Motion.sectionEnter + index * Motion.explorerRowStagger).toLong())
                launch { arrival.animateTo(1f, tween(Motion.state, easing = Motion.backOut)) }
                delay(Motion.press.toLong())
                inner.animateTo(1f, tween(Motion.state, easing = Motion.backOut))
                if (index == EntryKind.entries.lastIndex) pop.hasPopped = true
            }
            var isFirstChoice by remember { mutableStateOf(true) }
            LaunchedEffect(isOn) {
                if (isFirstChoice) {
                    isFirstChoice = false
                    return@LaunchedEffect
                }
                inner.snapTo(0f)
                inner.animateTo(1f, tween(Motion.state, easing = Motion.backOut))
            }
            Box(
                Modifier
                    .graphicsLayer {
                        val share = arrival.value
                        alpha = share.coerceIn(0f, 1f)
                        scaleX = share
                        scaleY = share
                    }
                    .pressable(onClick = { onToggle(kind) })
                    .clip(Shapes.capsule)
                    .background(ground)
                    .border(1.dp, edge, Shapes.capsule)
                    .size(CHIP_SIZE),
                contentAlignment = Alignment.Center,
            ) {
                val innerPop = Modifier.graphicsLayer {
                    val share = inner.value
                    alpha = share.coerceIn(0f, 1f)
                    scaleX = share
                    scaleY = share
                    rotationZ = (1f - share) * CHIP_TURN
                }
                if (kind == EntryKind.TEXT) {
                    BasicText(".MD", innerPop, style = Type.microLabel.copy(color = tint, letterSpacing = Type.microLabel.letterSpacing * TIGHT_SPACING))
                } else {
                    Glyph(kind.glyph, tint, innerPop, size = 18.dp)
                }
            }
        }
    }
}

private fun kindTint(kind: EntryKind): Color = when (kind) {
    EntryKind.FOLDER -> Palette.kindFolder
    EntryKind.TEXT -> Palette.kindNote
    EntryKind.CANVAS -> Palette.kindCanvas
    EntryKind.FILE -> Palette.textFaint
}

@Composable
private fun GroupHeading(label: String, isFirst: Boolean, entrance: Entrance, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = if (isFirst) 4.dp else 14.dp, bottom = 6.dp)) {
        if (!isFirst) Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.divider))
        SymbolText(
            label.uppercase(),
            Type.microLabel.copy(color = Palette.textFaint),
            Modifier.padding(top = if (isFirst) 0.dp else 14.dp),
            typesIn = entrance.isEntering,
            delayMilliseconds = entrance.delay,
        )
    }
}

internal class Entrance(val isEntering: Boolean, val delay: Int, val arrival: Animatable<Float, AnimationVector1D>)

@Composable
internal fun rememberEntrance(state: ExplorerState, rank: Int): Entrance {
    val entrance = remember {
        val isEntering = SystemClock.uptimeMillis() - state.revealMark < Motion.entryRevealWindow && rank >= state.revealFrom
        val delay = if (isEntering) (rank - state.revealFrom).coerceIn(0, ENTRANCE_RANK_LIMIT) * Motion.entryRevealStagger else 0
        Entrance(isEntering, delay, Animatable(if (isEntering) 0f else 1f))
    }
    LaunchedEffect(entrance) {
        if (entrance.arrival.value >= 1f) return@LaunchedEffect
        delay(entrance.delay.toLong())
        entrance.arrival.animateTo(1f, tween(Motion.sectionEnter, easing = Motion.powerTwoOut))
    }
    return entrance
}

@Composable
private fun ScopeRow(name: String, isSelected: Boolean, isMoving: Boolean, onTap: () -> Unit) {
    val accent = LocalAccent.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(Shapes.row)
            .background(if (isSelected) Palette.selectedWash else Color.Transparent)
            .pointerInput(onTap) { detectTapGestures(onTap = { onTap() }) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Glyph("vault", if (isMoving && isSelected) Palette.navigation else accent, size = 20.dp)
        BasicText(name.uppercase(), style = Type.navigation, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EntryRow(
    modifier: Modifier = Modifier,
    row: ExplorerRow,
    entrance: Entrance,
    isSelected: Boolean,
    isDimmed: Boolean,
    isLifted: Boolean,
    showsExtensions: Boolean,
    onTap: () -> Unit,
    onHold: (Rect, Offset) -> Unit,
    isHoldable: Boolean = true,
    onIcon: (() -> Unit)? = null,
) {
    val charge = rememberLiftCharge()
    val density = LocalDensity.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var iconBounds by remember { mutableStateOf(Rect.Zero) }
    var downX by remember { mutableStateOf(Float.NaN) }
    val reach = with(density) { ICON_REACH.toPx() }
    Row(
        modifier
            .fillMaxWidth()
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .graphicsLayer {
                alpha = if (isLifted) 0f else entrance.arrival.value * (if (isDimmed) DIMMED_ALPHA else 1f) * (if (row.isHidden) HIDDEN_ALPHA else 1f)
            }
            .pointerInput(Unit) {
                awaitEachGesture { downX = bounds.left + awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position.x }
            }
            .liftOnHold(
                charge,
                isEnabled = isHoldable,
                onTap = {
                    val isOnIcon = onIcon != null && downX in (iconBounds.left - reach)..(iconBounds.right + reach)
                    if (isOnIcon) onIcon?.invoke() else onTap()
                },
                onLift = { finger -> onHold(bounds, bounds.topLeft + finger) },
            )
            .clip(Shapes.row)
            .background(if (isSelected) Palette.selectedWash else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (row.guide.isNotEmpty()) BasicText(row.guide, style = Type.guide, maxLines = 1, softWrap = false)
        EntryFace(row.entry, row.caption, showsExtensions, entrance, Modifier.weight(1f), counts = if (row.entry is VaultEntry.Folder) row.items to row.folders else null, onIconPlaced = if (onIcon == null) null else ({ iconBounds = it }))
        if (row.isHidden) Glyph("eye_off", Palette.textFaint, Modifier.padding(start = 8.dp), size = 16.dp)
    }
}

@Composable
private fun EntryFace(entry: VaultEntry, caption: String, showsExtensions: Boolean, entrance: Entrance?, modifier: Modifier = Modifier, counts: Pair<Int, Int>? = null, captionLines: Int = 1, onIconPlaced: ((Rect) -> Unit)? = null) {
    val accent = LocalAccent.current
    val (glyph, tint) = when (entry) {
        is VaultEntry.Folder -> (entry.record?.icon?.takeIf { it in VAULT_ICONS && it != "vault" } ?: "folder") to (entry.record?.color?.let { Color(Tokens.parseColor(it)) } ?: accent)
        is VaultEntry.Note -> (if (entry.kind == NoteKind.TEXT) "note" else "pen") to (if (entry.kind == NoteKind.TEXT) Palette.textBody else Palette.markerTint)
        is VaultEntry.Attachment -> "paper" to Palette.textFaint
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Row(Modifier.bannerCut(), verticalAlignment = Alignment.CenterVertically) {
                Glyph(
                    glyph,
                    tint,
                    (if (onIconPlaced == null) Modifier else Modifier.onGloballyPositioned { onIconPlaced(it.boundsInRoot()) }).graphicsLayer {
                        val share = entrance?.let { iconShare(it.arrival.value) } ?: 1f
                        alpha = share
                        translationX = -(1f - share) * ICON_SLIDE.toPx()
                    },
                    size = 20.dp,
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    LabelReveal(
                        entry.name,
                        Type.row.copy(color = if (entry is VaultEntry.Attachment) Palette.textFaint else Palette.textBody),
                        isRevealing = entrance?.isEntering == true,
                        delayMilliseconds = entrance?.delay ?: 0,
                        tempo = RevealTempo.navigate,
                    )
                    if (caption.isNotEmpty()) BasicText(caption.uppercase(), style = Type.microLabel.copy(color = Palette.textFaint), maxLines = captionLines, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (showsExtensions && entry is VaultEntry.Note) SymbolText(
            "." + entry.kind.extension.uppercase(),
            Type.microLabel,
            Modifier.padding(start = 10.dp).bannerCut(),
            typesIn = entrance?.isEntering == true,
            delayMilliseconds = (entrance?.delay ?: 0) + Motion.press,
        )
        if (counts != null && (counts.first > 0 || counts.second > 0)) {
            Row(Modifier.padding(start = 10.dp).bannerCut(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (counts.first > 0) {
                    Glyph("paper", Palette.textFaint, size = 13.dp)
                    BasicText(counts.first.toString(), style = Type.microLabel.copy(letterSpacing = Type.microLabel.letterSpacing * TIGHT_SPACING), maxLines = 1)
                }
                if (counts.first > 0 && counts.second > 0) Spacer(Modifier.width(6.dp))
                if (counts.second > 0) {
                    Glyph("folder", Palette.textFaint, size = 13.dp)
                    BasicText(counts.second.toString(), style = Type.microLabel.copy(letterSpacing = Type.microLabel.letterSpacing * TIGHT_SPACING), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun FailureNote(state: ExplorerState) {
    val failure = state.failure
    var shown by remember { mutableStateOf(failure) }
    if (failure != null) shown = failure
    LaunchedEffect(failure) {
        if (failure == null) return@LaunchedEffect
        delay(Motion.undo.toLong())
        state.failure = null
    }
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = LIST_TOP), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(failure != null, enter = fadeIn(tween(Motion.overlayEnter, easing = Motion.powerTwoOut)), exit = fadeOut(tween(Motion.overlayLeave, easing = Motion.powerTwoIn))) {
            BasicText((shown ?: "").uppercase(), style = Type.microLabel.copy(color = Palette.destructive), modifier = Modifier.glass(Shapes.capsule).padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

private fun menuFor(
    state: ExplorerState,
    scope: VaultPath,
    held: HeldRow,
    isCloud: Boolean,
    showsExtensions: Boolean,
    isHidden: Boolean,
    renameRequest: (VaultEntry, (VaultPath) -> Unit) -> CreateRequest,
    createRequest: (VaultPath) -> CreateRequest,
    onIcon: (VaultEntry.Folder) -> Unit,
    onArrange: () -> Unit,
    onView: (VaultEntry) -> Unit,
    show: (CreateRequest) -> Unit,
): HoldMenuRequest {
    val entry = held.entry
    val folder = entry as? VaultEntry.Folder
    val rows = listOf(
        buildList {
            if (entry !is VaultEntry.Attachment) add(HoldMenuOption("eye", "View", Palette.navigation) { onView(entry) })
            if (!isCloud) {
                add(
                    if (isHidden) HoldMenuOption("eye", "Show", Palette.view) { Preferences.setHidden(entry.path.value, false) }
                    else HoldMenuOption("eye_off", "Hide", Palette.view) { Preferences.setHidden(entry.path.value, true) },
                )
            }
        },
        buildList {
            if (folder != null) {
                add(HoldMenuOption("plus", "Add", Palette.create) {
                    state.select(scope, folder.path)
                    show(createRequest(folder.path))
                })
            }
            if (!isCloud) add(HoldMenuOption("move", "Move", Palette.navigation) { state.startMoving(scope, entry) })
            if (folder != null && isCloud) add(HoldMenuOption("grip", "Arrange", Palette.navigation) { onArrange() })
        },
        buildList {
            add(HoldMenuOption("text", "Rename", Palette.edit) { show(renameRequest(entry) {}) })
            if (folder != null) add(HoldMenuOption("color", "Style", Palette.importing) { onIcon(folder) })
        },
        listOf(HoldMenuOption("trash", "Delete", Palette.destructive, isDestructive = true) { state.delete(scope, entry) }),
    )
    val node = if (held.isCard) state.tree(scope).firstOrNull { it.entry.path == entry.path } else null
    val face: @Composable () -> Unit = if (held.isCard && entry is VaultEntry.Folder) {
        { VaultFace(entry, node?.let(::countNotes) ?: 0, node?.let(::countFolders) ?: 0, Entrance(false, 0, Animatable(1f)), image = rememberVaultImage(state.vault.root, entry)) }
    } else {
        {
            val dates = if (entry is VaultEntry.Note) rememberNoteDates(state.vault, entry.path) else null
            EntryFace(
                entry,
                dates?.let { "Created ${it.created}\nEdited ${it.edited}" } ?: held.caption,
                showsExtensions,
                null,
                Modifier.padding(horizontal = 18.dp),
                counts = held.counts,
                captionLines = 2,
            )
        }
    }
    return HoldMenuRequest(held.anchor, held.finger, rows, face = face, isCard = held.isCard, onLanded = { if (state.lifted == entry.path) state.lifted = null })
}

private const val TOKEN_MASK = "••••••••••••••••"
private const val TEXT = "text"
private const val CANVAS = "canvas"
private const val FOLDER = "folder"
private const val SECTIONS_BAR = "explorer-sections"
private const val ARRANGE_BAR = "explorer-arrange"
private const val MOVE_BAR = "explorer-move"
private const val ENTRANCE_RANK_LIMIT = 16
private const val HIDDEN_ALPHA = 0.5f
private const val TIGHT_SPACING = 0.5f
private const val ICON_AFTER = 0.35f
private val ICON_REACH = 14.dp
private const val CHIP_WASH = 0.16f
private const val CHIP_EDGE = 0.55f
private const val CARD_GLOW = 0.22f
private const val CARD_GLOW_REACH = 0.9f
private const val CARD_SHEEN = 0.035f
private const val CARD_SHEEN_REACH = 0.5f
private const val CARD_EDGE_TINT = 0.35f
private const val BADGE_WASH = 0.14f
private const val BADGE_EDGE = 0.3f
private val BADGE_SIZE = 40.dp
private val CLOUD_PANEL_HEIGHT = 560.dp
private val PLACEMENT = tween<androidx.compose.ui.unit.IntOffset>(240, easing = Motion.powerThreeInOut)
private val FADE_OUT = tween<Float>(70, easing = Motion.powerTwoIn)
private val CHIP_SIZE = 44.dp
private val ICON_SLIDE = 14.dp
private const val CHIP_TURN = -90f
private val TRASH_PANEL_HEIGHT = 620.dp
private const val DIMMED_ALPHA = 0.35f
private const val MENU_TOP_ROOM = 60
private const val MENU_BOTTOM_ROOM = 80
private val LIST_TOP = 68.dp
private val LIST_BOTTOM = 150.dp
private val TILE_HEIGHT = 128.dp
private val UNDO_HEIGHT = 58.dp
