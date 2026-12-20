package com.vaditim.notes.graph

import androidx.activity.compose.BackHandler
import android.provider.Settings
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.vaditim.notes.design.GraphStyle
import com.vaditim.notes.vault.Galaxy
import com.vaditim.notes.vault.GalaxyGrouping
import com.vaditim.notes.vault.GalaxyLayout
import com.vaditim.notes.vault.GalaxyMotion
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

private class GalaxyView(val view: GraphView, val layout: GalaxyLayout, val motion: GalaxyMotion) {
    val order: List<Int> = layout.clusters.indices.filter { layout.clusters[it].members.isNotEmpty() }.sortedByDescending { layout.clusters[it].weight }
}

private fun buildGalaxy(view: GraphView, grouping: GalaxyGrouping, scope: VaultPath, previous: GalaxyView?): GalaxyView {
    val nodes = view.shown.map { view.graph.nodes[it] }
    val (clusterOf, names) = Galaxy.groups(nodes, view.links, grouping, scope)
    val layout = Galaxy.layout(nodes, clusterOf, names)
    val seedX = FloatArray(nodes.size)
    val seedY = FloatArray(nodes.size)
    view.keys.forEachIndexed { index, key ->
        val old = previous?.takeIf { it.view === view }?.motion
        seedX[index] = old?.x?.get(index) ?: view.simulation.x[index]
        seedY[index] = old?.y?.get(index) ?: view.simulation.y[index]
    }
    return GalaxyView(view, layout, GalaxyMotion(nodes.size, seedX, seedY))
}

private fun clusterTint(cluster: Int, accent: Color): Color = when (cluster % 8) {
    0 -> accent
    1 -> Palette.navigation
    2 -> Palette.create
    3 -> Palette.markerTint
    4 -> Palette.codeTint
    5 -> Palette.view
    6 -> Palette.edit
    else -> Palette.markdownTint
}

private fun lengthLabel(length: Long): String = when {
    length >= 1_000_000 -> "%.1fM".format(length / 1_000_000f)
    length >= 1_000 -> "%.1fK".format(length / 1_000f)
    else -> length.toString()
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
    val style by Preferences.graphStyle
    val grouping by Preferences.galaxyGrouping
    val isGalaxy = style == GraphStyle.GALAXY
    val isReduced = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    var galaxy by remember { mutableStateOf<GalaxyView?>(null) }
    var flownCluster by remember { mutableIntStateOf(-1) }
    var announcement by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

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
        if (isReduced) {
            camera.x = toX
            camera.y = toY
            camera.zoom = toZoom
            return
        }
        cameraJob = coroutines.launch {
            animate(0f, 1f, animationSpec = tween(Motion.state * 2, easing = Motion.powerThreeInOut)) { progress, _ ->
                camera.x = fromX + (toX - fromX) * progress
                camera.y = fromY + (toY - fromY) * progress
                camera.zoom = fromZoom + (toZoom - fromZoom) * progress
            }
        }
    }

    fun placesOf(current: GraphView): Pair<FloatArray, FloatArray> = galaxy?.takeIf { it.view === current }?.let { it.motion.x to it.motion.y } ?: (current.simulation.x to current.simulation.y)

    val fit = {
        view?.let { current ->
            val (placeX, placeY) = placesOf(current)
            val target = fitTarget(placeX, placeY, viewport, density = context.resources.displayMetrics.density, focusIndex = null)
            moveCamera(target.first, target.second, target.third)
        }
        flownCluster = -1
        Unit
    }
    val flyToCluster = { cluster: Int ->
        galaxy?.let { current ->
            val found = current.layout.clusters[cluster]
            val roomDp = minOf(viewport.width, viewport.height) / context.resources.displayMetrics.density
            val zoom = (roomDp / (found.radius * 2f + CLUSTER_MARGIN)).coerceIn(MINIMUM_ZOOM, MAXIMUM_ZOOM)
            moveCamera(found.x, found.y, zoom)
            flownCluster = cluster
            announcement = "${found.name}, ${found.members.size} notes, ${lengthLabel(found.weight)} characters"
        }
        Unit
    }
    val zoomBy = { factor: Float -> moveCamera(camera.x, camera.y, (camera.zoom * factor).coerceIn(MINIMUM_ZOOM, MAXIMUM_ZOOM)) }

    LaunchedEffect(view, grouping, isGalaxy) {
        val built = view ?: return@LaunchedEffect
        if (!isGalaxy) {
            galaxy = null
            return@LaunchedEffect
        }
        val previous = galaxy
        val sky = withContext(Dispatchers.Default) { buildGalaxy(built, grouping, scope, previous) }
        galaxy = sky
        flownCluster = -1
        val target = fitTarget(sky.layout.targetX, sky.layout.targetY, viewport, context.resources.displayMetrics.density, focusIndex = null)
        if (viewport != IntSize.Zero) moveCamera(target.first, target.second, target.third)
    }

    LaunchedEffect(galaxy) {
        val current = galaxy ?: return@LaunchedEffect
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            val seconds = if (last == 0L) FRAME_SECONDS else ((now - last) / 1_000_000_000f).coerceAtMost(MAXIMUM_STEP_SECONDS)
            last = now
            current.motion.step(current.layout, seconds, isReduced)
            frame++
            if (isReduced) break
        }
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
            title = if (isGalaxy) "Galaxy" else "Graph",
            caption = scope.trail(),
            onBack = onBack,
            settingsTitle = "Graph",
            settings = {
                SettingsSection("Graph") {
                    ChoiceRow("View", GraphStyle.entries, style, { it.name.lowercase().replaceFirstChar(Char::uppercase) }, Preferences::setGraphStyle)
                    if (isGalaxy) ChoiceRow("Group by", GalaxyGrouping.entries, grouping, { groupingLabel(it) }, Preferences::setGalaxyGrouping)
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
                BarButton("star", if (isGalaxy) accent else Palette.textBright, onClick = { Preferences.setGraphStyle(if (isGalaxy) GraphStyle.WEB else GraphStyle.GALAXY) })
                if (isGalaxy) BarButton("stack", Palette.textBright, onClick = { Preferences.setGalaxyGrouping(GalaxyGrouping.entries[(grouping.ordinal + 1) % GalaxyGrouping.entries.size]) })
                else BarButton("bolt", Palette.importing, onClick = shake)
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
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val sky = galaxy
                    when (event.key) {
                        Key.Plus, Key.NumPadAdd, Key.Equals -> zoomBy(KEY_ZOOM)
                        Key.Minus, Key.NumPadSubtract -> zoomBy(1f / KEY_ZOOM)
                        Key.Zero, Key.NumPad0, Key.MoveHome -> fit()
                        Key.Escape -> if (selected != null) selected = null else fit()
                        Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown -> {
                            if (sky == null || sky.order.isEmpty()) return@onPreviewKeyEvent false
                            val forward = event.key == Key.DirectionRight || event.key == Key.DirectionDown
                            val selectedPlace = selected?.let { sky.view.indexOf[it] }
                            if (flownCluster >= 0 && (event.key == Key.DirectionUp || event.key == Key.DirectionDown || selectedPlace != null)) {
                                val members = sky.layout.clusters[flownCluster].members
                                val at = members.indexOf(selectedPlace ?: -1)
                                val next = members[((if (at < 0) -1 else at) + (if (forward) 1 else -1)).mod(members.size)]
                                selected = sky.view.keys[next]
                                announcement = sky.view.node(next).name
                            } else {
                                val at = sky.order.indexOf(flownCluster)
                                flyToCluster(sky.order[((if (at < 0) -1 else at) + (if (forward) 1 else -1)).mod(sky.order.size)])
                            }
                        }
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                }
                .semantics {
                    contentDescription = current?.let { built ->
                        val sky = galaxy
                        if (sky != null) "Galaxy of ${built.shown.size} notes in ${sky.order.size} clusters by ${groupingLabel(grouping).lowercase()}. Arrows fly between clusters, plus and minus zoom, zero fits all, escape clears."
                        else "Graph of ${built.shown.size} notes and ${built.links.size} links."
                    } ?: "Graph"
                }
                .pointerInput(current, galaxy) {
                    val graphView = current ?: return@pointerInput
                    val simulation = graphView.simulation
                    val sky = galaxy?.takeIf { it.view === graphView }
                    val (placeX, placeY) = placesOf(graphView)
                    val radiusOf = { index: Int -> sky?.layout?.sizes?.get(index) ?: (NODE_BASE + NODE_PER_LINK * sqrt(simulation.degree(index).toFloat())) }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        cameraJob?.cancel()
                        val scale = camera.zoom * density
                        focusRequester.requestFocus()
                        val hit = hitTest(placeX, placeY, radiusOf, camera, size, density, down.position)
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
                                    if (hit >= 0 && sky == null) {
                                        simulation.pinned = hit
                                        simulation.alphaTarget = GraphSimulation.DRAG_HEAT
                                        simulation.reheat(GraphSimulation.DRAG_HEAT)
                                        heat++
                                    }
                                }
                                if (isDragging) {
                                    if (hit >= 0 && sky == null) {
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
                            isDragging && hit >= 0 && sky == null -> {
                                simulation.pinned = -1
                                simulation.alphaTarget = 0f
                            }
                            !isDragging && !isPinching -> {
                                if (hit < 0) {
                                    val scale = camera.zoom * density
                                    val worldX = (down.position.x - size.width / 2f) / scale + camera.x
                                    val worldY = (down.position.y - size.height / 2f) / scale + camera.y
                                    val cluster = sky?.order?.firstOrNull { place -> sky.layout.clusters[place].let { hypot(worldX - it.x, worldY - it.y) < it.radius } }
                                    if (selected == null && cluster != null && cluster != flownCluster) flyToCluster(cluster)
                                    selected = null
                                } else if (graphView.keys[hit] == selected) {
                                    openSelected()
                                } else {
                                    selected = graphView.keys[hit]
                                    announcement = graphView.node(hit).name
                                    Haptics.tick(context)
                                }
                            }
                            isDragging && !isPinching && (hit < 0 || sky != null) -> {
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
            val sky = galaxy?.takeIf { it.view === graphView }
            val (placeX, placeY) = placesOf(graphView)
            val scale = camera.zoom * density
            val centreX = size.width / 2f
            val centreY = size.height / 2f
            val reveal = appear.value
            val focusIndex = lastSelected?.let { graphView.indexOf[it] } ?: -1
            val lit = if (focusIndex >= 0) graphView.adjacent[focusIndex] else IntArray(0)
            fun screenX(index: Int) = (placeX[index] - camera.x) * scale + centreX
            fun screenY(index: Int) = (placeY[index] - camera.y) * scale + centreY
            if (sky != null) {
                sky.order.forEach { place ->
                    val cluster = sky.layout.clusters[place]
                    val centre = Offset((cluster.x - camera.x) * scale + centreX, (cluster.y - camera.y) * scale + centreY)
                    val reach = cluster.radius * scale * NEBULA_SCALE
                    drawCircle(Brush.radialGradient(listOf(clusterTint(place, accent).copy(alpha = NEBULA_ALPHA * reveal), Color.Transparent), centre, reach.coerceAtLeast(1f)), reach, centre)
                }
            }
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
                val quiet = if (sky != null && !isLit) GALAXY_EDGE_SHARE else 1f
                val color = if (isLit) lerp(EDGE, accent.copy(alpha = LIT_EDGE_ALPHA), highlight) else EDGE.copy(alpha = EDGE.alpha * quiet * (1f - DIM * highlight))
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
                val worldRadius = sky?.layout?.sizes?.get(index) ?: (NODE_BASE + NODE_PER_LINK * sqrt(simulation.degree(index).toFloat()))
                val radius = (worldRadius * scale).coerceAtLeast(NODE_MINIMUM.toPx()) * grow
                if (x < -radius * 4 || y < -radius * 4 || x > size.width + radius * 4 || y > size.height + radius * 4) continue
                val dim = dimOf(index)
                val isFocus = index == focusIndex
                val tint = when {
                    sky != null && !isFocus && !node.isUnresolved -> clusterTint(sky.layout.clusterOf[index], accent)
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
                    if (sky != null) drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = GLOW_ALPHA * dim), Color.Transparent), Offset(x, y), radius * GLOW_SCALE), radius * GLOW_SCALE, Offset(x, y))
                    drawCircle(tint, radius, Offset(x, y), alpha = dim)
                    if (sky != null) drawCircle(Color.White, radius * CORE_SCALE, Offset(x, y), alpha = CORE_ALPHA * dim)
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

        val sky = galaxy?.takeIf { it.view === current }
        if (sky != null && viewport != IntSize.Zero) {
            val density = context.resources.displayMetrics.density
            frame
            sky.order.forEach { place ->
                val cluster = sky.layout.clusters[place]
                val scale = camera.zoom * density
                val labelX = (cluster.x - camera.x) * scale + viewport.width / 2f
                val labelY = (cluster.y - camera.y - cluster.radius) * scale + viewport.height / 2f
                if (labelX < -LABEL_ROOM || labelX > viewport.width + LABEL_ROOM || labelY < -LABEL_ROOM || labelY > viewport.height + LABEL_ROOM) return@forEach
                ClusterLabel(
                    cluster.name,
                    "${cluster.members.size} · ${lengthLabel(cluster.weight)}",
                    clusterTint(place, accent),
                    isFlown = place == flownCluster,
                    onClick = { flyToCluster(place) },
                    modifier = Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) { placeable.place((labelX - placeable.width / 2f).roundToInt(), (labelY - placeable.height - CLUSTER_LABEL_GAP * density).roundToInt()) }
                    }.graphicsLayer { alpha = appear.value },
                )
            }
        }
        BasicText(announcement, style = Type.microLabel.copy(color = Color.Transparent), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        val stats = current?.let { built -> if (sky != null) "${built.shown.size} notes · ${sky.order.size} clusters · ${groupingLabel(grouping)}" else "${built.shown.size} notes · ${built.links.size} links" }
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

private fun groupingLabel(grouping: GalaxyGrouping): String = when (grouping) {
    GalaxyGrouping.FOLDER -> "Folder"
    GalaxyGrouping.KIND -> "Kind"
    GalaxyGrouping.LINKS -> "Links"
}

@Composable
private fun ClusterLabel(name: String, detail: String, tint: Color, isFlown: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .pressable(onClick = onClick)
            .clip(Shapes.capsule)
            .background(if (isFlown) tint.copy(alpha = FLOWN_WASH) else Color.Transparent)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                selected = isFlown
                contentDescription = "$name, $detail"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(name.uppercase(), style = Type.microLabel.copy(color = tint), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = CLUSTER_LABEL_WIDTH))
        BasicText(detail, style = Type.microLabel.copy(color = Palette.textFaint), maxLines = 1)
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

private fun hitTest(placeX: FloatArray, placeY: FloatArray, radiusOf: (Int) -> Float, camera: Camera, size: IntSize, density: Float, at: Offset): Int {
    val scale = camera.zoom * density
    var best = -1
    var bestDistance = Float.MAX_VALUE
    for (index in placeX.indices) {
        val x = (placeX[index] - camera.x) * scale + size.width / 2f
        val y = (placeY[index] - camera.y) * scale + size.height / 2f
        val radius = radiusOf(index) * scale
        val reach = maxOf(radius + TOUCH_EXTRA * density, TOUCH_MINIMUM * density)
        val distance = hypot(at.x - x, at.y - y)
        if (distance < reach && distance < bestDistance) {
            best = index
            bestDistance = distance
        }
    }
    return best
}

private fun fitTarget(placeX: FloatArray, placeY: FloatArray, viewport: IntSize, density: Float, focusIndex: Int?): Triple<Float, Float, Float> {
    if (focusIndex != null) return Triple(placeX[focusIndex], placeY[focusIndex], FOCUS_ZOOM)
    if (placeX.isEmpty()) return Triple(0f, 0f, 1f)
    val bounds = floatArrayOf(placeX.min(), placeY.min(), placeX.max(), placeY.max())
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
    val target = fitTarget(view.simulation.x, view.simulation.y, viewport, density, focusIndex)
    camera.x = target.first
    camera.y = target.second
    camera.zoom = target.third
}

private const val FRAME_SECONDS = 1f / 60f
private const val MAXIMUM_STEP_SECONDS = 1f / 20f
private const val CLUSTER_MARGIN = 120f
private const val KEY_ZOOM = 1.4f
private const val NEBULA_SCALE = 1.5f
private const val NEBULA_ALPHA = 0.10f
private const val GLOW_SCALE = 2.6f
private const val GLOW_ALPHA = 0.32f
private const val CORE_SCALE = 0.35f
private const val CORE_ALPHA = 0.55f
private const val GALAXY_EDGE_SHARE = 0.35f
private const val FLOWN_WASH = 0.16f
private const val LABEL_ROOM = 200f
private const val CLUSTER_LABEL_GAP = 6f
private val CLUSTER_LABEL_WIDTH = 160.dp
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
