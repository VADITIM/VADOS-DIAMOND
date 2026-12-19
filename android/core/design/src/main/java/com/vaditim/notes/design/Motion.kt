package com.vaditim.notes.design

import androidx.compose.animation.core.CubicBezierEasing

object Motion {
    private fun curve(name: String): CubicBezierEasing = Design.tokens.curve(name).let { CubicBezierEasing(it[0], it[1], it[2], it[3]) }

    private fun duration(name: String): Int = Design.tokens.duration(name)

    val backOut by lazy { curve("back_out") }
    val backIn by lazy { curve("back_in") }
    val powerTwoOut by lazy { curve("power_two_out") }
    val powerTwoIn by lazy { curve("power_two_in") }
    val powerThreeInOut by lazy { curve("power_three_in_out") }

    val press by lazy { duration("press") }
    val release by lazy { duration("release") }
    val state by lazy { duration("state") }
    val sectionEnter by lazy { duration("section_enter") }
    val sectionEnterDelay by lazy { duration("section_enter_delay") }
    val sectionLeave by lazy { duration("section_leave") }
    val overlayEnter by lazy { duration("overlay_enter") }
    val overlayLeave by lazy { duration("overlay_leave") }
    val sweepGrow by lazy { duration("sweep_grow") }
    val sweepRetract by lazy { duration("sweep_retract") }
    val menuHold by lazy { duration("menu_hold") }
    val navSlide by lazy { duration("nav_slide") }
    val navTrail by lazy { duration("nav_trail") }
    val navigationPop by lazy { duration("navigation_pop") }
    val navigationSpread by lazy { duration("navigation_spread") }
    val navigationElement by lazy { duration("navigation_element") }
    val navigationLeaveElement by lazy { duration("navigation_leave_element") }
    val undo by lazy { duration("undo") }
    val undoTap by lazy { duration("undo_tap") }
    val explorerRowStagger by lazy { duration("explorer_row_stagger") }
    val typing by lazy { duration("type") }
    val navigateSweepGrow by lazy { duration("navigate_sweep_grow") }
    val navigateSweepRetract by lazy { duration("navigate_sweep_retract") }
    val entryRevealStagger by lazy { duration("entry_reveal_stagger") }
    val entryRevealWindow by lazy { duration("entry_reveal_window") }
    val liftChargeDelay by lazy { duration("lift_charge_delay") }
    val liftBurst by lazy { duration("lift_burst") }
    val liftReturn by lazy { duration("lift_return") }
    val panelFaceOut by lazy { duration("panel_face_out") }
    val panelFaceIn by lazy { duration("panel_face_in") }
    val panelEntriesAfter by lazy { duration("panel_entries_after") }
    val panelEntry by lazy { duration("panel_entry") }
    val panelEntryStagger by lazy { duration("panel_entry_stagger") }
    val panelLeave by lazy { duration("panel_leave") }

    const val SAVE_IDLE_MILLISECONDS = 600L
    const val HAPTIC_CONFIRM_GAP_MILLISECONDS = 70
}
