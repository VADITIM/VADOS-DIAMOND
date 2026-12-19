package com.vaditim.notes.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

object BannerArt {
    private var art: String? = null

    fun text(context: android.content.Context): String = art ?: runCatching {
        context.assets.open(ART_FILE).bufferedReader().use { it.readText() }.trim('\n', '\r')
    }.getOrDefault("").also { art = it }

    val angle by lazy { Design.tokens.number("background.angle_degrees").toFloat() }
    val speed by lazy { Design.tokens.number("background.speed").toFloat() }
    val gap by lazy { Design.tokens.number("background.gap").toFloat() }
    val fontSize by lazy { Design.tokens.number("background.font_size").toFloat() }
    val rowShift by lazy { Design.tokens.number("background.row_shift").toFloat() }

    private const val ART_FILE = "background.txt"
}

@Composable
fun Banner(color: Color, opacity: Float, isMoving: Boolean, modifier: Modifier = Modifier, cuts: BannerCuts? = null) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val art = remember { BannerArt.text(context) }
    if (art.isEmpty()) return
    val tile = remember(color, density) {
        val gap = BannerArt.gap * density.density
        val layout = measurer.measure(art, TextStyle(fontFamily = Faces.mono, fontSize = BannerArt.fontSize.sp, color = color, lineHeight = BannerArt.fontSize.sp * LINE_HEIGHT), softWrap = false)
        val width = ceil(layout.size.width + gap).toInt()
        val height = ceil(layout.size.height + gap).toInt()
        val shift = width * BannerArt.rowShift
        val image = ImageBitmap(width, height * 2)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), Size(width.toFloat(), height * 2f)) {
            drawText(layout, topLeft = Offset(gap / 2f, gap / 2f))
            for (x in listOf(shift, shift - width)) drawText(layout, topLeft = Offset(gap / 2f + x, height + gap / 2f))
        }
        image
    }
    val progress: State<Float> = if (isMoving) {
        rememberInfiniteTransition(label = "banner").animateFloat(
            0f,
            1f,
            infiniteRepeatable(tween((tile.width / (BannerArt.speed * density.density) * MILLISECONDS).toInt(), easing = LinearEasing), RepeatMode.Restart),
            label = "banner-drift",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val brush = remember(tile) { ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated)) }
    val cutPadding = with(density) { CUT_PADDING.dp.toPx() }
    val cutRadius = with(density) { CUT_RADIUS.dp.toPx() }
    Canvas(modifier) {
        val reach = hypot(size.width, size.height) + max(tile.width, tile.height) * 2f
        val drawArt = {
            rotate(BannerArt.angle, center) {
                translate(left = progress.value * tile.width) {
                    drawRect(brush, topLeft = Offset(center.x - reach / 2f - tile.width, center.y - reach / 2f), size = Size(reach + tile.width, reach), alpha = opacity)
                }
            }
        }
        val cut = cuts?.path(cutPadding, cutRadius)
        if (cut == null) drawArt() else clipPath(cut, ClipOp.Difference) { drawArt() }
    }
}

private const val MILLISECONDS = 1000f
private const val LINE_HEIGHT = 1.15f
private const val CUT_PADDING = 6
private const val CUT_RADIUS = 10
