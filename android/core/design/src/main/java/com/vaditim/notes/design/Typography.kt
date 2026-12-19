package com.vaditim.notes.design

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.vaditim.notes.core.design.R

object Faces {
    val mono = FontFamily(Font(R.font.space_mono), Font(R.font.space_mono_bold, FontWeight.Bold))
    val code: FontFamily = FontFamily.Monospace
    val sans: FontFamily = FontFamily.Default
    val heading: FontFamily = FontFamily.Default
    val handwriting = FontFamily(Font(R.font.handwriting))
}

object Type {
    val microLabel by lazy { TextStyle(fontFamily = Faces.mono, fontSize = 10.5.sp, letterSpacing = 2.4.sp, color = Palette.textLabel) }
    val title by lazy { TextStyle(fontFamily = Faces.heading, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, letterSpacing = 0.sp, color = Palette.textBright) }
    val navigation by lazy { TextStyle(fontFamily = Faces.mono, fontSize = 11.sp, letterSpacing = 2.sp, color = Palette.textMuted) }
    val row by lazy { TextStyle(fontFamily = Faces.sans, fontSize = 16.sp, color = Palette.textBody) }
    val guide by lazy { TextStyle(fontFamily = Faces.mono, fontSize = 14.sp, color = Palette.textFaint) }
    val value by lazy { TextStyle(fontFamily = Faces.sans, fontSize = 14.sp, color = Palette.textMuted) }
    val action by lazy { TextStyle(fontFamily = Faces.mono, fontSize = 11.sp, letterSpacing = 2.sp, color = Palette.textBody) }
    val body by lazy { TextStyle(fontFamily = Faces.sans, fontSize = 16.sp, lineHeight = 25.sp, color = Palette.textBody) }
}
