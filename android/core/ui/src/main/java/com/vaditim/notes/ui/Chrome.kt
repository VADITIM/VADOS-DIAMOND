package com.vaditim.notes.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.LabelReveal
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.glass
import com.vaditim.notes.design.pressable
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class TopAction(val glyph: String, val tint: Color? = null, val onClick: () -> Unit)

class ChromePage(
    val title: String,
    val caption: String = "",
    val onTitle: (() -> Unit)? = null,
    val onBack: (() -> Unit)? = null,
    val action: TopAction? = null,
    val modeAction: TopAction? = null,
    val settingsTitle: String = "",
    val settings: @Composable ColumnScope.() -> Unit = {},
    val barKey: Any? = null,
    val bar: @Composable RowScope.() -> Unit = {},
    val upperKey: Any? = null,
    val upperFill: Color = Color.Transparent,
    val upper: @Composable () -> Unit = {},
    val upperPopsItems: Boolean = false,
    val trailKey: Any? = null,
    val trail: @Composable () -> Unit = {},
    val leadKey: Any? = null,
    val lead: @Composable () -> Unit = {},
    val overlay: @Composable BoxScope.() -> Unit = {},
    val isVeiled: Boolean = false,
)

@Stable
class ChromeController {
    val pages = mutableStateMapOf<Any, ChromePage>()
    var current by mutableStateOf<Any?>(null)
    var isSettingsOpen by mutableStateOf(false)
    var barBounds by mutableStateOf(Rect.Zero)
    var gearBounds by mutableStateOf(Rect.Zero)
    var leadBounds by mutableStateOf(Rect.Zero)
    var isBarLent by mutableStateOf(false)
    var barFace by mutableFloatStateOf(1f)
    var titleBounds by mutableStateOf(Rect.Zero)
    var isTitleLent by mutableStateOf(false)
    var titleFace by mutableFloatStateOf(1f)

    val page: ChromePage? get() = current?.let { pages[it] }
}

val LocalChrome = staticCompositionLocalOf<ChromeController?> { null }

val LocalWashAlpha = compositionLocalOf { { 1f } }

@Composable
fun PublishChrome(owner: Any, page: ChromePage) {
    val chrome = LocalChrome.current ?: return
    SideEffect { chrome.pages[owner] = page }
    DisposableEffect(chrome, owner) { onDispose { chrome.pages.remove(owner) } }
}

@Composable
fun ChromeHost(chrome: ChromeController, modifier: Modifier = Modifier) {
    val live = chrome.page
    var kept by remember { mutableStateOf(live) }
    var keptOwner by remember { mutableStateOf(chrome.current) }
    if (live != null) {
        kept = live
        keptOwner = chrome.current
    }
    val page = kept ?: return
    val owner = keptOwner
    val veil by animateFloatAsState(if (page.isVeiled) 1f else 0f, tween(Motion.press), label = "chrome-veil")
    val veiled = Modifier.graphicsLayer {
        val radius = veil * VEIL_BLUR.toPx()
        renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Decal) else null
    }
    Box(modifier.fillMaxSize()) {
        TopRow(page, chrome, Modifier.align(Alignment.TopCenter).then(veiled))
        Column(
            Modifier.align(Alignment.BottomCenter).then(veiled).navigationBarsPadding().imePadding().padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            UpperPill(page, owner)
            Row(verticalAlignment = Alignment.CenterVertically) {
                LeadCircle(page, owner, chrome)
                MainBar(page, owner, chrome)
            }
        }
        TrailCircle(page, owner, Modifier.align(Alignment.BottomEnd).then(veiled).navigationBarsPadding().imePadding().padding(end = 16.dp, bottom = 16.dp))
        Box(Modifier.fillMaxSize()) { key(owner) { page.overlay(this) } }
    }
}

@Composable
private fun TopRow(page: ChromePage, chrome: ChromeController, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).height(TOP_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MakeRoomButton(page.onBack) { Glyph("back", LocalAccent.current, size = TOP_GLYPH) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            TitleChip(
                page.title,
                page.caption,
                page.onTitle,
                Modifier
                    .onGloballyPositioned { chrome.titleBounds = it.boundsInRoot() }
                    .graphicsLayer { alpha = if (chrome.isTitleLent) chrome.titleFace else 1f },
            )
        }
        TopActionButton(page.modeAction)
        TopActionButton(page.action)
        Box(Modifier.padding(start = 8.dp).onGloballyPositioned { chrome.gearBounds = it.boundsInRoot() }) {
            TopButton(onClick = { chrome.isSettingsOpen = !chrome.isSettingsOpen }) { SpinningGear(chrome.isSettingsOpen) }
        }
    }
}

@Composable
private fun TitleChip(title: String, caption: String, onTitle: (() -> Unit)?, modifier: Modifier) {
    val accent = LocalAccent.current
    Box(
        modifier
            .then(if (onTitle != null) Modifier.pressable(onClick = onTitle) else Modifier)
            .clip(Shapes.capsule)
            .background(accent)
            .animateContentSize(tween(Motion.state * 2, easing = Motion.powerThreeInOut))
            .height(TOP_HEIGHT)
            .widthIn(max = TITLE_MAXIMUM_WIDTH)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(verticalArrangement = Arrangement.Center) {
            SymbolText(caption.uppercase(), style = Type.microLabel.copy(color = Palette.sunkenDeep.copy(alpha = CAPTION_ALPHA), fontSize = Type.microLabel.fontSize * CAPTION_SCALE, letterSpacing = Type.microLabel.letterSpacing * CAPTION_SCALE))
            LabelReveal(title, Type.title.copy(fontSize = Type.title.fontSize * TITLE_SCALE, color = Palette.sunkenDeep))
        }
    }
}

@Composable
private fun MakeRoomButton(onClick: (() -> Unit)?, icon: @Composable () -> Unit) {
    var lastClick by remember { mutableStateOf(onClick) }
    if (onClick != null) lastClick = onClick
    val isShown = onClick != null
    val room = remember { Animatable(if (isShown) 1f else 0f) }
    val pop = remember { Animatable(if (isShown) 1f else 0f) }
    LaunchedEffect(isShown) {
        if (isShown) {
            launch { room.animateTo(1f, tween(Motion.state, easing = Motion.powerThreeInOut)) }
            pop.animateTo(1f, tween(Motion.state, easing = Motion.backOut))
        } else {
            launch { room.animateTo(0f, tween(Motion.state, easing = Motion.powerThreeInOut)) }
            pop.animateTo(0f, tween(Motion.state, easing = Motion.backIn))
        }
    }
    if (room.value == 0f && pop.value == 0f && !isShown) return
    Layout(
        content = {
            Box(Modifier.padding(end = 8.dp).graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                alpha = pop.value.coerceIn(0f, 1f)
            }) { TopButton(onClick = { lastClick?.invoke() }, content = icon) }
        },
    ) { measurables, constraints ->
        val button = measurables.first().measure(constraints.copy(minWidth = 0))
        layout((button.width * room.value).roundToInt(), button.height) { button.place(0, 0) }
    }
}

@Composable
private fun TopActionButton(action: TopAction?) {
    var shown by remember { mutableStateOf(action) }
    if (action != null) shown = action
    AnimatedVisibility(action != null, enter = TopEnter, exit = TopExit) {
        Box(Modifier.padding(start = 8.dp)) {
            AnimatedContent(
                targetState = shown,
                contentKey = { it?.glyph },
                transitionSpec = { PopIn.togetherWith(PopOut).using(SizeTransform(clip = false)) },
                contentAlignment = Alignment.Center,
                label = "top-action",
            ) { look ->
                val current = look ?: return@AnimatedContent
                TopButton(onClick = { shown?.onClick?.invoke() }) { Glyph(current.glyph, current.tint ?: LocalAccent.current, size = TOP_GLYPH) }
            }
        }
    }
}

@Composable
private fun SpinningGear(isOpen: Boolean) {
    val turn = remember { Animatable(0f) }
    val swap = remember { Animatable(0f) }
    LaunchedEffect(isOpen) {
        if (isOpen) {
            launch { turn.animateTo(GEAR_TURN, tween(Motion.state * 2, easing = Motion.backOut)) }
            swap.animateTo(1f, tween(Motion.state, easing = Motion.powerTwoOut))
        } else {
            launch { turn.animateTo(0f, tween(Motion.state, easing = Motion.powerTwoOut)) }
            swap.animateTo(0f, tween(Motion.press * 2, easing = Motion.powerTwoIn))
        }
    }
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer {
            rotationZ = turn.value
            val scale = 1f - swap.value
            scaleX = scale
            scaleY = scale
            alpha = scale.coerceIn(0f, 1f)
        }) { Glyph("gear", Palette.textBright, size = TOP_GLYPH) }
        Box(Modifier.graphicsLayer {
            rotationZ = turn.value - GEAR_TURN
            scaleX = swap.value
            scaleY = swap.value
            alpha = swap.value.coerceIn(0f, 1f)
        }) { Glyph("close", Palette.textBright, size = TOP_GLYPH) }
    }
}

@Composable
private fun LeadCircle(page: ChromePage, owner: Any?, chrome: ChromeController) {
    val contents = remember { HashMap<Any, @Composable () -> Unit>() }
    val owners = remember { HashMap<Any, Any?>() }
    page.leadKey?.let {
        contents[it] = page.lead
        owners[it] = owner
    }
    var lastKey by remember { mutableStateOf(page.leadKey) }
    if (page.leadKey != null) lastKey = page.leadKey
    OptionalButton(page.leadKey != null) {
        Box(Modifier.padding(end = 10.dp).onGloballyPositioned { chrome.leadBounds = it.boundsInRoot() }.glass(Shapes.capsule).size(LEAD_SIZE), contentAlignment = Alignment.Center) {
            lastKey?.let { shown -> key(owners[shown]) { contents[shown]?.invoke() } }
        }
    }
}

@Composable
private fun UpperPill(page: ChromePage, owner: Any?) {
    val contents = remember { HashMap<Any, @Composable () -> Unit>() }
    val owners = remember { HashMap<Any, Any?>() }
    page.upperKey?.let {
        contents[it] = page.upper
        owners[it] = owner
    }
    var lastKey by remember { mutableStateOf(page.upperKey) }
    if (page.upperKey != null) lastKey = page.upperKey
    val fill by animateColorAsState(page.upperFill, tween(Motion.state * 2, easing = Motion.powerThreeInOut), label = "upper-fill")
    val popsItems = page.upperPopsItems
    if (!popsItems) {
        AnimatedVisibility(page.upperKey != null, enter = TopEnter, exit = TopExit) {
            Box(Modifier.glass(Shapes.capsule).drawBehind { drawRect(fill) }, contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = lastKey,
                    transitionSpec = { PopIn.togetherWith(PopOut).using(SizeTransform(clip = false) { _, _ -> tween(Motion.state * 2, easing = Motion.powerThreeInOut) }) },
                    contentAlignment = Alignment.Center,
                    label = "upper-pill",
                ) { shown -> if (shown != null) key(owners[shown]) { contents[shown]?.invoke() } }
            }
        }
        return
    }
    AnimatedVisibility(page.upperKey != null, enter = EnterTransition.None, exit = ExitTransition.None) {
        val presence = this
        val scale by transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.Visible) tween(CIRCLE_POP_IN, easing = Motion.backOut)
                else tween(CIRCLE_POP_OUT, delayMillis = ITEMS_OUT + SPREAD_OUT - SPREAD_OVERLAP, easing = Motion.backIn)
            },
            label = "upper-circle",
        ) { if (it == EnterExitState.Visible) 1f else 0f }
        val spread by transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.Visible) tween(SPREAD_IN, delayMillis = CIRCLE_POP_IN - SPREAD_OVERLAP, easing = Motion.backOut)
                else tween(SPREAD_OUT, delayMillis = ITEMS_OUT - SPREAD_OVERLAP, easing = Motion.backIn)
            },
            label = "upper-spread",
        ) { if (it == EnterExitState.Visible) 1f else 0f }
        Box(
            Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .glass(Shapes.capsule)
                .drawBehind { drawRect(fill) }
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val width = (placeable.height + (placeable.width - placeable.height) * spread).toInt().coerceAtLeast(placeable.height)
                    layout(width, placeable.height) { placeable.place((width - placeable.width) / 2, 0) }
                },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = lastKey,
                transitionSpec = {
                    EnterTransition.None.togetherWith(ExitTransition.None)
                        .using(SizeTransform(clip = false) { _, _ -> tween(Motion.state * 2, easing = Motion.powerThreeInOut) })
                },
                contentAlignment = Alignment.Center,
                label = "upper-pill",
            ) { shown ->
                val pop = with(presence) { Modifier.animateEnterExit(enter = UpperItemIn, exit = UpperItemOut) }.animateEnterExit(enter = PopIn, exit = PopOut)
                CompositionLocalProvider(LocalButtonPop provides pop) {
                    if (shown != null) key(owners[shown]) { contents[shown]?.invoke() }
                }
            }
        }
    }
}

@Composable
private fun TrailCircle(page: ChromePage, owner: Any?, modifier: Modifier) {
    val contents = remember { HashMap<Any, @Composable () -> Unit>() }
    val owners = remember { HashMap<Any, Any?>() }
    page.trailKey?.let {
        contents[it] = page.trail
        owners[it] = owner
    }
    var lastKey by remember { mutableStateOf(page.trailKey) }
    if (page.trailKey != null) lastKey = page.trailKey
    AnimatedVisibility(page.trailKey != null, modifier = modifier, enter = TopEnter, exit = TopExit) {
        Box(Modifier.glass(Shapes.capsule).size(LEAD_SIZE), contentAlignment = Alignment.Center) {
            lastKey?.let { shown -> key(owners[shown]) { contents[shown]?.invoke() } }
        }
    }
}

@Composable
private fun MainBar(page: ChromePage, owner: Any?, chrome: ChromeController) {
    val contents = remember { HashMap<Any, @Composable RowScope.() -> Unit>() }
    val owners = remember { HashMap<Any, Any?>() }
    page.barKey?.let {
        contents[it] = page.bar
        owners[it] = owner
    }
    var lastKey by remember { mutableStateOf(page.barKey) }
    if (page.barKey != null) lastKey = page.barKey
    AnimatedVisibility(page.barKey != null, enter = TopEnter, exit = TopExit) {
        Box(
            Modifier
                .onGloballyPositioned { chrome.barBounds = it.boundsInRoot() }
                .graphicsLayer { alpha = if (chrome.isBarLent) 0f else 1f }
                .glass(Shapes.capsule),
        ) {
            AnimatedContent(
                targetState = lastKey,
                modifier = Modifier.graphicsLayer { alpha = chrome.barFace },
                transitionSpec = {
                    EnterTransition.None.togetherWith(ExitTransition.None)
                        .using(SizeTransform(clip = false) { _, _ -> tween(Motion.state * 2, easing = Motion.powerThreeInOut) })
                },
                contentAlignment = Alignment.Center,
                label = "main-bar",
            ) { shown ->
                val pop = Modifier.animateEnterExit(enter = PopIn, exit = PopOut)
                val wash = transition.animateFloat(
                    transitionSpec = { if (targetState == EnterExitState.Visible) tween(Motion.state, Motion.state) else tween(Motion.state) },
                    label = "bar-wash",
                ) { if (it == EnterExitState.Visible) 1f else 0f }
                CompositionLocalProvider(LocalButtonPop provides pop, LocalWashAlpha provides { wash.value }) {
                    Row(Modifier.padding(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (shown != null) key(owners[shown]) { contents[shown]?.invoke(this) }
                    }
                }
            }
        }
    }
}

private val TOP_HEIGHT = 44.dp
private val VEIL_BLUR = 8.dp
private val TOP_GLYPH = 20.dp
private val TITLE_MAXIMUM_WIDTH = 230.dp
private const val TITLE_SCALE = 0.68f
private const val CAPTION_ALPHA = 0.62f
private const val CAPTION_SCALE = 0.8f
private const val GEAR_TURN = 180f
private val LEAD_SIZE = 58.dp

private const val CIRCLE_POP_IN = 140
private const val CIRCLE_POP_OUT = 150
private const val SPREAD_IN = 240
private const val SPREAD_OUT = 220
private const val SPREAD_OVERLAP = 50
private const val ITEMS_OUT = 150
internal const val ITEMS_IN_DELAY = CIRCLE_POP_IN + SPREAD_IN / 2 - SPREAD_OVERLAP
internal const val ITEMS_IN = 200
internal const val ITEMS_OUT_DURATION = ITEMS_OUT
