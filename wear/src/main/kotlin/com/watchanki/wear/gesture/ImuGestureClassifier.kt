package com.watchanki.wear.gesture

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure Kotlin IMU signal-fusion classifier for Samsung Galaxy Watch 6 one-handed gestures.
 *
 * Detects:
 * - [GestureInput.SINGLE_PINCH] (tendon micro-impulse jerk + micro-gyro snap, gated by low macro arm swing)
 * - [GestureInput.DOUBLE_PINCH] (two impulses within `[minDoublePinchGapMs, doublePinchWindowMs]`)
 * - [GestureInput.WRIST_TURN] (forearm roll flick + return counter-rotation within `650 ms`)
 *
 * When [doublePinchMapped] is false (e.g., on the card Front), a single pinch emits immediately
 * with 0 ms delay.
 */
class ImuGestureClassifier(
    var pinchThreshold: Float = 4.2f,
    var doublePinchWindowMs: Long = 380L,
    var wristTurnThresholdRadS: Float = 5.2f,
    var wristSide: WristSide = WristSide.LEFT,
    var doublePinchMapped: Boolean = true,
) {
    var minDoublePinchGapMs: Long = 120L
    var macroArmGyroGateRadS: Float = 1.35f
    var pinchCooldownMs: Long = 750L
    var wristTurnCooldownMs: Long = 950L
    var wristReturnWindowMs: Long = 600L
    var macroMotionHoldMs: Long = 240L
    var ambientJerkFloorRatio: Float = 2.2f
    var minWristFlickElapsedMs: Long = 80L
    var wristReturnRatio: Float = 0.65f
    var wristRollDominanceMin: Float = 0.70f
    var wristReturnDominanceMin: Float = 0.65f
    var maxAccelGapMs: Long = 250L
    var minViewingGravityZ: Float = 4.5f
    var viewingPostureGateEnabled: Boolean = true

    private var hasPrevAccel = false
    private var prevAx = 0f
    private var prevAy = 0f
    private var prevAz = 0f
    private var lastAccelNs = 0L

    private var hasGravity = false
    private var lastGravityZ = 9.81f

    // Latest gyroscope snapshot (rad/s)
    private var gx = 0f
    private var gy = 0f
    private var gz = 0f
    private var smoothedGyroMag = 0f

    // Pending pinch state machine
    private var pendingFirstPinch = false
    private var firstPinchTimeMs = 0L

    // Wrist turn flick-and-return state machine
    private var wristPeakTimeMs = 0L
    private var wristPeakSign = 0f
    private var waitingWristReturn = false

    // Cooldown tracking
    private var cooldownUntilMs = 0L
    private var macroMotionHoldUntilMs = 0L
    private var ambientJerkEma = 0f
    private var pendingSuppressionMs = 0L
    private var lastJerk = 0f
    private var lastGyroMag = 0f
    private var lastRoll = 0f
    private var lastDetected: GestureInput? = null
    private var lastDetectedMs = 0L

    fun reset() {
        hasPrevAccel = false
        prevAx = 0f
        prevAy = 0f
        prevAz = 0f
        lastAccelNs = 0L
        hasGravity = false
        lastGravityZ = 9.81f
        gx = 0f
        gy = 0f
        gz = 0f
        smoothedGyroMag = 0f
        pendingFirstPinch = false
        firstPinchTimeMs = 0L
        wristPeakTimeMs = 0L
        wristPeakSign = 0f
        waitingWristReturn = false
        cooldownUntilMs = 0L
        macroMotionHoldUntilMs = 0L
        ambientJerkEma = 0f
        pendingSuppressionMs = 0L
        lastJerk = 0f
        lastGyroMag = 0f
        lastRoll = 0f
    }

    /**
     * Suppresses gesture detection for [durationMs] starting at the next sensor event timestamp
     * (avoiding clock-epoch mismatch between `SystemClock` and `SensorEvent.timestamp`).
     */
    fun requestSuppression(durationMs: Long) {
        pendingFirstPinch = false
        waitingWristReturn = false
        pendingSuppressionMs = maxOf(pendingSuppressionMs, durationMs)
    }

    fun snapshot(): GestureTelemetry = GestureTelemetry(
        jerkMagnitude = lastJerk,
        gyroMagnitude = lastGyroMag,
        rollVelocityRadS = lastRoll,
        pendingFirstPinch = pendingFirstPinch,
        lastDetectedGesture = lastDetected,
        lastDetectedTimestampMs = lastDetectedMs,
    )

    /**
     * Updates the latest gravity Z component (positive when watch face points upward).
     * Returns `true` if dropping out of viewing posture cancelled a pending first pinch.
     */
    fun onGravity(gz: Float): Boolean {
        hasGravity = true
        lastGravityZ = gz
        if (pendingFirstPinch && !isViewingPosture()) {
            pendingFirstPinch = false
            return true
        }
        return false
    }

    fun onGyroscope(timestampNs: Long, gx: Float, gy: Float, gz: Float): GestureInput? {
        val nowMs = timestampNs / 1_000_000L
        if (pendingSuppressionMs > 0L) {
            cooldownUntilMs = maxOf(cooldownUntilMs, nowMs + pendingSuppressionMs)
            pendingSuppressionMs = 0L
        }
        this.gx = gx
        this.gy = gy
        this.gz = gz

        val gyroMag = sqrt(gx * gx + gy * gy + gz * gz)
        smoothedGyroMag = smoothedGyroMag * 0.7f + gyroMag * 0.3f
        val roll = gy * wristSide.rollSign

        lastGyroMag = gyroMag
        lastRoll = roll

        if (gyroMag >= macroArmGyroGateRadS || smoothedGyroMag >= macroArmGyroGateRadS * 0.85f) {
            macroMotionHoldUntilMs = maxOf(macroMotionHoldUntilMs, nowMs + macroMotionHoldMs)
            pendingFirstPinch = false
        }

        if (nowMs < cooldownUntilMs) return null

        // Check pending pinch timeout before evaluating new wrist turn.
        val pendingEmission = checkPendingTimeout(nowMs)
        if (pendingEmission != null) return pendingEmission

        val absRoll = abs(roll)
        val rollDominance = if (gyroMag > 0.001f) absRoll / gyroMag else 0f
        if (!waitingWristReturn) {
            if (absRoll >= wristTurnThresholdRadS && rollDominance >= wristRollDominanceMin) {
                waitingWristReturn = true
                wristPeakSign = if (roll >= 0f) 1f else -1f
                wristPeakTimeMs = nowMs
                // Cancel any accidental pinch candidate started during a wrist flick.
                pendingFirstPinch = false
            }
        } else {
            val elapsed = nowMs - wristPeakTimeMs
            if (elapsed > wristReturnWindowMs) {
                waitingWristReturn = false
            } else {
                val returnThreshold = wristTurnThresholdRadS * wristReturnRatio
                val oppositeDirection = (roll * wristPeakSign) < 0f
                if (oppositeDirection &&
                    absRoll >= returnThreshold &&
                    rollDominance >= wristReturnDominanceMin &&
                    elapsed >= minWristFlickElapsedMs
                ) {
                    waitingWristReturn = false
                    pendingFirstPinch = false
                    return emit(GestureInput.WRIST_TURN, nowMs, wristTurnCooldownMs)
                }
            }
        }

        return null
    }

    fun onLinearAcceleration(timestampNs: Long, ax: Float, ay: Float, az: Float): GestureInput? {
        val nowMs = timestampNs / 1_000_000L
        if (pendingSuppressionMs > 0L) {
            cooldownUntilMs = maxOf(cooldownUntilMs, nowMs + pendingSuppressionMs)
            pendingSuppressionMs = 0L
        }
        if (!hasPrevAccel || (timestampNs - lastAccelNs) / 1_000_000L > maxAccelGapMs) {
            hasPrevAccel = true
            prevAx = ax
            prevAy = ay
            prevAz = az
            lastAccelNs = timestampNs
            return checkPendingTimeout(nowMs)
        }

        val dx = ax - prevAx
        val dy = ay - prevAy
        val dz = az - prevAz
        prevAx = ax
        prevAy = ay
        prevAz = az
        lastAccelNs = timestampNs

        val jerk = sqrt(dx * dx + dy * dy + dz * dz)
        lastJerk = jerk
        val currentFloor = ambientJerkEma
        ambientJerkEma = ambientJerkEma * 0.88f + minOf(jerk, pinchThreshold) * 0.12f

        if (nowMs < cooldownUntilMs) return null

        // Expire pending first pinch if window elapsed.
        val pendingEmission = checkPendingTimeout(nowMs)
        if (pendingEmission != null) return pendingEmission

        if (!isViewingPosture()) {
            pendingFirstPinch = false
            return null
        }

        // Ignore impulses during an active wrist flick, macro motion hold, or heavy arm swing.
        // Gate on both instantaneous and smoothed gyro so sudden swings are rejected on sample #1.
        if (waitingWristReturn) return null
        if (nowMs < macroMotionHoldUntilMs) return null
        if (lastGyroMag >= macroArmGyroGateRadS || smoothedGyroMag >= macroArmGyroGateRadS) return null

        // Pinch signature: crisp tendon jerk exceeding both the absolute threshold and the
        // ambient vibration floor.
        if (jerk < pinchThreshold || jerk < currentFloor * ambientJerkFloorRatio) return null

        if (!pendingFirstPinch) {
            if (!doublePinchMapped) {
                // Fast-path: 0 ms latency when Double Pinch is unassigned (e.g., Card Front).
                return emit(GestureInput.SINGLE_PINCH, nowMs, pinchCooldownMs)
            }
            pendingFirstPinch = true
            firstPinchTimeMs = nowMs
            return null
        } else {
            val gapMs = nowMs - firstPinchTimeMs
            if (gapMs < minDoublePinchGapMs) {
                // Same physical pinch ring-down; ignore.
                return null
            }
            if (gapMs <= doublePinchWindowMs) {
                pendingFirstPinch = false
                return emit(GestureInput.DOUBLE_PINCH, nowMs, pinchCooldownMs)
            } else {
                // Window expired: emit pending single pinch and treat this as a fresh candidate?
                // Emitting single pinch and cooling down keeps rating predictable.
                pendingFirstPinch = false
                return emit(GestureInput.SINGLE_PINCH, nowMs, pinchCooldownMs)
            }
        }
    }

    /**
     * Advances timers so a pending [GestureInput.SINGLE_PINCH] fires promptly once
     * [doublePinchWindowMs] elapses even if no further sensor samples arrive.
     */
    fun onTick(nowMs: Long): GestureInput? {
        if (waitingWristReturn && nowMs - wristPeakTimeMs > wristReturnWindowMs) {
            waitingWristReturn = false
        }
        return checkPendingTimeout(nowMs)
    }

    fun pendingRemainingMs(nowMs: Long): Long {
        if (!pendingFirstPinch) return 0L
        return (doublePinchWindowMs - (nowMs - firstPinchTimeMs)).coerceAtLeast(0L)
    }

    private fun isViewingPosture(): Boolean =
        !viewingPostureGateEnabled || !hasGravity || lastGravityZ >= minViewingGravityZ

    private fun checkPendingTimeout(nowMs: Long): GestureInput? {
        if (!pendingFirstPinch) return null
        if (!isViewingPosture()) {
            pendingFirstPinch = false
            return null
        }
        if ((nowMs - firstPinchTimeMs) >= doublePinchWindowMs) {
            pendingFirstPinch = false
            return emit(GestureInput.SINGLE_PINCH, nowMs, pinchCooldownMs)
        }
        return null
    }

    private fun emit(gesture: GestureInput, nowMs: Long, cooldownMs: Long): GestureInput {
        cooldownUntilMs = nowMs + cooldownMs
        lastDetected = gesture
        lastDetectedMs = nowMs
        return gesture
    }
}
