package com.vaditim.notes.explorer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Glyph
import com.vaditim.notes.design.LabelReveal
import com.vaditim.notes.design.LocalAccent
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Palette
import com.vaditim.notes.design.RevealTempo
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.Type
import com.vaditim.notes.design.pressable
import com.vaditim.notes.ui.ActionPill
import com.vaditim.notes.ui.liftOnHold
import com.vaditim.notes.ui.rememberLiftCharge
import com.vaditim.notes.vault.NoteKind
import com.vaditim.notes.vault.Tokens
import com.vaditim.notes.vault.TrashedEntry
import com.vaditim.notes.vault.VaultEntry
import com.vaditim.notes.vault.VaultNode
import com.vaditim.notes.vault.VaultPath
import java.io.File

internal fun vaultGlyph(folder: VaultEntry.Folder): String = folder.record?.icon?.takeIf { it in VAULT_ICONS } ?: "vault"

internal const val IMAGE_ICON = "image"
internal const val ICON_FILE = ".icon.png"

@Composable
internal fun rememberVaultImage(root: File, folder: VaultEntry.Folder): ImageBitmap? {
    val isImage = folder.record?.icon == IMAGE_ICON
    val stamp = folder.record?.updated
    return remember(folder.path, isImage, stamp) {
        if (!isImage) null else runCatching { BitmapFactory.decodeFile(File(File(root, folder.path.value), ICON_FILE).path)?.asImageBitmap() }.getOrNull()
    }
}

@Composable
internal fun vaultTint(folder: VaultEntry.Folder): Color = folder.record?.color?.let { Color(Tokens.parseColor(it)) } ?: LocalAccent.current

internal class VaultDrag {
    var path by mutableStateOf<VaultPath?>(null)
    var offset by mutableStateOf(0f)
}

@Composable
internal fun VaultCard(
    node: VaultNode,
    entrance: Entrance,
    isLifted: Boolean,
    isArranging: Boolean,
    drag: VaultDrag,
    onOpen: () -> Unit,
    onHold: (Rect, Offset) -> Unit,
    onDragBy: (Float) -> Unit,
    onDragEnd: () -> Unit,
    image: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val charge = rememberLiftCharge()
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val folder = node.entry as VaultEntry.Folder
    val isDragged = drag.path == folder.path
    val dragBy by rememberUpdatedState(onDragBy)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val edge by animateColorAsState(if (isDragged) vaultTint(folder) else Palette.cardEdge, tween(Motion.state), label = "vault-edge")
    Box(
        modifier
            .padding(vertical = 5.dp)
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .graphicsLayer {
                alpha = if (isLifted) 0f else entrance.arrival.value
                translationY = if (isDragged) drag.offset else 0f
                val scale = if (isDragged) DRAG_SCALE else 1f
                scaleX = scale
                scaleY = scale
                shadowElevation = if (isDragged) DRAG_SHADOW.toPx() else 0f
                shape = Shapes.panel
            }
            .then(
                if (isArranging) {
                    Modifier.pointerInput(folder.path) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                drag.path = folder.path
                                drag.offset = 0f
                            },
                            onDragEnd = { dragEnd() },
                            onDragCancel = { dragEnd() },
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                dragBy(amount)
                            },
                        )
                    }
                } else {
                    Modifier.liftOnHold(charge, onTap = onOpen, onLift = { finger -> onHold(bounds, bounds.topLeft + finger) })
                },
            )
            .clip(Shapes.panel)
            .background(Palette.card)
            .border(1.dp, edge, Shapes.panel),
    ) {
        VaultFace(folder, countNotes(node), countFolders(node), entrance, image = image, trailing = if (isArranging) "grip" else "chevron")
    }
}

@Composable
internal fun VaultFace(folder: VaultEntry.Folder, count: Int, folders: Int, entrance: Entrance, modifier: Modifier = Modifier, image: ImageBitmap? = null, trailing: String = "chevron") {
    val tint = vaultTint(folder)
    Row(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .graphicsLayer { alpha = iconShare(entrance.arrival.value) }
                .size(BADGE_SIZE)
                .clip(Shapes.field)
                .background(tint.copy(alpha = BADGE_WASH))
                .border(1.dp, tint.copy(alpha = BADGE_EDGE), Shapes.field),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Glyph(vaultGlyph(folder), tint, size = 22.dp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            LabelReveal(folder.name, Type.row.copy(color = Palette.textBright, fontWeight = FontWeight.SemiBold), isRevealing = entrance.isEntering, delayMilliseconds = entrance.delay, tempo = RevealTempo.navigate)
            BasicText(countLabel(count, folders), style = Type.microLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Glyph(trailing, Palette.textFaint, Modifier.padding(start = 8.dp), size = 18.dp)
    }
}

internal fun countLabel(items: Int, folders: Int): String = buildList {
    add("$items ${if (items == 1) "note" else "notes"}")
    if (folders > 0) add("$folders ${if (folders == 1) "folder" else "folders"}")
}.joinToString(" · ").uppercase()

internal fun countNotes(node: VaultNode): Int = node.children.sumOf { child -> (if (child.entry is VaultEntry.Note) 1 else 0) + countNotes(child) }

internal fun countFolders(node: VaultNode): Int = node.children.sumOf { child -> (if (child.entry is VaultEntry.Folder) 1 else 0) + countFolders(child) }

internal fun iconShare(arrival: Float): Float = ((arrival - ICON_AFTER) / (1f - ICON_AFTER)).coerceIn(0f, 1f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IconPicker(folder: VaultEntry.Folder?, image: ImageBitmap?, onUpload: () -> Unit, onColor: (String?) -> Unit, onPick: (String?) -> Unit) {
    if (folder == null) return
    val tint = vaultTint(folder)
    val current = vaultGlyph(folder)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText(("Style for " + folder.name).uppercase(), style = Type.microLabel.copy(color = LocalAccent.current))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            STYLE_COLORS.forEach { hex ->
                val swatch = Color(Tokens.parseColor(hex))
                val isChosen = folder.record?.color.equals(hex, ignoreCase = true)
                Box(
                    Modifier
                        .pressable(onClick = { onColor(hex) })
                        .size(ICON_TILE)
                        .clip(Shapes.field)
                        .background(Palette.sunken)
                        .border(1.dp, if (isChosen) swatch else Color.Transparent, Shapes.field),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(22.dp).clip(Shapes.capsule).background(swatch)) }
            }
            Box(
                Modifier
                    .pressable(onClick = { onColor(null) })
                    .size(ICON_TILE)
                    .clip(Shapes.field)
                    .background(Palette.sunken)
                    .border(1.dp, if (folder.record?.color == null) Palette.textBody else Color.Transparent, Shapes.field),
                contentAlignment = Alignment.Center,
            ) { Glyph("close", Palette.textBody, size = 18.dp) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val isImage = folder.record?.icon == IMAGE_ICON
            Box(
                Modifier
                    .pressable(onClick = onUpload)
                    .size(ICON_TILE)
                    .clip(Shapes.field)
                    .background(if (isImage) tint.copy(alpha = BADGE_WASH) else Palette.sunken)
                    .border(1.dp, if (isImage) tint else Palette.cardEdge, Shapes.field),
                contentAlignment = Alignment.Center,
            ) {
                if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Glyph("import", Palette.textBody, size = 22.dp)
            }
            VAULT_ICONS.forEach { glyph ->
                val isChosen = glyph == current && !isImage
                Box(
                    Modifier
                        .pressable(onClick = { onPick(if (glyph == "vault") null else glyph) })
                        .size(ICON_TILE)
                        .clip(Shapes.field)
                        .background(if (isChosen) tint.copy(alpha = BADGE_WASH) else Palette.sunken)
                        .border(1.dp, if (isChosen) tint else Color.Transparent, Shapes.field),
                    contentAlignment = Alignment.Center,
                ) { Glyph(glyph, if (isChosen) tint else Palette.textBody, size = 22.dp) }
            }
        }
    }
}

@Composable
internal fun TrashList(items: List<TrashedEntry>, scope: VaultPath, onRestore: (TrashedEntry, VaultPath?) -> Unit, onPurge: (TrashedEntry) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText("DELETED THIS WEEK", style = Type.microLabel.copy(color = LocalAccent.current), modifier = Modifier.padding(bottom = 2.dp))
        if (items.isEmpty()) {
            BasicText("NOTHING WAS DELETED IN THE LAST SEVEN DAYS", style = Type.microLabel, modifier = Modifier.padding(vertical = 18.dp))
        }
        items.forEach { item -> TrashRow(item, scope, onRestore, onPurge) }
    }
}

@Composable
private fun TrashRow(item: TrashedEntry, scope: VaultPath, onRestore: (TrashedEntry, VaultPath?) -> Unit, onPurge: (TrashedEntry) -> Unit) {
    var isArmed by remember(item) { mutableStateOf(false) }
    val entry = item.entry
    val (glyph, tint) = when (entry) {
        is VaultEntry.Folder -> "folder" to Palette.kindFolder
        is VaultEntry.Note -> if (entry.kind == NoteKind.TEXT) "note" to Palette.kindNote else "pen" to Palette.kindCanvas
        else -> "paper" to Palette.textFaint
    }
    val original = item.receipt.original
    val home = if (scope.isRoot) VaultPath.ROOT else scope
    Column(
        Modifier.fillMaxWidth().clip(Shapes.field).background(Palette.sunken).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(glyph, tint, size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                BasicText(entry?.name ?: original.fileName, style = Type.row.copy(color = Palette.textBright), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(original.parent.value.ifEmpty { "Cloud" }.uppercase(), style = Type.microLabel.copy(color = Palette.textFaint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicText(ago(item.deletedAt).uppercase(), style = Type.microLabel)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionPill("undo", "Restore", Palette.navigation, onClick = { onRestore(item, null) })
            if (original.parent != home) ActionPill("import", if (home.isRoot) "To cloud" else "Here", Palette.view, onClick = { onRestore(item, home) })
            ActionPill("trash", if (isArmed) "Confirm" else "Erase", Palette.destructive, onClick = { if (isArmed) onPurge(item) else isArmed = true })
        }
    }
}

private fun ago(at: Long): String {
    val minutes = ((System.currentTimeMillis() - at) / MINUTE).coerceAtLeast(0)
    return when {
        minutes < 1 -> "just now"
        minutes < HOUR_MINUTES -> "${minutes}m ago"
        minutes < DAY_MINUTES -> "${minutes / HOUR_MINUTES}h ago"
        else -> "${minutes / DAY_MINUTES}d ago"
    }
}

internal val STYLE_COLORS = listOf("#FF6B6B", "#F6AD55", "#FFDD1B", "#68D391", "#4FD1C5", "#63B3ED", "#B98CFF", "#F687B3")

internal val VAULT_ICONS = listOf(
    "vault", "folder", "star", "heart", "bolt", "flag", "bookmark", "pin", "bulb", "code", "music", "home",
    "book", "graph", "cloud", "key", "pen", "note", "search", "clock", "color", "github", "branch", "eye",
)

private const val MINUTE = 60_000L
private const val HOUR_MINUTES = 60L
private const val DAY_MINUTES = 1440L
private const val ICON_AFTER = 0.35f
private const val BADGE_WASH = 0.14f
private const val BADGE_EDGE = 0.3f
private const val DRAG_SCALE = 1.03f
private val DRAG_SHADOW = 14.dp
private val BADGE_SIZE = 44.dp
private val ICON_TILE = 48.dp
