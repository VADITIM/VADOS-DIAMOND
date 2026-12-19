package com.vaditim.notes.canvas

import androidx.compose.ui.graphics.Color
import com.vaditim.notes.design.Design
import com.vaditim.notes.design.PaperTone
import com.vaditim.notes.vault.Tokens

data class PaperStyle(val paper: Color, val guide: Color, val cellBoundary: Color, val isDark: Boolean) {
    companion object {
        private val styles = HashMap<PaperTone, PaperStyle>()

        fun of(tone: PaperTone): PaperStyle = styles.getOrPut(tone) {
            val tokens = Design.tokens
            val style = if (tone == PaperTone.LIGHT) "light" else "dark"
            fun color(path: String) = Color(Tokens.parseColor(tokens.string(path)))
            PaperStyle(
                paper = color("page.styles.$style.paper"),
                guide = color("page.styles.$style.guide"),
                cellBoundary = color("page.styles.$style.cell_boundary"),
                isDark = tone == PaperTone.DARK,
            )
        }

        val cellWidth: Float by lazy { Design.tokens.number("page.cell_width").toFloat() }
        val cellHeight: Float by lazy { Design.tokens.number("page.cell_height").toFloat() }
        val gridSpacing: Float by lazy { Design.tokens.number("page.grid_spacing").toFloat() }
        val cornerRadius: Float by lazy { Design.tokens.number("page.corner_radius").toFloat() }
    }
}
