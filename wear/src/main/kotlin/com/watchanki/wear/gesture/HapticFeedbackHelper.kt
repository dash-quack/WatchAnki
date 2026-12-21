package com.watchanki.wear.gesture

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class HapticFeedbackHelper(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun playPendingPinchCue() {
        vibratePredefined(VibrationEffect.EFFECT_TICK)
    }

    fun playForGesture(input: GestureInput) {
        when (input) {
            GestureInput.SINGLE_PINCH -> vibratePredefined(VibrationEffect.EFFECT_CLICK)
            GestureInput.DOUBLE_PINCH -> {
                val timings = longArrayOf(0L, 28L, 48L, 38L)
                val amplitudes = intArrayOf(0, 180, 0, 230)
                vibrator?.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            }
            GestureInput.WRIST_TURN -> vibratePredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        }
    }

    private fun vibratePredefined(effectId: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createPredefined(effectId))
    }
}
