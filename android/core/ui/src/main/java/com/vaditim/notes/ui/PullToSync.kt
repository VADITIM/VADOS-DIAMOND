package com.vaditim.notes.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import com.vaditim.notes.design.pressable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.Haptics
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.glass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Stable
class SyncState {
    private var isActive by mutableStateOf(false)
    var isQuiet by mutableStateOf(false)
        private set
    val isRunning: Boolean get() = isActive && !isQuiet
    var arrival by mutableStateOf<SyncArrival?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var finishedAt = 0L
        private set
    var start: () -> Unit = {}
    var cancel: () -> Unit = {}

    fun begin(isQuiet: Boolean): Boolean {
        if (isActive) {
            if (!isQuiet) this.isQuiet = false
            return false
        }
        message = null
        this.isQuiet = isQuiet
        isActive = true
        return true
    }

    fun finish(result: String?, paths: Set<String> = emptySet()) {
        finishedAt = SystemClock.uptimeMillis()
        message = result
        if (paths.isNotEmpty()) arrival = SyncArrival(paths)
        isActive = false
    }
}

class SyncArrival(val paths: Set<String>)

val LocalSync = staticCompositionLocalOf<SyncState?> { null }

@Composable
fun PullToSync(modifier: Modifier = Modifier, onPull: (() -> Unit)? = null, pullLabel: String = "Sync", pullGlyph: String = "sync", content: @Composable BoxScope.() -> Unit) {
    val sync = LocalSync.current
    val pulled by rememberUpdatedState(onPull)
    if (sync == null) {
        Box(modifier, content = content)
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val reach = with(density) { PULL_REACH.toPx() }
    val scope = rememberCoroutineScope()
    val pull = remember { Animatable(0f) }
    var isArmed by remember { mutableStateOf(false) }
    var isLetGo by remember { mutableStateOf(false) }
    val running by rememberUpdatedState(sync.isRunning)
    fun move(delta: Float) {
        isLetGo = false
        val next = (pull.value + delta * PULL_RESIST).coerceIn(0f, reach * PULL_STRETCH)
        scope.launch { pull.snapTo(next) }
        val isPast = next >= reach
        if (isPast != isArmed) {
            isArmed = isPast
            if (isPast) Haptics.tick(context)
        }
    }
    fun release() {
        val custom = pulled
        if (isArmed && custom != null) {
            Haptics.confirm(context)
            custom()
        } else if (isArmed && !running) {
            Haptics.confirm(context)
            sync.start()
        }
        isLetGo = true
        isArmed = false
        scope.launch { pull.animateTo(0f, spring(RETURN_DAMPING, RETURN_STIFFNESS)) }
    }
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull.value <= 0f || available.y >= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                val used = maxOf(available.y, -pull.value / PULL_RESIST)
                move(used)
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                move(available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull.value <= 0f) return Velocity.Zero
                release()
                return available
            }
        }
    }
    Box(modifier.nestedScroll(connection)) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = pull.value * CONTENT_FOLLOW }, content = content)
        SyncBadge(sync, { pull.value / reach }, isArmed, isLetGo, onPull == null, pullLabel, pullGlyph)
    }
}

@Composable
private fun BoxScope.SyncBadge(sync: SyncState, share: () -> Float, isArmed: Boolean, isLetGo: Boolean, isSync: Boolean, pullLabel: String, pullGlyph: String) {
    val accent = LocalAccent.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + BADGE_TOP
    val shown = remember { Animatable(0f) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sync.isRunning, sync.message, isSync) {
        if (!isSync) {
            shown.snapTo(0f)
            return@LaunchedEffect
        }
        if (sync.isRunning) {
            note = null
            shown.animateTo(1f, tween(Motion.state, easing = Motion.backOut))
            return@LaunchedEffect
        }
        val message = sync.message
        if (message != null && SystemClock.uptimeMillis() - sync.finishedAt < FRESH_MILLISECONDS) {
            note = message
            shown.animateTo(1f, tween(Motion.state, easing = Motion.backOut))
            delay(Motion.undo.toLong())
        }
        shown.animateTo(0f, tween(Motion.overlayLeave, easing = Motion.powerTwoIn))
        note = null
    }
    val spin by rememberInfiniteTransition(label = "sync-spin").animateFloat(0f, FULL_TURN, infiniteRepeatable(tween(SPIN_MILLISECONDS, easing = LinearEasing), RepeatMode.Restart), label = "sync-turn")
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .padding(top = top)
            .graphicsLayer {
                val pulled = share().coerceIn(0f, 1f)
                val present = maxOf(pulled, shown.value)
                alpha = present.coerceIn(0f, 1f)
                scaleX = present
                scaleY = present
                val above = share() * PULL_REACH.toPx() * CONTENT_FOLLOW - BADGE_HEIGHT.toPx() - BADGE_GAP.toPx()
                translationY = (if (shown.value > 0f) maxOf(above, 0f) else above) - (1f - present) * BADGE_RISE.toPx()
            }
            .clip(Shapes.capsule)
            .background(accent)
            .animateContentSize(spring(MUTATE_DAMPING, MUTATE_STIFFNESS))
            .height(BADGE_HEIGHT)
            .widthIn(min = BADGE_HEIGHT),
        contentAlignment = Alignment.CenterStart,
    ) {
        val isRunning = isSync && sync.isRunning
        val label = note ?: when {
            isRunning -> "Sync"
            isArmed -> pullLabel
            else -> null
        }
        var lastLabel by remember { mutableStateOf("") }
        if (label != null) lastLabel = label
        val labelled = remember { BooleanArray(1) }
        if (label != null) labelled[0] = true
        if (!isLetGo && label == null) labelled[0] = false
        val isLabelShown = label != null || (labelled[0] && isLetGo)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(BADGE_HEIGHT).graphicsLayer { rotationZ = if (isRunning) spin else if (isSync) share() * HALF_TURN else 0f }, contentAlignment = Alignment.Center) {
                Glyph(if (isSync) "sync" else pullGlyph, Palette.sunkenDeep, size = 18.dp)
            }
            AnimatedVisibility(
                isLabelShown,
                enter = fadeIn(tween(Motion.state, Motion.press, Motion.powerTwoOut)) + scaleIn(tween(Motion.state, Motion.press, Motion.backOut), initialScale = LABEL_POP),
                exit = fadeOut(tween(Motion.press)),
            ) {
                Row(Modifier.padding(end = if (isRunning) 5.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(lastLabel.uppercase(), style = Type.action.copy(color = Palette.sunkenDeep), maxLines = 1)
                    if (isRunning) {
                        Box(
                            Modifier
                                .padding(start = 10.dp)
                                .pressable(onClick = { sync.cancel() })
                                .size(CANCEL_SIZE)
                                .clip(Shapes.capsule)
                                .background(Palette.sunkenDeep.copy(alpha = CANCEL_WASH)),
                            contentAlignment = Alignment.Center,
                        ) { Glyph("close", Palette.sunkenDeep, size = 14.dp) }
                    }
                }
            }
        }
    }
}

private val PULL_REACH = 84.dp
private val CANCEL_SIZE = 30.dp
private val BADGE_TOP = 64.dp
private val BADGE_HEIGHT = 40.dp
private val BADGE_RISE = 24.dp
private val BADGE_GAP = 8.dp
private const val FRESH_MILLISECONDS = 1500L
private const val PULL_RESIST = 0.5f
private const val PULL_STRETCH = 1.5f
private const val CONTENT_FOLLOW = 0.5f
private const val RETURN_DAMPING = 0.8f
private const val RETURN_STIFFNESS = 500f
private const val FULL_TURN = 360f
private const val HALF_TURN = 180f
private const val SPIN_MILLISECONDS = 900
private const val MUTATE_DAMPING = 0.72f
private const val MUTATE_STIFFNESS = 520f
private const val LABEL_POP = 0.6f
private const val CANCEL_WASH = 0.16f
