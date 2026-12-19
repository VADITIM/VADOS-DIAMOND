package com.vaditim.notes.graph

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FloatExponentialDecaySpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.GraphLabels
import com.vaditim.notes.design.Haptics
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.Preferences
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.pressable
import com.vaditim.notes.ui.ActionRow
import com.vaditim.notes.ui.BarButton
import com.vaditim.notes.ui.ChoiceRow
import com.vaditim.notes.ui.ChromePage
import com.vaditim.notes.ui.PublishChrome
import com.vaditim.notes.ui.SettingsSection
import com.vaditim.notes.ui.StepperRow
import com.vaditim.notes.ui.ToggleRow
import com.vaditim.notes.vault.GraphNode
import com.vaditim.notes.vault.LinkGraph
import com.vaditim.notes.vault.NoteKind
import com.vaditim.notes.vault.Vault
import com.vaditim.notes.vault.VaultPath
import com.vaditim.notes.vault.linkGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

private class GraphView(val graph: LinkGraph, val shown: IntArray, val simulation: GraphSimulation, val keys: List<String>, val links: List<Pair<Int, Int>>) {
    val indexOf: Map<String, Int> = keys.withIndex().associate { it.value to it.index }
    val adjacent: Array<IntArray> = Array(shown.size) { IntArray(0) }.also { lists ->
        val gathered = Array(shown.size) { mutableListOf<Int>() }
        links.forEach { (from, to) ->
            gathered[from] += to
            gathered[to] += from
        }
        gathered.forEachIndexed { index, list -> lists[index] = list.toIntArray() }
    }
    val rank: FloatArray = FloatArray(shown.size).also { ranks ->
        val order = shown.indices.sortedBy { hypot(simulation.x[it], simulation.y[it]) }
        order.forEachIndexed { place, index -> ranks[index] = if (shown.size > 1) place.toFloat() / (shown.size - 1) else 0f }
    }

    fun node(index: Int): GraphNode = graph.nodes[shown[index]]
}

@Stable
private class Camera {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var zoom by mutableFloatStateOf(1f)
}

private fun keyOf(node: GraphNode): String = node.path?.value ?: UNRESOLVED_PREFIX + node.name.lowercase()

private fun build(graph: LinkGraph, showsOrphans: Boolean, showsUnresolved: Boolean, previous: GraphView?, distance: Float, repel: Float): GraphView {
    val candidates = graph.nodes.indices.filter { showsUnresolved || !graph.nodes[it].isUnresolved }.toSet()
    val candidateEdges = graph.edges.filter { it.from in candidates && it.to in candidates }
    val linked = HashSet<Int>()
    candidateEdges.forEach {
        linked += it.from
        linked += it.to
    }
    val shown = candidates.filter { showsOrphans || it in linked }.sorted().toIntArray()
    val placeOf = HashMap<Int, Int>()
    shown.forEachIndexed { place, index -> placeOf[index] = place }
    val links = candidateEdges.mapNotNull { edge -> placeOf[edge.from]?.let { from -> placeOf[edge.to]?.let { to -> from to to } } }
    val keys = shown.map { keyOf(graph.nodes[it]) }
    val seeds = HashMap<Int, Pair<Float, Float>>()
    if (previous != null) {
        keys.forEachIndexed { place, key ->
            previous.indexOf[key]?.let { old -> seeds[place] = previous.simulation.x[old] to previous.simulation.y[old] }
        }
    }
    val simulation = GraphSimulation(shown.size, links, seeds)
    simulation.linkDistance = distance
    simulation.repel = repel
    if (seeds.isEmpty()) repeat(PRESETTLE_TICKS) { simulation.tick() }
    return GraphView(graph, shown, simulation, keys, links)
}

@Composable
fun GraphScreen(
    vault: Vault,
    scope: VaultPath,
    focus: VaultPath?,
    owner: Any,
    onBack: () -> Unit,
    onOpen: (VaultPath, NoteKind) -> Unit,
    onCreated: () -> Unit,
) {
    val context = LocalContext.current
    val accent = LocalAccent.current
    val coroutines = rememberCoroutineScope()
    val measurer = rememberTextMeasurer(cacheSize = TEXT_CACHE)
    val showsOrphans by Preferences.showsOrphans
    val showsUnresolved by Preferences.showsUnresolved
    val labels by Preferences.graphLabels
    val distance by Preferences.linkDistance
    val repel by Preferences.repelStrength

    var generation by remember { mutableIntStateOf(0) }
    var graph by remember { mutableStateOf<LinkGraph?>(null) }
    var view by remember { mutableStateOf<GraphView?>(null) }
    var selected by remember { mutableStateOf(focus?.value) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var frame by remember { mutableLongStateOf(0L) }
    var heat by remember { mutableIntStateOf(0) }
    val camera = remember { Camera() }
    val appear = remember { Animatable(0f) }
    var cameraJob by remember { mutableStateOf<Job?>(null) }
    val highlight by animateFloatAsState(if (selected != null) 1f else 0f, tween(Motion.state, easing = Motion.powerTwoOut), label = "graph-highlight")
    val labelLayouts = remember(view) { HashMap<Int, TextLayoutResult>() }
    var lastSelected by remember { mutableStateOf(selected) }
    if (selected != null) lastSelected = selected

    LaunchedEffect(scope, generation) {
        graph = withContext(Dispatchers.IO) { vault.linkGraph(scope) }
    }

    LaunchedEffect(graph, showsOrphans, showsUnresolved) {
        val loaded = graph ?: return@LaunchedEffect
        val previous = view
        val built = withContext(Dispatchers.Default) { build(loaded, showsOrphans, showsUnresolved, previous, distance, repel) }
        view = built
        heat++
        if (previous == null) {
            fitCamera(built, camera, viewport, context.resources.displayMetrics.density, focusIndex = selected?.let { built.indexOf[it] })
            appear.snapTo(0f)
            appear.animateTo(1f, tween(ENTRANCE_MILLISECONDS, easing = LinearEasing))
        }
    }

    LaunchedEffect(distance, repel) {
        val current = view ?: return@LaunchedEffect
        if (current.simulation.linkDistance == distance && current.simulation.repel == repel) return@LaunchedEffect
        current.simulation.linkDistance = distance
        current.simulation.repel = repel
        current.simulation.reheat()
        heat++
    }

    LaunchedEffect(view, heat) {
        val simulation = view?.simulation ?: return@LaunchedEffect
        while (!simulation.isSettled) {
            withFrameNanos { }
            simulation.tick()
            frame++
        }
    }

    BackHandler(enabled = selected != null) { selected = null }

    fun moveCamera(toX: Float, toY: Float, toZoom: Float) {
        cameraJob?.cancel()
        val fromX = camera.x
        val fromY = camera.y
        val fromZoom = camera.zoom
        cameraJob = coroutines.launch {
            animate(0f, 1f, animationSpec = tween(Motion.state * 2, easing = Motion.powerThreeInOut)) { progress, _ ->
                camera.x = fromX + (toX - fromX) * progress
                camera.y = fromY + (toY - fromY) * progress
                camera.zoom = fromZoom + (toZoom - fromZoom) * progress
            }
        }
    }

    val fit = {
        view?.let { current ->
            val target = fitTarget(current, viewport, density = context.resources.displayMetrics.density, focusIndex = null)
            moveCamera(target.first, target.second, target.third)
        }
        Unit
    }
    val shake = {
        view?.simulation?.let { simulation ->
            simulation.reheat(GraphSimulation.SHAKE)
            heat++
            Haptics.tick(context)
        }
        Unit
    }

    val current = view
    val selectedIndex = selected?.let { current?.indexOf?.get(it) }
    val selectedNode = selectedIndex?.let { current?.node(it) }
    val openSelected: () -> Unit = {
        val node = selectedNode
        if (node != null) {
            val path = node.path
            val kind = node.kind
            if (path != null && kind != null) {
                onOpen(path, kind)
            } else {
                val created = runCatching { vault.createTextNote(scope, node.name) }.getOrNull()
                if (created != null) {
                    Haptics.confirm(context)
                    selected = created.value
                    onCreated()
                    generation++
                }
            }
        }
    }

    PublishChrome(
        owner,
        ChromePage(
            title = "Graph",
            caption = if (scope.isRoot) "Cloud" else scope.fileName,
            onBack = onBack,
            settingsTitle = "Graph",
            settings = {
                SettingsSection("Graph") {
                    ToggleRow("Show orphans", showsOrphans, Preferences::setShowsOrphans)
                    ToggleRow("Show unresolved links", showsUnresolved, Preferences::setShowsUnresolved)
                    ChoiceRow("Labels", GraphLabels.entries, labels, { it.name.lowercase().replaceFirstChar(Char::uppercase) }, Preferences::setGraphLabels)
                    StepperRow("Link distance", distance.roundToInt().toString(), onLess = { Preferences.setLinkDistance(distance - DISTANCE_STEP) }, onMore = { Preferences.setLinkDistance(distance + DISTANCE_STEP) })
                    StepperRow("Repel", repel.roundToInt().toString(), onLess = { Preferences.setRepelStrength(repel - REPEL_STEP) }, onMore = { Preferences.setRepelStrength(repel + REPEL_STEP) })
                    ActionRow("bolt", "Shake the layout", Palette.importing, onClick = shake)
                }
            },
            barKey = GRAPH_BAR,
            bar = {
                BarButton("view_all", Palette.textBright, onClick = fit)
                BarButton("bolt", Palette.importing, onClick = shake)
                BarButton(
                    "text",
                    when (labels) {
                        GraphLabels.ALWAYS -> accent
                        GraphLabels.AUTO -> Palette.textBright
                        GraphLabels.NEVER -> Palette.textFaint
                    },
                    onClick = { Preferences.setGraphLabels(GraphLabels.entries[(labels.ordinal + 1) % GraphLabels.entries.size]) },
                )
            },
            upperKey = selectedNode?.let { selected },
            upper = { selectedNode?.let { node -> NodePill(node, current?.adjacent?.get(selectedIndex)?.size ?: 0, openSelected) } },
        ),
    )

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged {
                    val isFirst = viewport == IntSize.Zero
                    viewport = it
                    if (isFirst) view?.let { built -> fitCamera(built, camera, it, context.resources.displayMetrics.density, selected?.let { key -> built.indexOf[key] }) }
                }
                .pointerInput(current) {
                    val graphView = current ?: return@pointerInput
                    val simulation = graphView.simulation
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        cameraJob?.cancel()
                        val scale = camera.zoom * density
                        val hit = hitTest(graphView, camera, size, density, down.position)
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var travelled = 0f
                        var isDragging = false
                        var isPinching = false
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed >= 2) {
                                if (!isPinching && isDragging && hit >= 0) {
                                    simulation.pinned = -1
                                    simulation.alphaTarget = 0f
                                }
                                isPinching = true
                                val zoomChange = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid()
                                val centreX = size.width / 2f
                                val centreY = size.height / 2f
                                val before = camera.zoom * density
                                val worldX = (centroid.x - centreX) / before + camera.x
                                val worldY = (centroid.y - centreY) / before + camera.y
                                camera.zoom = (camera.zoom * zoomChange).coerceIn(MINIMUM_ZOOM, MAXIMUM_ZOOM)
                                val after = camera.zoom * density
                                camera.x = worldX - (centroid.x - centreX) / after - pan.x / after
                                camera.y = worldY - (centroid.y - centreY) / after - pan.y / after
                                event.changes.forEach { it.consume() }
                            } else if (pressed == 1 && !isPinching) {
                                val change = event.changes.first { it.pressed }
                                val delta = change.positionChange()
                                travelled += abs(delta.x) + abs(delta.y)
                                tracker.addPosition(change.uptimeMillis, change.position)
                                if (!isDragging && travelled > viewConfiguration.touchSlop) {
                                    isDragging = true
                                    if (hit >= 0) {
                                        simulation.pinned = hit
                                        simulation.alphaTarget = GraphSimulation.DRAG_HEAT
                                        simulation.reheat(GraphSimulation.DRAG_HEAT)
                                        heat++
                                    }
                                }
                                if (isDragging) {
                                    if (hit >= 0) {
                                        val live = camera.zoom * density
                                        simulation.place(hit, (change.position.x - size.width / 2f) / live + camera.x, (change.position.y - size.height / 2f) / live + camera.y)
                                        frame++
                                    } else {
                                        val live = camera.zoom * density
                                        camera.x -= delta.x / live
                                        camera.y -= delta.y / live
                                    }
                                    change.consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        when {
                            isDragging && hit >= 0 -> {
                                simulation.pinned = -1
                                simulation.alphaTarget = 0f
                            }
                            !isDragging && !isPinching -> {
                                if (hit < 0) {
                                    selected = null
                                } else if (graphView.keys[hit] == selected) {
                                    openSelected()
                                } else {
                                    selected = graphView.keys[hit]
                                    Haptics.tick(context)
                                }
                            }
                            isDragging && !isPinching -> {
                                val velocity = tracker.calculateVelocity()
                                val speed = hypot(velocity.x, velocity.y)
                                if (speed > FLING_MINIMUM) {
                                    val directionX = velocity.x / speed
                                    val directionY = velocity.y / speed
                                    cameraJob = coroutines.launch {
                                        var last = 0f
                                        animateDecay(0f, speed, FloatExponentialDecaySpec(FLING_FRICTION)) { value, _ ->
                                            val step = value - last
                                            last = value
                                            camera.x -= directionX * step / scale
                                            camera.y -= directionY * step / scale
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            frame
            val graphView = current ?: return@Canvas
            val simulation = graphView.simulation
            val scale = camera.zoom * density
            val centreX = size.width / 2f
            val centreY = size.height / 2f
            val reveal = appear.value
            val focusIndex = lastSelected?.let { graphView.indexOf[it] } ?: -1
            val lit = if (focusIndex >= 0) graphView.adjacent[focusIndex] else IntArray(0)
            fun screenX(index: Int) = (simulation.x[index] - camera.x) * scale + centreX
            fun screenY(index: Int) = (simulation.y[index] - camera.y) * scale + centreY
            fun appearOf(index: Int): Float {
                val local = (reveal * (1f + ENTRANCE_SPREAD) - graphView.rank[index] * ENTRANCE_SPREAD).coerceIn(0f, 1f)
                return Motion.backOut.transform(local)
            }
            fun dimOf(index: Int): Float = if (focusIndex < 0 || index == focusIndex || index in lit) 1f else 1f - DIM * highlight

            val edgeWidth = (EDGE_WIDTH.toPx() * sqrt(camera.zoom)).coerceIn(EDGE_MINIMUM.toPx(), EDGE_MAXIMUM.toPx())
            graphView.links.forEach { (from, to) ->
                val shown = minOf(appearOf(from), appearOf(to)).coerceIn(0f, 1f)
                if (shown <= 0f) return@forEach
                val isLit = focusIndex >= 0 && (from == focusIndex || to == focusIndex)
                val color = if (isLit) lerp(EDGE, accent.copy(alpha = LIT_EDGE_ALPHA), highlight) else EDGE.copy(alpha = EDGE.alpha * (1f - DIM * highlight))
                drawLine(color, Offset(screenX(from), screenY(from)), Offset(screenX(to), screenY(to)), strokeWidth = if (isLit) edgeWidth * (1f + highlight * 0.6f) else edgeWidth, cap = StrokeCap.Round, alpha = shown)
            }

            val labelBase = when (labels) {
                GraphLabels.ALWAYS -> 1f
                GraphLabels.NEVER -> 0f
                GraphLabels.AUTO -> ((camera.zoom - LABEL_FADE_START) / (LABEL_FADE_END - LABEL_FADE_START)).coerceIn(0f, 1f)
            }
            for (index in 0 until simulation.count) {
                val grow = appearOf(index)
                if (grow <= 0f) continue
                val node = graphView.node(index)
                val x = screenX(index)
                val y = screenY(index)
                val radius = ((NODE_BASE + NODE_PER_LINK * sqrt(simulation.degree(index).toFloat())) * scale).coerceAtLeast(NODE_MINIMUM.toPx()) * grow
                if (x < -radius * 4 || y < -radius * 4 || x > size.width + radius * 4 || y > size.height + radius * 4) continue
                val dim = dimOf(index)
                val isFocus = index == focusIndex
                val tint = when {
                    isFocus -> lerp(if (node.kind == NoteKind.CANVAS) Palette.markerTint else TEXT_NODE, accent, highlight)
                    node.isUnresolved -> Palette.textFaint
                    node.kind == NoteKind.CANVAS -> Palette.markerTint
                    else -> TEXT_NODE
                }
                if (isFocus) drawCircle(accent.copy(alpha = HALO_ALPHA * highlight), radius * HALO_SCALE, Offset(x, y))
                if (node.isUnresolved) {
                    drawCircle(Palette.ground, radius, Offset(x, y), alpha = dim)
                    drawCircle(tint, radius, Offset(x, y), alpha = dim, style = Stroke(width = RING_WIDTH.toPx()))
                } else {
                    drawCircle(tint, radius, Offset(x, y), alpha = dim)
                }
                val isNear = focusIndex >= 0 && (isFocus || index in lit)
                val labelAlpha = maxOf(labelBase * dim, if (isNear) highlight else 0f) * grow.coerceIn(0f, 1f)
                if (labelAlpha > LABEL_CUTOFF) {
                    val layout = labelLayouts.getOrPut(index) {
                        measurer.measure(node.name, LABEL_STYLE, maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = androidx.compose.ui.unit.Constraints(maxWidth = LABEL_WIDTH.roundToPx()))
                    }
                    drawText(
                        layout,
                        color = if (isFocus && highlight > 0.5f) Palette.textBright else if (node.isUnresolved) Palette.textLabel else Palette.textBody,
                        topLeft = Offset(x - layout.size.width / 2f, y + radius + LABEL_GAP.toPx()),
                        alpha = labelAlpha,
                    )
                }
            }
        }

        val stats = current?.let { "${it.shown.size} notes · ${it.links.size} links" }
        if (stats != null) {
            BasicText(
                stats.uppercase(),
                style = Type.microLabel,
                modifier = Modifier.padding(start = 24.dp, top = top + STATS_TOP).graphicsLayer { alpha = appear.value },
            )
        }
        if (current != null && current.shown.isEmpty()) {
            BasicText("NO NOTES TO CONNECT YET", style = Type.microLabel, modifier = Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun NodePill(node: GraphNode, links: Int, onOpen: () -> Unit) {
    val accent = LocalAccent.current
    val glyph = when {
        node.isUnresolved -> "note_add"
        node.kind == NoteKind.CANVAS -> "pen"
        else -> "note"
    }
    val tint = when {
        node.isUnresolved -> Palette.textLabel
        node.kind == NoteKind.CANVAS -> Palette.markerTint
        else -> Palette.textBright
    }
    Row(
        Modifier.height(PILL_HEIGHT).padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Glyph(glyph, tint, size = 20.dp)
        Column(Modifier.widthIn(max = PILL_TEXT_WIDTH)) {
            BasicText(node.name, style = Type.row.copy(color = Palette.textBright), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(
                if (node.isUnresolved) "NOT CREATED YET" else if (links == 1) "1 LINK" else "$links LINKS",
                style = Type.microLabel,
                maxLines = 1,
            )
        }
        Box(
            Modifier.pressable(onClick = onOpen).clip(Shapes.capsule).background(accent).padding(horizontal = 16.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(if (node.isUnresolved) "CREATE" else "OPEN", style = Type.action.copy(color = Palette.sunkenDeep))
        }
    }
}

private fun hitTest(view: GraphView, camera: Camera, size: IntSize, density: Float, at: Offset): Int {
    val simulation = view.simulation
    val scale = camera.zoom * density
    var best = -1
    var bestDistance = Float.MAX_VALUE
    for (index in 0 until simulation.count) {
        val x = (simulation.x[index] - camera.x) * scale + size.width / 2f
        val y = (simulation.y[index] - camera.y) * scale + size.height / 2f
        val radius = (NODE_BASE + NODE_PER_LINK * sqrt(simulation.degree(index).toFloat())) * scale
        val reach = maxOf(radius + TOUCH_EXTRA * density, TOUCH_MINIMUM * density)
        val distance = hypot(at.x - x, at.y - y)
        if (distance < reach && distance < bestDistance) {
            best = index
            bestDistance = distance
        }
    }
    return best
}

private fun fitTarget(view: GraphView, viewport: IntSize, density: Float, focusIndex: Int?): Triple<Float, Float, Float> {
    val simulation = view.simulation
    if (focusIndex != null) return Triple(simulation.x[focusIndex], simulation.y[focusIndex], FOCUS_ZOOM)
    val bounds = simulation.bounds()
    val width = (bounds[2] - bounds[0]).coerceAtLeast(1f)
    val height = (bounds[3] - bounds[1]).coerceAtLeast(1f)
    val roomWidth = (viewport.width / density - FIT_SIDE_MARGIN * 2).coerceAtLeast(1f)
    val roomHeight = (viewport.height / density - FIT_TOP_MARGIN - FIT_BOTTOM_MARGIN).coerceAtLeast(1f)
    val zoom = minOf(roomWidth / width, roomHeight / height).coerceIn(MINIMUM_ZOOM, FIT_MAXIMUM_ZOOM)
    val centreShift = (FIT_BOTTOM_MARGIN - FIT_TOP_MARGIN) / 2f / zoom
    return Triple((bounds[0] + bounds[2]) / 2f, (bounds[1] + bounds[3]) / 2f + centreShift, zoom)
}

private fun fitCamera(view: GraphView, camera: Camera, viewport: IntSize, density: Float, focusIndex: Int?) {
    if (viewport == IntSize.Zero) return
    val target = fitTarget(view, viewport, density, focusIndex)
    camera.x = target.first
    camera.y = target.second
    camera.zoom = target.third
}

private const val UNRESOLVED_PREFIX = "unresolved:"
private const val GRAPH_BAR = "graph-tools"
private const val PRESETTLE_TICKS = 150
private const val ENTRANCE_MILLISECONDS = 900
private const val ENTRANCE_SPREAD = 1.2f
private const val TEXT_CACHE = 64
private const val MINIMUM_ZOOM = 0.15f
private const val MAXIMUM_ZOOM = 4f
private const val FIT_MAXIMUM_ZOOM = 1.6f
private const val FOCUS_ZOOM = 1.2f
private const val FIT_SIDE_MARGIN = 40f
private const val FIT_TOP_MARGIN = 150f
private const val FIT_BOTTOM_MARGIN = 140f
private const val FLING_MINIMUM = 300f
private const val FLING_FRICTION = 1.6f
private const val NODE_BASE = 4.5f
private const val NODE_PER_LINK = 2.2f
private const val TOUCH_EXTRA = 10f
private const val TOUCH_MINIMUM = 22f
private const val DIM = 0.78f
private const val HALO_ALPHA = 0.22f
private const val HALO_SCALE = 2.4f
private const val LIT_EDGE_ALPHA = 0.85f
private const val LABEL_FADE_START = 0.55f
private const val LABEL_FADE_END = 0.95f
private const val LABEL_CUTOFF = 0.02f
private const val DISTANCE_STEP = 10f
private const val REPEL_STEP = 40f
private val EDGE = Color(0xFF5A5A5A).copy(alpha = 0.75f)
private val TEXT_NODE = Color(0xFFCFCFCF)
private val EDGE_WIDTH = 1.1.dp
private val EDGE_MINIMUM = 0.6.dp
private val EDGE_MAXIMUM = 2.2.dp
private val NODE_MINIMUM = 2.5.dp
private val RING_WIDTH = 1.4.dp
private val LABEL_GAP = 4.dp
private val LABEL_WIDTH = 140.dp
private val STATS_TOP = 68.dp
private val PILL_HEIGHT = 56.dp
private val PILL_TEXT_WIDTH = 170.dp
private val LABEL_STYLE by lazy { Type.row.copy(fontSize = 12.sp) }
