package com.vaditim.notes.canvas

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.vaditim.notes.design.Design
import com.vaditim.notes.vault.Tool

enum class CanvasTool(val glyph: String, val ink: Tool?) {
    PEN("pen", Tool.PEN),
    MARKER("marker", Tool.MARKER),
    ERASER("eraser_ring", null),
}

object InkTools {
    fun colors(tool: Tool): List<String> = Design.tokens.strings("tools.${tool.key}.colors")

    fun width(tool: Tool): Double = Design.tokens.number("tools.${tool.key}.width")

    fun opacity(tool: Tool): Float = Design.tokens.number("tools.${tool.key}.opacity").toFloat()

    val eraserRadius: Double by lazy { Design.tokens.number("tools.eraser.radius") }

    val neutralChroma: Double by lazy { Design.tokens.number("page.neutral_ink_chroma") }

    fun shownHex(hex: String, isDarkPaper: Boolean): String =
        "#%06X".format(displayed(hex, isDarkPaper).toArgb() and 0xFFFFFF)

    fun displayed(hex: String, isDarkPaper: Boolean): Color {
        val color = Color(com.vaditim.notes.vault.Tokens.parseColor(hex))
        if (!isDarkPaper) return color
        val highest = maxOf(color.red, color.green, color.blue)
        val lowest = minOf(color.red, color.green, color.blue)
        if (highest - lowest > neutralChroma) return color
        return Color(1f - color.red, 1f - color.green, 1f - color.blue, color.alpha)
    }
}
