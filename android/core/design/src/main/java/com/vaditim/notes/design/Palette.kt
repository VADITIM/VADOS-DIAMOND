package com.vaditim.notes.design

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

object Palette {
    private fun token(path: String): Color = Color(Design.tokens.color(path))

    private fun phone(name: String): Color = if (Design.tokens.has("phone.$name")) token("phone.$name") else token("palette.$name")

    val ground by lazy { phone("ground") }
    val panel by lazy { token("palette.panel") }
    val panelSolid by lazy { token("palette.panel_solid") }
    val sunkenDeep by lazy { token("palette.sunken_deep") }
    val sunken by lazy { phone("sunken") }
    val raised by lazy { token("palette.raised") }
    val border by lazy { phone("border") }
    val borderStrong by lazy { token("palette.border_strong") }
    val borderControl by lazy { token("palette.border_control") }
    val pressedWash by lazy { token("palette.pressed_wash") }
    val textPrimary by lazy { token("palette.text_primary") }
    val textBright by lazy { token("palette.text_bright") }
    val textBody by lazy { token("palette.text_body") }
    val textMuted by lazy { token("palette.text_muted") }
    val textLabel by lazy { phone("text_label") }
    val textIcon by lazy { token("palette.text_icon") }
    val textFaint by lazy { phone("text_faint") }
    val accent by lazy { token("palette.accent") }
    val card by lazy { phone("card") }
    val cardEdge by lazy { phone("card_edge") }
    val selectedWash by lazy { phone("selected_wash") }
    val kindNote by lazy { phone("kind_note") }
    val kindCanvas by lazy { phone("kind_canvas") }
    val kindFolder by lazy { phone("kind_folder") }
    val divider by lazy { phone("divider") }
    val dim by lazy { phone("dim") }

    val destructive by lazy { token("semantic.destructive") }
    val create by lazy { token("semantic.create") }
    val navigation by lazy { token("semantic.navigation") }
    val view by lazy { token("semantic.view") }
    val edit by lazy { token("semantic.edit") }
    val importing by lazy { token("semantic.import") }

    val markerTint by lazy { token("tool_tints.marker") }
    val codeTint by lazy { token("tool_tints.code") }
    val markdownTint by lazy { token("tool_tints.markdown") }
}

val LocalAccent = staticCompositionLocalOf { Color(0xFFFFDD1B) }
