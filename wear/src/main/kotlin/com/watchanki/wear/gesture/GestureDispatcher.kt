package com.watchanki.wear.gesture

class GestureDispatcher {

    /**
     * Resolves a raw [GestureInput] into a safe [GestureAction] honoring [hideHardAndEasy].
     * Returns [GestureAction.NONE] if disabled or mapped to Hard/Easy while removed.
     */
    fun resolveAction(
        input: GestureInput,
        isBack: Boolean,
        mapping: GestureMappingConfig,
        hideHardAndEasy: Boolean,
    ): GestureAction {
        val action = mapping.actionFor(input, isBack)
        if (hideHardAndEasy && (action == GestureAction.HARD || action == GestureAction.EASY)) {
            return GestureAction.NONE
        }
        if (!isBack && action.isRating) {
            return GestureAction.NONE
        }
        if (isBack && action == GestureAction.SHOW_ANSWER) {
            return GestureAction.NONE
        }
        return action
    }

    fun sanitizeMapping(
        mapping: GestureMappingConfig,
        hideHardAndEasy: Boolean,
    ): GestureMappingConfig {
        if (!hideHardAndEasy) return mapping
        fun scrub(action: GestureAction): GestureAction =
            if (action == GestureAction.HARD || action == GestureAction.EASY) GestureAction.NONE else action

        return mapping.copy(
            frontSinglePinch = scrub(mapping.frontSinglePinch),
            frontDoublePinch = scrub(mapping.frontDoublePinch),
            frontWristTurn = scrub(mapping.frontWristTurn),
            backSinglePinch = scrub(mapping.backSinglePinch),
            backDoublePinch = scrub(mapping.backDoublePinch),
            backWristTurn = scrub(mapping.backWristTurn),
        )
    }
}
