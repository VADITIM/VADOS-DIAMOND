package com.vaditim.notes

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Preferences
import com.vaditim.notes.ui.ColorRow
import com.vaditim.notes.ui.ChromeController
import com.vaditim.notes.ui.SettingsPanel
import com.vaditim.notes.ui.SettingsSection
import com.vaditim.notes.ui.StepperRow
import com.vaditim.notes.ui.ToggleRow
import kotlin.math.roundToInt

@Composable
fun SettingsSheet(chrome: ChromeController) {
    val page = chrome.page
    var kept by remember { mutableStateOf(page) }
    var keptOwner by remember { mutableStateOf(chrome.current) }
    if (page != null) {
        kept = page
        keptOwner = chrome.current
    }
    val maximumHeight = (LocalConfiguration.current.screenHeightDp * SHEET_HEIGHT_SHARE).dp
    SettingsPanel(chrome, isShown = chrome.isSettingsOpen, onDismiss = { chrome.isSettingsOpen = false }, maximumHeight = maximumHeight) {
        kept?.let { shown -> key(keptOwner) { Column { shown.settings(this) } } }
        General()
        Banner()
    }
}

@Composable
private fun General() {
    val accent by Preferences.accentHex
    SettingsSection("General") {
        ColorRow("Main colour", accent, Preferences::setAccent, presets = Preferences.accentChoices.take(PRESET_COUNT))
    }
}

@Composable
private fun Banner() {
    val isShown by Preferences.isBannerShown
    val isMoving by Preferences.isBannerMoving
    val isMovingInCanvas by Preferences.isBannerMovingInCanvas
    val isCut by Preferences.isBannerCut
    val opacity by Preferences.bannerOpacity
    val color by Preferences.bannerHex
    SettingsSection("VAD/OS banner") {
        ToggleRow("Show the banner", isShown, Preferences::setBannerShown)
        if (isShown) {
            ToggleRow("Keep clear of notes", isCut, Preferences::setBannerCut)
            ToggleRow("Drift", isMoving, Preferences::setBannerMoving)
            if (isMoving) ToggleRow("Drift behind the canvas", isMovingInCanvas, Preferences::setBannerMovingInCanvas)
            StepperRow(
                "Strength",
                "${(opacity * PERCENT).roundToInt()}%",
                onLess = { Preferences.setBannerOpacity(opacity - OPACITY_STEP) },
                onMore = { Preferences.setBannerOpacity(opacity + OPACITY_STEP) },
            )
            ColorRow("Banner colour", color, Preferences::setBannerColor, presets = Preferences.bannerChoices.take(PRESET_COUNT))
        }
    }
}

private const val PRESET_COUNT = 7
private const val SHEET_HEIGHT_SHARE = 0.82f
private const val PERCENT = 100f
private const val OPACITY_STEP = 0.02f
