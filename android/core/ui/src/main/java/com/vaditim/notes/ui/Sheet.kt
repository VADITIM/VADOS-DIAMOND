package com.vaditim.notes.ui

import android.os.Build
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Motion
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.glass

@Composable
fun GlassSheet(isShown: Boolean, onDismiss: () -> Unit, maximumHeight: Dp = Dp.Unspecified, content: @Composable ColumnScope.() -> Unit) {
    val presence = remember { Animatable(if (isShown) 1f else 0f) }
    var isPresent by remember { mutableStateOf(isShown) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(isShown) {
        if (isShown) {
            isPresent = true
            presence.animateTo(1f, tween(Motion.overlayEnter, easing = Motion.powerTwoOut))
        } else {
            keyboard?.hide()
            focus.clearFocus(force = true)
            presence.animateTo(0f, tween(Motion.overlayLeave, easing = Motion.powerTwoIn))
            isPresent = false
        }
    }
    if (!isShown && !isPresent) return
    BackHandler { if (isShown) dismiss() }
    OverlayBack { if (isShown) dismiss() }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = presence.value }
            .background(Color.Black.copy(alpha = SCRIM_ALPHA))
            .then(if (isShown) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { dismiss() } else Modifier),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(12.dp)
                .widthIn(max = SHEET_MAXIMUM_WIDTH)
                .fillMaxWidth()
                .then(if (maximumHeight != Dp.Unspecified) Modifier.heightIn(max = maximumHeight) else Modifier)
                .graphicsLayer { translationY = (1f - presence.value) * size.height / ENTER_SHARE }
                .glass(Shapes.sheet)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            content = content,
        )
    }
}

@Composable
fun OverlayBack(onBack: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    OverlayBackCallback(onBack)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun OverlayBackCallback(onBack: () -> Unit) {
    val view = LocalView.current
    val back by rememberUpdatedState(onBack)
    DisposableEffect(view) {
        val dispatcher = view.findOnBackInvokedDispatcher()
        val callback = OnBackInvokedCallback { back() }
        dispatcher?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
        onDispose { dispatcher?.unregisterOnBackInvokedCallback(callback) }
    }
}

private const val SCRIM_ALPHA = 0.35f
private const val ENTER_SHARE = 3
private val SHEET_MAXIMUM_WIDTH = 560.dp
