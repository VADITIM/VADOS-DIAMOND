package com.vaditim.notes.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

@Stable
class BannerCuts {
    private val rects = mutableStateMapOf<Any, List<Rect>>()

    fun place(key: Any, areas: List<Rect>) {
        if (rects[key] != areas) rects[key] = areas
    }

    fun remove(key: Any) {
        rects.remove(key)
    }

    fun path(padding: Float, radius: Float): Path? {
        if (rects.isEmpty()) return null
        val path = Path()
        rects.values.forEach { areas ->
            areas.forEach { area ->
                if (area.width > 0f && area.height > 0f) path.addRoundRect(RoundRect(area.inflate(padding), CornerRadius(radius)))
            }
        }
        return path
    }
}

val LocalBannerCuts = staticCompositionLocalOf<BannerCuts?> { null }

@Composable
fun Modifier.bannerCut(): Modifier {
    val cuts = LocalBannerCuts.current ?: return this
    val key = remember { Any() }
    DisposableEffect(cuts, key) { onDispose { cuts.remove(key) } }
    return onGloballyPositioned { cuts.place(key, listOf(it.boundsInRoot())) }
}
