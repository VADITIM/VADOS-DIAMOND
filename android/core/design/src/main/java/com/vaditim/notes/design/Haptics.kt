package com.vaditim.notes.design

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object Haptics {
    fun tick(context: Context) {
        val vibrator = vibratorOf(context) ?: return
        val tick = VibrationEffect.Composition.PRIMITIVE_TICK
        val effect = if (vibrator.areAllPrimitivesSupported(tick)) {
            VibrationEffect.startComposition().addPrimitive(tick, TICK_STRENGTH).compose()
        } else {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        }
        vibrator.vibrate(effect)
    }

    fun confirm(context: Context) {
        val vibrator = vibratorOf(context) ?: return
        val click = VibrationEffect.Composition.PRIMITIVE_CLICK
        val effect = if (vibrator.areAllPrimitivesSupported(click)) {
            VibrationEffect.startComposition()
                .addPrimitive(click, CONFIRM_STRENGTH)
                .addPrimitive(click, CONFIRM_STRENGTH, Motion.HAPTIC_CONFIRM_GAP_MILLISECONDS)
                .compose()
        } else {
            VibrationEffect.createWaveform(longArrayOf(0, CLICK_MILLISECONDS, Motion.HAPTIC_CONFIRM_GAP_MILLISECONDS.toLong(), CLICK_MILLISECONDS), -1)
        }
        vibrator.vibrate(effect)
    }

    fun expand(context: Context) {
        vibratorOf(context)?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
    }

    fun click(context: Context) {
        vibratorOf(context)?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
    }

    private fun vibratorOf(context: Context): Vibrator? =
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.takeIf { it.hasVibrator() }

    private const val CONFIRM_STRENGTH = 0.8f
    private const val TICK_STRENGTH = 0.6f
    private const val CLICK_MILLISECONDS = 18L
}
