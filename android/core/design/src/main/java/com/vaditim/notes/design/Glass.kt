package com.vaditim.notes.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

object Glass {
    val blur by lazy { Design.tokens.number("glass.blur").toFloat() }
    val veil by lazy { Design.tokens.number("glass.veil").toFloat() }
    val noise by lazy { Design.tokens.number("glass.noise").toFloat() }
    val tint by lazy { Color(Design.tokens.color("glass.tint")) }
    val edge by lazy { Color(Design.tokens.color("glass.edge")) }

    fun style(ground: Color = Palette.ground): HazeStyle =
        HazeStyle(backgroundColor = ground, tint = HazeTint(tint.copy(alpha = veil)), blurRadius = blur.dp, noiseFactor = noise)

    fun still(ground: Color = Palette.ground): Color = tint.copy(alpha = veil).compositeOver(ground)
}

@Composable
fun Modifier.glass(shape: Shape, ground: Color = Palette.ground): Modifier {
    val state = LocalHazeState.current
    val clipped = this.clip(shape)
    val filled = if (state == null) clipped.background(Glass.still(ground)) else clipped.hazeEffect(state, Glass.style(ground))
    return filled.border(GLASS_EDGE_WIDTH, Glass.edge, shape)
}

@Composable
fun Modifier.glassFill(ground: Color = Palette.ground): Modifier {
    val state = LocalHazeState.current
    return if (state == null) background(Glass.still(ground)) else hazeEffect(state, Glass.style(ground))
}

@Composable
fun GlassLayers(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit, overlay: @Composable BoxScope.() -> Unit) {
    val state = rememberHazeState()
    Box(modifier) {
        Box(Modifier.fillMaxSize().hazeSource(state), content = content)
        CompositionLocalProvider(LocalHazeState provides state) {
            Box(Modifier.fillMaxSize(), content = overlay)
        }
    }
}

private val GLASS_EDGE_WIDTH = 1.dp
