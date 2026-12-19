package com.vaditim.notes.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vaditim.notes.design.Shapes
import com.vaditim.notes.design.glass
import com.vaditim.notes.design.pressable

@Composable
fun TopButton(onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Box(
        modifier.pressable(onClick = onClick, onLongClick = onLongClick).glass(Shapes.capsule).size(TOP_BUTTON_SIZE),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private val TOP_BUTTON_SIZE = 44.dp
