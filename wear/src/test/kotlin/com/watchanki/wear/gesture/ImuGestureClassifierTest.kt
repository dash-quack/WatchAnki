package com.watchanki.wear.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImuGestureClassifierTest {

    private fun msToNs(ms: Long): Long = ms * 1_000_000L

    @Test
    fun singlePinchOnFrontEmitsImmediatelyWithZeroDelay() {
        val classifier = ImuGestureClassifier(
            pinchThreshold = 2.6f,
            doublePinchWindowMs = 380L,
            doublePinchMapped = false,
        )

        assertNull(classifier.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
        classifier.onGyroscope(msToNs(10), 0.1f, 0.05f, 0.05f)
        val result = classifier.onLinearAcceleration(msToNs(20), 3.4f, 0.5f, 0.2f)

        assertEquals(GestureInput.SINGLE_PINCH, result)
        assertFalse(classifier.snapshot().pendingFirstPinch)
    }

    @Test
    fun singlePinchOnBackWaitsForDoublePinchWindow() {
        val classifier = ImuGestureClassifier(
            pinchThreshold = 2.6f,
            doublePinchWindowMs = 380L,
            doublePinchMapped = true,
        )

        assertNull(classifier.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
        classifier.onGyroscope(msToNs(10), 0.1f, 0.0f, 0.0f)

        // First impulse enters pending state.
        assertNull(classifier.onLinearAcceleration(msToNs(20), 3.5f, 0f, 0f))
        assertTrue(classifier.snapshot().pendingFirstPinch)

        // Not yet expired at 250 ms.
        assertNull(classifier.onTick(270))
        assertTrue(classifier.snapshot().pendingFirstPinch)

        // Expires at 400 ms (20 + 380).
        assertEquals(GestureInput.SINGLE_PINCH, classifier.onTick(400))
        assertFalse(classifier.snapshot().pendingFirstPinch)
    }

    @Test
    fun doublePinchOnBackEmitsDoublePinchWithoutFiringSingle() {
        val classifier = ImuGestureClassifier(
            pinchThreshold = 2.6f,
            doublePinchWindowMs = 380L,
            doublePinchMapped = true,
        )

        val emitted = mutableListOf<GestureInput>()
        fun accel(ms: Long, ax: Float, ay: Float = 0f, az: Float = 0f) {
            classifier.onLinearAcceleration(msToNs(ms), ax, ay, az)?.let(emitted::add)
        }

        accel(0, 0f)
        accel(20, 3.6f) // 1st pinch
        accel(40, 0f)   // return baseline (jerk > threshold but within minDoublePinchGapMs)
        accel(100, 0f)
        accel(260, 3.5f) // 2nd pinch 240ms after 1st
        classifier.onTick(800)?.let(emitted::add)

        assertEquals(listOf(GestureInput.DOUBLE_PINCH), emitted)
    }

    @Test
    fun wristTurnFlickAndReturnEmitsForLeftAndRightWrists() {
        // Left wrist: positive flick then negative return
        val left = ImuGestureClassifier(wristTurnThresholdRadS = 3.6f, wristSide = WristSide.LEFT)
        assertNull(left.onGyroscope(msToNs(100), 0f, 4.2f, 0f))
        assertEquals(GestureInput.WRIST_TURN, left.onGyroscope(msToNs(280), 0f, -2.8f, 0f))

        // Right wrist: mirrored negative flick then positive return
        val right = ImuGestureClassifier(wristTurnThresholdRadS = 3.6f, wristSide = WristSide.RIGHT)
        assertNull(right.onGyroscope(msToNs(100), 0f, -4.2f, 0f))
        assertEquals(GestureInput.WRIST_TURN, right.onGyroscope(msToNs(280), 0f, 2.8f, 0f))
    }

    @Test
    fun walkingAndMacroArmSwingDoNotFalseTrigger() {
        val classifier = ImuGestureClassifier(
            pinchThreshold = 2.6f,
            doublePinchWindowMs = 380L,
            wristTurnThresholdRadS = 3.6f,
            doublePinchMapped = true,
        )

        val emitted = mutableListOf<GestureInput>()
        for (i in 0..40) {
            val t = i * 25L
            val swing = if (i % 2 == 0) 3.0f else -3.0f
            classifier.onGyroscope(msToNs(t), 2.5f, 1.5f, 1.2f)?.let(emitted::add)
            classifier.onLinearAcceleration(msToNs(t + 5), swing, 1.0f, 0.5f)?.let(emitted::add)
        }
        classifier.onTick(2000)?.let(emitted::add)

        assertTrue("Expected no false triggers during macro arm swing, got $emitted", emitted.isEmpty())
    }

    @Test
    fun lightAmbientBumpDoesNotTriggerWithDefaultThreshold() {
        val classifier = ImuGestureClassifier(doublePinchMapped = false)

        assertNull(classifier.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
        classifier.onGyroscope(msToNs(10), 0.1f, 0.05f, 0.05f)
        // ~3.2 m/s² bump is below the 4.2f default threshold.
        assertNull(classifier.onLinearAcceleration(msToNs(20), 3.2f, 0f, 0f))
        assertNull(classifier.onTick(1000))
    }

    @Test
    fun wristRaiseStopDecelerationIsBlockedByMacroMotionHold() {
        val classifier = ImuGestureClassifier(doublePinchMapped = false)

        assertNull(classifier.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
        // Macro arm swing exceeds macroArmGyroGateRadS (1.35f).
        assertNull(classifier.onGyroscope(msToNs(50), 1.8f, 0.4f, 0.3f))
        // Gyro drops calm, then ~120 ms later an arm-stop deceleration jerk spike occurs.
        assertNull(classifier.onGyroscope(msToNs(150), 0.1f, 0.0f, 0.0f))
        assertNull(classifier.onLinearAcceleration(msToNs(170), 5.0f, 0f, 0f))
        assertNull(classifier.onTick(1000))
    }

    @Test
    fun requestSuppressionCancelsPendingPinchAndBlocksUntilWindowExpires() {
        val classifier = ImuGestureClassifier(
            pinchThreshold = 4.2f,
            doublePinchWindowMs = 380L,
            doublePinchMapped = true,
        )

        assertNull(classifier.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
        classifier.onGyroscope(msToNs(10), 0.05f, 0f, 0f)
        assertNull(classifier.onLinearAcceleration(msToNs(20), 5.0f, 0f, 0f))
        assertTrue(classifier.snapshot().pendingFirstPinch)

        // Screen touch suppression cancels pending pinch and suppresses impulses for 450 ms.
        classifier.requestSuppression(450L)
        assertFalse(classifier.snapshot().pendingFirstPinch)
        assertNull(classifier.onLinearAcceleration(msToNs(100), 0f, 0f, 0f))
        assertNull(classifier.onLinearAcceleration(msToNs(120), 6.0f, 0f, 0f))
        assertNull(classifier.onTick(540))

        // After suppression expires (100 + 450 = 550 ms), a genuine pinch triggers normally.
        assertNull(classifier.onLinearAcceleration(msToNs(600), 0f, 0f, 0f))
        assertNull(classifier.onLinearAcceleration(msToNs(620), 5.2f, 0f, 0f))
        assertTrue(classifier.snapshot().pendingFirstPinch)
        assertEquals(GestureInput.SINGLE_PINCH, classifier.onTick(1000))
    }

    @Test
    fun nonRollArmMovementDoesNotTriggerWristTurn() {
        val classifier = ImuGestureClassifier(
            wristTurnThresholdRadS = 5.2f,
            wristSide = WristSide.LEFT,
        )

        // High gy (5.5 rad/s), but dominant gx/gz pull rollDominance (~0.61) below 0.70.
        assertNull(classifier.onGyroscope(msToNs(100), 6.0f, 5.5f, 4.0f))
        assertNull(classifier.onGyroscope(msToNs(280), -5.5f, -4.5f, -3.5f))
        assertNull(classifier.onTick(1000))
    }

    @Test
    fun continuousAmbientVibrationSuppressesFalsePinchTriggers() {
        val classifier = ImuGestureClassifier(
            pinchThreshold = 4.2f,
            doublePinchMapped = false,
        )

        val emitted = mutableListOf<GestureInput>()
        // Sustained vibration around 3.0 m/s² raises ambientJerkEma near ~2.8-3.0 m/s².
        for (i in 0..30) {
            val t = i * 20L
            val v = if (i % 2 == 0) 1.5f else -1.5f
            classifier.onLinearAcceleration(msToNs(t), v, 0f, 0f)?.let(emitted::add)
        }
        // A spike slightly above pinchThreshold (4.4 m/s²) fails the ambient floor ratio check.
        classifier.onLinearAcceleration(msToNs(640), 2.9f, 0f, 0f)?.let(emitted::add)
        assertTrue("Expected ambient vibration to suppress false triggers, got $emitted", emitted.isEmpty())
    }

    @Test
    fun armDownGravityBlocksSingleAndDoublePinch() {
        for (gz in listOf(0f, -6f)) {
            val single = ImuGestureClassifier(
                pinchThreshold = 2.6f,
                doublePinchWindowMs = 380L,
                doublePinchMapped = false,
            )
            assertFalse(single.onGravity(gz))
            assertNull(single.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
            single.onGyroscope(msToNs(10), 0.05f, 0f, 0f)
            assertNull(single.onLinearAcceleration(msToNs(20), 4.0f, 0f, 0f))
            assertNull(single.onTick(600))
            assertFalse(single.snapshot().pendingFirstPinch)

            val dbl = ImuGestureClassifier(
                pinchThreshold = 2.6f,
                doublePinchWindowMs = 380L,
                doublePinchMapped = true,
            )
            assertFalse(dbl.onGravity(gz))
            assertNull(dbl.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
            assertNull(dbl.onLinearAcceleration(msToNs(20), 4.0f, 0f, 0f))
            assertNull(dbl.onLinearAcceleration(msToNs(40), 0f, 0f, 0f))
            assertNull(dbl.onLinearAcceleration(msToNs(100), 0f, 0f, 0f))
            assertNull(dbl.onLinearAcceleration(msToNs(260), 4.0f, 0f, 0f))
            assertNull(dbl.onTick(800))
            assertFalse(dbl.snapshot().pendingFirstPinch)
        }
    }

    @Test
    fun watchFaceUpGravityAllowsSingleAndDoublePinch() {
        val single = ImuGestureClassifier(
            pinchThreshold = 2.6f,
            doublePinchWindowMs = 380L,
            doublePinchMapped = false,
        )
        assertFalse(single.onGravity(7.5f))
        assertNull(single.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
        single.onGyroscope(msToNs(10), 0.05f, 0f, 0f)
        assertEquals(GestureInput.SINGLE_PINCH, single.onLinearAcceleration(msToNs(20), 3.6f, 0f, 0f))

        val dbl = ImuGestureClassifier(
            pinchThreshold = 2.6f,
            doublePinchWindowMs = 380L,
            doublePinchMapped = true,
        )
        assertFalse(dbl.onGravity(7.5f))
        val emitted = mutableListOf<GestureInput>()
        dbl.onLinearAcceleration(msToNs(0), 0f, 0f, 0f)?.let(emitted::add)
        dbl.onLinearAcceleration(msToNs(20), 3.6f, 0f, 0f)?.let(emitted::add)
        dbl.onLinearAcceleration(msToNs(40), 0f, 0f, 0f)?.let(emitted::add)
        dbl.onLinearAcceleration(msToNs(100), 0f, 0f, 0f)?.let(emitted::add)
        dbl.onLinearAcceleration(msToNs(260), 3.5f, 0f, 0f)?.let(emitted::add)
        dbl.onTick(800)?.let(emitted::add)
        assertEquals(listOf(GestureInput.DOUBLE_PINCH), emitted)
    }

    @Test
    fun droppingWristCancelsPendingPinchBeforeTimeout() {
        val classifier = ImuGestureClassifier(
            pinchThreshold = 2.6f,
            doublePinchWindowMs = 380L,
            doublePinchMapped = true,
        )
        assertFalse(classifier.onGravity(7.5f))
        assertNull(classifier.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
        assertNull(classifier.onLinearAcceleration(msToNs(20), 3.6f, 0f, 0f))
        assertTrue(classifier.snapshot().pendingFirstPinch)

        assertTrue(classifier.onGravity(1.0f))
        assertFalse(classifier.snapshot().pendingFirstPinch)
        assertNull(classifier.onTick(500))
    }

    @Test
    fun withoutGravitySamplesPinchDetectionRemainsPermissive() {
        val single = ImuGestureClassifier(
            pinchThreshold = 2.6f,
            doublePinchWindowMs = 380L,
            doublePinchMapped = false,
        )
        assertNull(single.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
        assertEquals(GestureInput.SINGLE_PINCH, single.onLinearAcceleration(msToNs(20), 3.6f, 0f, 0f))

        val dbl = ImuGestureClassifier(
            pinchThreshold = 2.6f,
            doublePinchWindowMs = 380L,
            doublePinchMapped = true,
        )
        assertNull(dbl.onLinearAcceleration(msToNs(0), 0f, 0f, 0f))
        assertNull(dbl.onLinearAcceleration(msToNs(20), 3.6f, 0f, 0f))
        assertNull(dbl.onLinearAcceleration(msToNs(40), 0f, 0f, 0f))
        assertNull(dbl.onLinearAcceleration(msToNs(100), 0f, 0f, 0f))
        assertEquals(GestureInput.DOUBLE_PINCH, dbl.onLinearAcceleration(msToNs(260), 3.5f, 0f, 0f))
    }
}
