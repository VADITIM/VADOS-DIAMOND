package com.vaditim.notes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.BannerCuts
import com.vaditim.notes.design.LocalBannerCuts
import com.vaditim.notes.vault.Tokens
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

sealed interface Route {
    data object Cloud : Route
    data class VaultFolder(val path: VaultPath) : Route
    data class TextNote(val path: VaultPath) : Route
    data class CanvasNote(val path: VaultPath) : Route
    data class Graph(val scope: VaultPath, val focus: VaultPath?, val from: Route) : Route
}

private fun Route.parent(): Route = when (this) {
    Route.Cloud -> Route.Cloud
    is Route.VaultFolder -> Route.Cloud
    is Route.TextNote -> vaultOf(path)
    is Route.CanvasNote -> vaultOf(path)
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
    var route by remember(vault) { mutableStateOf<Route>(Route.Cloud) }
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
    sync.start = {
        sync.begin()
        Preferences.adoptRepositoryFolder()
        val target = VaultLocation.root(context, Preferences.vaultFolder.value)
        pulling[0] = scope.launch {
            val message = try {
                val result = runInterruptible(Dispatchers.IO) { CloudPull.pull(Preferences.repository.value, Preferences.branch.value, Preferences.token.value, target, CloudPull.ledgerFor(context.filesDir, Preferences.repository.value.trim(), Preferences.branch.value)) }
                explorer.refreshAll()
                listOfNotNull("${result.written} new", "${result.kept} kept", if (result.leftDeleted > 0) "${result.leftDeleted} left deleted" else null).joinToString(" · ")
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                explorer.refreshAll()
                "Pull cancelled"
            } catch (exception: Exception) {
                exception.message ?: "Pull failed"
            }
            sync.finish(message)
        }
    }
    sync.cancel = { pulling[0]?.cancel() }

    val cuts = remember { BannerCuts() }
    val noteDrop = with(LocalDensity.current) { NOTE_DROP.roundToPx() }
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
                        contentKey = { it::class },
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            val arrival = fadeIn(tween(Motion.press, Motion.sectionEnterDelay))
                            val isNote = targetState is Route.TextNote || targetState is Route.CanvasNote
                            (if (isNote) arrival + slideInVertically(tween(Motion.sectionEnter, Motion.sectionEnterDelay, Motion.powerTwoOut)) { -noteDrop } else arrival)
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
                                    onOpenNote = { note -> open(if (note.kind == NoteKind.TEXT) Route.TextNote(note.path) else Route.CanvasNote(note.path)) },
                                    onOpenVault = { open(Route.VaultFolder(it)) },
                                    onBack = if (folder.isRoot) null else back,
                                    onScopeRenamed = { route = Route.VaultFolder(it) },
                                    onGraph = { open(shown.graph()) },
                                )
                            }
                            is Route.TextNote -> MarkdownScreen(vault, shown.path, shown, onBack = back, onRenamed = { route = Route.TextNote(it) }, onGraph = { open(shown.graph()) })
                            is Route.CanvasNote -> CanvasScreen(vault, shown.path, shown, onBack = back, onRenamed = { route = Route.CanvasNote(it) }, onGraph = { open(shown.graph()) })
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
private val NOTE_DROP = 14.dp
