package com.vaditim.notes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.vaditim.notes.design.BannerCuts
import com.vaditim.notes.design.LocalBannerCuts
import com.vaditim.notes.vault.Tokens
import androidx.compose.ui.platform.LocalContext
import com.vaditim.notes.canvas.CanvasScreen
import com.vaditim.notes.design.Banner
import com.vaditim.notes.design.GlassLayers
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Preferences
import com.vaditim.notes.explorer.CloudInfo
import com.vaditim.notes.explorer.ExplorerScreen
import com.vaditim.notes.explorer.ExplorerState
import com.vaditim.notes.graph.GraphScreen
import com.vaditim.notes.markdown.MarkdownScreen
import com.vaditim.notes.ui.ChromeController
import com.vaditim.notes.ui.ChromeHost
import com.vaditim.notes.ui.LocalChrome
import com.vaditim.notes.ui.LocalSync
import com.vaditim.notes.ui.SyncState
import com.vaditim.notes.vault.NoteKind
import com.vaditim.notes.vault.Vault
import com.vaditim.notes.vault.VaultPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

sealed interface Route {
    data object Cloud : Route
    data class VaultFolder(val path: VaultPath) : Route
    data class TextNote(val path: VaultPath, val from: Route? = null) : Route
    data class CanvasNote(val path: VaultPath, val from: Route? = null) : Route
    data class Graph(val scope: VaultPath, val focus: VaultPath?, val from: Route) : Route
}

private fun Route.encoded(): List<String> = when (this) {
    Route.Cloud -> listOf(CLOUD)
    is Route.VaultFolder -> listOf(FOLDER, path.value)
    is Route.TextNote -> listOf(TEXT, path.value) + from?.encoded().orEmpty()
    is Route.CanvasNote -> listOf(CANVAS, path.value) + from?.encoded().orEmpty()
    is Route.Graph -> listOf(GRAPH, scope.value, focus?.value.orEmpty()) + from.encoded()
}

private fun decodedRoute(parts: List<String>): Route? = when (parts.firstOrNull()) {
    CLOUD -> Route.Cloud
    FOLDER -> Route.VaultFolder(VaultPath(parts[1]))
    TEXT -> Route.TextNote(VaultPath(parts[1]), decodedRoute(parts.drop(2)))
    CANVAS -> Route.CanvasNote(VaultPath(parts[1]), decodedRoute(parts.drop(2)))
    GRAPH -> Route.Graph(VaultPath(parts[1]), parts[2].takeIf { it.isNotEmpty() }?.let(::VaultPath), decodedRoute(parts.drop(3)) ?: Route.Cloud)
    else -> null
}

private val ROUTE_SAVER = listSaver<Route, String>(save = { it.encoded() }, restore = { decodedRoute(it) })

private fun Route.parent(): Route = when (this) {
    Route.Cloud -> Route.Cloud
    is Route.VaultFolder -> if (path.segments.size > 1) Route.VaultFolder(path.parent) else Route.Cloud
    is Route.TextNote -> from ?: vaultOf(path)
    is Route.CanvasNote -> from ?: vaultOf(path)
    is Route.Graph -> from
}

private fun Route.graph(): Route.Graph = when (this) {
    Route.Cloud -> Route.Graph(VaultPath.ROOT, null, this)
    is Route.VaultFolder -> Route.Graph(path, null, this)
    is Route.TextNote -> Route.Graph(scopeOf(path), path, this)
    is Route.CanvasNote -> Route.Graph(scopeOf(path), path, this)
    is Route.Graph -> this
}

private fun scopeOf(path: VaultPath): VaultPath = path.segments.takeIf { it.size > 1 }?.let { VaultPath(it.first()) } ?: VaultPath.ROOT

private fun vaultOf(path: VaultPath): Route = path.segments.takeIf { it.size > 1 }?.let { Route.VaultFolder(VaultPath(it.first())) } ?: Route.Cloud

@Composable
fun NotesApp(isSharedStorage: Boolean, onAllowSharedStorage: () -> Unit) {
    val context = LocalContext.current
    val vaultFolder by Preferences.vaultFolder
    val vault = remember(isSharedStorage, vaultFolder) { Vault(VaultLocation.root(context, vaultFolder), VaultLocation.device(context)) }
    val scope = rememberCoroutineScope()
    val explorer = remember(vault) { ExplorerState(vault, scope) }
    val chrome = remember { ChromeController() }
    var route by rememberSaveable(vault, stateSaver = ROUTE_SAVER) { mutableStateOf<Route>(Route.Cloud) }
    val sync = remember { SyncState() }
    SideEffect { chrome.current = route }

    val accentHex by Preferences.accentHex
    val isBannerShown by Preferences.isBannerShown
    val isBannerMoving by Preferences.isBannerMoving
    val isBannerMovingInCanvas by Preferences.isBannerMovingInCanvas
    val bannerOpacity by Preferences.bannerOpacity
    val bannerHex by Preferences.bannerHex
    val isBannerCut by Preferences.isBannerCut
    val repository by Preferences.repository

    val open: (Route) -> Unit = { next ->
        chrome.isSettingsOpen = false
        route = next
    }
    val back = { open(route.parent()) }
    BackHandler(enabled = route != Route.Cloud && !chrome.isSettingsOpen, onBack = back)
    val storage = VaultLocation.label(vaultFolder)
    val allowShared = if (isSharedStorage) null else onAllowSharedStorage
    val pulling = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val ledger = { CloudPull.ledgerFor(context.filesDir, Preferences.repository.value.trim(), Preferences.branch.value) }
    val latestExplorer by rememberUpdatedState(explorer)
    val pull = { isQuiet: Boolean ->
        if (sync.begin(isQuiet)) {
            val target = Vault(VaultLocation.root(context, Preferences.vaultFolder.value), VaultLocation.device(context))
            pulling[0] = scope.launch {
                try {
                    val changes = runInterruptible(Dispatchers.IO) { CloudPull.pull(Preferences.repository.value, Preferences.branch.value, Preferences.token.value, target, ledger()) }
                    if (changes.paths.isNotEmpty() || !sync.isQuiet) latestExplorer.refreshAll()
                    sync.finish(changes.summary(), changes.paths)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    latestExplorer.refreshAll()
                    sync.finish(null)
                } catch (exception: Exception) {
                    latestExplorer.refreshAll()
                    sync.finish(if (sync.isQuiet) null else exception.message ?: "Sync failed")
                }
            }
        }
    }
    sync.start = {
        Preferences.adoptRepositoryFolder()
        pull(false)
    }
    sync.cancel = { pulling[0]?.cancel() }
    val refresh by rememberUpdatedState { pull(true) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        var tried = 0L
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val synced = ledger().lastModified()
                val waited = System.currentTimeMillis() - maxOf(synced, tried)
                if (waited in 0 until REFRESH_EVERY) {
                    delay(minOf(REFRESH_EVERY - waited, REFRESH_CHECK))
                    continue
                }
                val folder = Preferences.folderFor(Preferences.repository.value)
                if (synced > 0 && folder.isNotEmpty() && folder == Preferences.vaultFolder.value) refresh()
                tried = System.currentTimeMillis()
            }
        }
    }

    val cuts = remember { BannerCuts() }
    val isVeiled = chrome.page?.isVeiled == true
    val veil by animateFloatAsState(if (isVeiled) 1f else 0f, tween(Motion.state, easing = Motion.powerTwoOut), label = "content-veil")
    CompositionLocalProvider(
        LocalAccent provides Color(Tokens.parseColor(accentHex)),
        LocalChrome provides chrome,
        LocalSync provides sync,
        LocalBannerCuts provides if (isBannerShown && isBannerCut) cuts else null,
    ) {
        Box(Modifier.fillMaxSize().background(Palette.ground)) {
            GlassLayers(Modifier.fillMaxSize(), content = {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val radius = veil * CONTENT_BLUR.toPx()
                        renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Decal) else null
                    },
                ) {
                    AnimatedVisibility(
                        isBannerShown,
                        enter = fadeIn(tween(Motion.sectionEnter, easing = Motion.powerTwoOut)),
                        exit = fadeOut(tween(Motion.sectionLeave, easing = Motion.powerTwoIn)),
                    ) {
                        Banner(
                            color = Color(Tokens.parseColor(bannerHex)),
                            opacity = bannerOpacity,
                            isMoving = isBannerMoving && (isBannerMovingInCanvas || route !is Route.CanvasNote),
                            modifier = Modifier.fillMaxSize(),
                            cuts = if (isBannerCut) cuts else null,
                        )
                    }
                    AnimatedContent(
                        targetState = route,
                        contentKey = { it::class.java.name },
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val entrance = if (targetState is Route.TextNote) {
                                fadeIn(tween(Motion.sectionEnter, Motion.sectionEnterDelay, Motion.powerTwoOut)) +
                                    slideInVertically(tween(Motion.sectionEnter, Motion.sectionEnterDelay, Motion.backOut)) { it / NOTE_RISE_SHARE } +
                                    scaleIn(tween(Motion.sectionEnter, Motion.sectionEnterDelay, Motion.backOut), initialScale = NOTE_ENTER_SCALE)
                            } else {
                                fadeIn(tween(Motion.press, Motion.sectionEnterDelay))
                            }
                            entrance
                                .togetherWith(fadeOut(tween(Motion.sectionLeave, easing = Motion.powerTwoIn)))
                                .using(null)
                        },
                        contentAlignment = Alignment.BottomCenter,
                        label = "route",
                    ) { shown ->
                        when (shown) {
                            Route.Cloud, is Route.VaultFolder -> {
                                val folder = (shown as? Route.VaultFolder)?.path ?: VaultPath.ROOT
                                ExplorerScreen(
                                    state = explorer,
                                    scope = folder,
                                    owner = shown,
                                    cloud = CloudInfo(repository, storage, allowShared, onOpenStorage = { VaultLocation.open(context, vaultFolder) }),
                                    onOpenNote = { note -> open(if (note.kind == NoteKind.TEXT) Route.TextNote(note.path, shown) else Route.CanvasNote(note.path, shown)) },
                                    onOpenVault = { open(Route.VaultFolder(it)) },
                                    onBack = if (folder.isRoot) null else back,
                                    onScopeRenamed = { route = Route.VaultFolder(it) },
                                    onGraph = { open(shown.graph()) },
                                )
                            }
                            is Route.TextNote -> MarkdownScreen(vault, shown.path, shown, onBack = back, onRenamed = { route = shown.copy(path = it) }, onGraph = { open(shown.graph()) })
                            is Route.CanvasNote -> CanvasScreen(vault, shown.path, shown, onBack = back, onRenamed = { route = shown.copy(path = it) }, onGraph = { open(shown.graph()) })
                            is Route.Graph -> GraphScreen(
                                vault = vault,
                                scope = shown.scope,
                                focus = shown.focus,
                                owner = shown,
                                onBack = back,
                                onOpen = { path, kind -> open(if (kind == NoteKind.TEXT) Route.TextNote(path) else Route.CanvasNote(path)) },
                                onCreated = { explorer.refreshAll() },
                            )
                        }
                    }
                }
            }, overlay = {
                ChromeHost(chrome)
                SettingsSheet(chrome)
            })
        }
    }
}

private val CONTENT_BLUR = 10.dp

private const val REFRESH_EVERY = 5 * 60_000L
private const val REFRESH_CHECK = 15_000L
private const val CLOUD = "cloud"
private const val FOLDER = "folder"
private const val TEXT = "text"
private const val CANVAS = "canvas"
private const val GRAPH = "graph"
private const val NOTE_RISE_SHARE = 40
private const val NOTE_ENTER_SCALE = 0.97f
