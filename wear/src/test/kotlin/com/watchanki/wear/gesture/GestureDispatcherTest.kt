package com.watchanki.wear.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureDispatcherTest {

    private val dispatcher = GestureDispatcher()
    private val defaultMapping = GestureMappingConfig()

    @Test
    fun defaultMappingsMatchPlanSpec() {
        // Front defaults: Single Pinch -> Show Answer, Wrist Turn -> Undo
        assertEquals(
            GestureAction.SHOW_ANSWER,
            dispatcher.resolveAction(GestureInput.SINGLE_PINCH, isBack = false, defaultMapping, hideHardAndEasy = true),
        )
        assertEquals(
            GestureAction.NONE,
            dispatcher.resolveAction(GestureInput.DOUBLE_PINCH, isBack = false, defaultMapping, hideHardAndEasy = true),
        )
        assertEquals(
            GestureAction.UNDO,
            dispatcher.resolveAction(GestureInput.WRIST_TURN, isBack = false, defaultMapping, hideHardAndEasy = true),
        )

        // Back defaults: Single Pinch -> Good, Double Pinch -> Again, Wrist Turn -> Undo
        assertEquals(
            GestureAction.GOOD,
            dispatcher.resolveAction(GestureInput.SINGLE_PINCH, isBack = true, defaultMapping, hideHardAndEasy = true),
        )
        assertEquals(
            GestureAction.AGAIN,
            dispatcher.resolveAction(GestureInput.DOUBLE_PINCH, isBack = true, defaultMapping, hideHardAndEasy = true),
        )
        assertEquals(
            GestureAction.UNDO,
            dispatcher.resolveAction(GestureInput.WRIST_TURN, isBack = true, defaultMapping, hideHardAndEasy = true),
        )
    }

    @Test
    fun hideHardAndEasyStrictlyFiltersAvailableActionsAndDispatch() {
        val backHidden = GestureAction.availableActions(isBack = true, hideHardAndEasy = true)
        assertFalse(GestureAction.HARD in backHidden)
        assertFalse(GestureAction.EASY in backHidden)
        assertTrue(GestureAction.GOOD in backHidden)
        assertTrue(GestureAction.AGAIN in backHidden)

        val backVisible = GestureAction.availableActions(isBack = true, hideHardAndEasy = false)
        assertTrue(GestureAction.HARD in backVisible)
        assertTrue(GestureAction.EASY in backVisible)

        val custom = GestureMappingConfig(
            backSinglePinch = GestureAction.EASY,
            backDoublePinch = GestureAction.HARD,
        )
        assertEquals(
            GestureAction.NONE,
            dispatcher.resolveAction(GestureInput.SINGLE_PINCH, isBack = true, custom, hideHardAndEasy = true),
        )
        assertEquals(
            GestureAction.NONE,
            dispatcher.resolveAction(GestureInput.DOUBLE_PINCH, isBack = true, custom, hideHardAndEasy = true),
        )
        assertEquals(
            GestureAction.EASY,
            dispatcher.resolveAction(GestureInput.SINGLE_PINCH, isBack = true, custom, hideHardAndEasy = false),
        )
        assertFalse(custom.isDoublePinchMapped(isBack = true, hideHardAndEasy = true))
        assertTrue(custom.isDoublePinchMapped(isBack = true, hideHardAndEasy = false))
    }
}
