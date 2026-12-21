package com.watchanki.wear.gesture

import androidx.compose.runtime.Immutable

enum class GestureInput(val label: String) {
    SINGLE_PINCH("Single Pinch"),
    DOUBLE_PINCH("Double Pinch"),
    WRIST_TURN("Wrist Turn"),
}

enum class GestureAction(val label: String, val isRating: Boolean = false) {
    SHOW_ANSWER("Show Answer"),
    GOOD("Good", isRating = true),
    AGAIN("Again", isRating = true),
    HARD("Hard", isRating = true),
    EASY("Easy", isRating = true),
    UNDO("Undo"),
    REPLAY_AUDIO("Replay Audio"),
    BURY("Bury Card"),
    NONE("None");

    companion object {
        /**
         * Returns selectable actions for the given card side.
         * Strictly excludes [HARD] and [EASY] whenever [hideHardAndEasy] is true.
         */
        fun availableActions(isBack: Boolean, hideHardAndEasy: Boolean): List<GestureAction> {
            val base = if (!isBack) {
                listOf(SHOW_ANSWER, UNDO, REPLAY_AUDIO, BURY, NONE)
            } else {
                listOf(GOOD, AGAIN, HARD, EASY, UNDO, REPLAY_AUDIO, BURY, NONE)
            }
            return if (hideHardAndEasy) {
                base.filter { it != HARD && it != EASY }
            } else {
                base
            }
        }
    }
}

enum class WristSide(val label: String, val rollSign: Float) {
    LEFT("Left Wrist", 1f),
    RIGHT("Right Wrist", -1f),
}

@Immutable
data class GestureMappingConfig(
    val frontSinglePinch: GestureAction = GestureAction.SHOW_ANSWER,
    val frontDoublePinch: GestureAction = GestureAction.NONE,
    val frontWristTurn: GestureAction = GestureAction.UNDO,
    val backSinglePinch: GestureAction = GestureAction.GOOD,
    val backDoublePinch: GestureAction = GestureAction.AGAIN,
    val backWristTurn: GestureAction = GestureAction.UNDO,
) {
    fun actionFor(input: GestureInput, isBack: Boolean): GestureAction = when {
        !isBack && input == GestureInput.SINGLE_PINCH -> frontSinglePinch
        !isBack && input == GestureInput.DOUBLE_PINCH -> frontDoublePinch
        !isBack && input == GestureInput.WRIST_TURN -> frontWristTurn
        isBack && input == GestureInput.SINGLE_PINCH -> backSinglePinch
        isBack && input == GestureInput.DOUBLE_PINCH -> backDoublePinch
        else -> backWristTurn
    }

    fun isDoublePinchMapped(isBack: Boolean, hideHardAndEasy: Boolean): Boolean {
        val action = actionFor(GestureInput.DOUBLE_PINCH, isBack)
        if (action == GestureAction.NONE) return false
        if (hideHardAndEasy && (action == GestureAction.HARD || action == GestureAction.EASY)) return false
        return true
    }
}

@Immutable
data class GestureTelemetry(
    val jerkMagnitude: Float = 0f,
    val gyroMagnitude: Float = 0f,
    val rollVelocityRadS: Float = 0f,
    val pendingFirstPinch: Boolean = false,
    val lastDetectedGesture: GestureInput? = null,
    val lastDetectedTimestampMs: Long = 0L,
)
