package com.watchanki.wear.gesture

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Lifecycle-aware IMU gesture engine for Samsung Galaxy Watch 6.
 *
 * Optimizations:
 * - Delivers sensor callbacks on a dedicated background [HandlerThread] (zero main-thread flood).
 * - Samples at 50 Hz (`SAMPLING_PERIOD_US = 20_000`) instead of `SENSOR_DELAY_FASTEST`.
 * - Replaces continuous 20 ms polling with an event-driven one-shot timeout runnable posted only
 *   while a first pinch is waiting for a potential double pinch.
 * - Only snapshots and emits [telemetry] when [emitTelemetry] is true (calibration screen),
 *   keeping StudyScreen free of high-frequency recompositions.
 */
class PinchAndWristGestureEngine(
    context: Context,
    private val emitTelemetry: Boolean = false,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val linearAccel: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val gyroscope: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val gravity: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)

    private val classifier = ImuGestureClassifier()
    private val classifierLock = Any()

    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null
    private var registered = false
    private var pendingTimeoutScheduled = false
    @Volatile
    private var lastTouchNotifyUptimeMs = 0L

    private var lastTelemetryPushMs = 0L
    private var lastTelemetryJerk = 0f
    private var lastTelemetryRoll = 0f
    private var lastTelemetryPending = false
    private var lastTelemetryDetectedMs = 0L

    private val _gestures = MutableSharedFlow<GestureInput>(extraBufferCapacity = 8)
    val gestures: SharedFlow<GestureInput> = _gestures.asSharedFlow()

    private val _pendingFirstPinch = MutableStateFlow(false)
    val pendingFirstPinch: StateFlow<Boolean> = _pendingFirstPinch.asStateFlow()

    private val _telemetry = MutableStateFlow(GestureTelemetry())
    val telemetry: StateFlow<GestureTelemetry> = _telemetry.asStateFlow()

    private val timeoutRunnable = Runnable {
        val nowMs = SystemClock.elapsedRealtimeNanos() / 1_000_000L
        var emitted: GestureInput?
        var remainingMs: Long
        var pending: Boolean
        synchronized(classifierLock) {
            pendingTimeoutScheduled = false
            if (!registered) return@Runnable
            emitted = classifier.onTick(nowMs)
            remainingMs = classifier.pendingRemainingMs(nowMs)
            pending = remainingMs > 0L
        }
        if (pending) {
            scheduleTimeout(remainingMs + TIMEOUT_SLACK_MS)
        }
        if (_pendingFirstPinch.value != pending) {
            _pendingFirstPinch.value = pending
        }
        if (emitted != null) {
            _gestures.tryEmit(emitted!!)
            pushTelemetryIfEnabled(nowMs, force = true)
        } else {
            pushTelemetryIfEnabled(nowMs, force = false)
        }
    }

    val hasRequiredSensors: Boolean
        get() = linearAccel != null && gyroscope != null

    fun configure(
        pinchThreshold: Float,
        doublePinchWindowMs: Long,
        wristTurnThresholdRadS: Float,
        wristSide: WristSide,
        doublePinchMapped: Boolean,
    ) {
        synchronized(classifierLock) {
            classifier.pinchThreshold = pinchThreshold
            classifier.doublePinchWindowMs = doublePinchWindowMs
            classifier.wristTurnThresholdRadS = wristTurnThresholdRadS
            classifier.wristSide = wristSide
            classifier.doublePinchMapped = doublePinchMapped
        }
    }

    fun start() {
        synchronized(classifierLock) {
            if (registered) return
            classifier.reset()
            classifier.requestSuppression(STARTUP_GRACE_MS)
            pendingTimeoutScheduled = false
            registered = true
        }
        val thread = HandlerThread("WatchAnki-IMU", Process.THREAD_PRIORITY_MORE_FAVORABLE).apply { start() }
        val handler = Handler(thread.looper)
        sensorThread = thread
        sensorHandler = handler
        linearAccel?.let { registerSensorSafe(it, handler) }
        gyroscope?.let { registerSensorSafe(it, handler) }
        gravity?.let {
            registerSensorSafe(
                sensor = it,
                handler = handler,
                samplingPeriodUs = GRAVITY_SAMPLING_PERIOD_US,
                fallbackDelay = SensorManager.SENSOR_DELAY_UI,
            )
        }
    }

    /**
     * Suppresses false gesture triggers caused by tapping or scrolling the watch screen.
     */
    fun notifyScreenTouch() {
        val uptime = SystemClock.uptimeMillis()
        if (uptime - lastTouchNotifyUptimeMs < TOUCH_NOTIFY_DEBOUNCE_MS) return
        lastTouchNotifyUptimeMs = uptime

        var handlerToCancel: Handler? = null
        synchronized(classifierLock) {
            if (!registered) return
            classifier.requestSuppression(TOUCH_SUPPRESSION_MS)
            if (pendingTimeoutScheduled) {
                pendingTimeoutScheduled = false
                handlerToCancel = sensorHandler
            }
        }
        handlerToCancel?.removeCallbacks(timeoutRunnable)
        if (_pendingFirstPinch.value) {
            _pendingFirstPinch.value = false
        }
    }

    fun stop() {
        val handlerToStop: Handler?
        val threadToStop: HandlerThread?
        synchronized(classifierLock) {
            if (!registered) return
            registered = false
            pendingTimeoutScheduled = false
            handlerToStop = sensorHandler
            threadToStop = sensorThread
            sensorHandler = null
            sensorThread = null
            classifier.reset()
        }
        handlerToStop?.removeCallbacksAndMessages(null)
        sensorManager.unregisterListener(this)
        threadToStop?.quitSafely()
        lastTelemetryJerk = 0f
        lastTelemetryRoll = 0f
        lastTelemetryPending = false
        lastTelemetryDetectedMs = 0L
        lastTelemetryPushMs = 0L
        if (_pendingFirstPinch.value) {
            _pendingFirstPinch.value = false
        }
        if (emitTelemetry) {
            _telemetry.value = GestureTelemetry()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val nowMs = event.timestamp / 1_000_000L
        var emitted: GestureInput?
        var remainingMs: Long
        var shouldScheduleTimeout = false
        var shouldCancelTimeout = false

        synchronized(classifierLock) {
            if (!registered) return
            emitted = when (event.sensor.type) {
                Sensor.TYPE_LINEAR_ACCELERATION -> {
                    classifier.onLinearAcceleration(event.timestamp, event.values[0], event.values[1], event.values[2])
                }
                Sensor.TYPE_GYROSCOPE -> {
                    classifier.onGyroscope(event.timestamp, event.values[0], event.values[1], event.values[2])
                }
                Sensor.TYPE_GRAVITY -> {
                    classifier.onGravity(event.values[2])
                    null
                }
                else -> null
            }
            remainingMs = classifier.pendingRemainingMs(nowMs)
            if (remainingMs > 0L && !pendingTimeoutScheduled) {
                pendingTimeoutScheduled = true
                shouldScheduleTimeout = true
            } else if (remainingMs == 0L && pendingTimeoutScheduled) {
                pendingTimeoutScheduled = false
                shouldCancelTimeout = true
            }
        }

        if (shouldScheduleTimeout) {
            sensorHandler?.postDelayed(timeoutRunnable, remainingMs + TIMEOUT_SLACK_MS)
        } else if (shouldCancelTimeout) {
            sensorHandler?.removeCallbacks(timeoutRunnable)
        }

        val pending = remainingMs > 0L
        if (_pendingFirstPinch.value != pending) {
            _pendingFirstPinch.value = pending
        }

        if (emitted != null) {
            _gestures.tryEmit(emitted!!)
            pushTelemetryIfEnabled(nowMs, force = true)
        } else {
            pushTelemetryIfEnabled(nowMs, force = false)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun scheduleTimeout(delayMs: Long) {
        val handler: Handler?
        synchronized(classifierLock) {
            if (!registered || pendingTimeoutScheduled) return
            pendingTimeoutScheduled = true
            handler = sensorHandler
        }
        handler?.postDelayed(timeoutRunnable, delayMs)
    }

    private fun registerSensorSafe(
        sensor: Sensor,
        handler: Handler,
        samplingPeriodUs: Int = SAMPLING_PERIOD_US,
        fallbackDelay: Int = SensorManager.SENSOR_DELAY_GAME,
    ) {
        try {
            sensorManager.registerListener(this, sensor, samplingPeriodUs, 0, handler)
        } catch (_: SecurityException) {
            sensorManager.registerListener(this, sensor, fallbackDelay, 0, handler)
        }
    }

    private fun pushTelemetryIfEnabled(nowMs: Long, force: Boolean) {
        if (!emitTelemetry) return
        if (!force && nowMs - lastTelemetryPushMs < TELEMETRY_INTERVAL_MS) return

        val snap = synchronized(classifierLock) { classifier.snapshot() }
        val changed = force ||
            snap.pendingFirstPinch != lastTelemetryPending ||
            snap.lastDetectedTimestampMs != lastTelemetryDetectedMs ||
            abs(snap.jerkMagnitude - lastTelemetryJerk) >= TELEMETRY_EPSILON ||
            abs(snap.rollVelocityRadS - lastTelemetryRoll) >= TELEMETRY_EPSILON
        if (!changed) return

        lastTelemetryPushMs = nowMs
        lastTelemetryJerk = snap.jerkMagnitude
        lastTelemetryRoll = snap.rollVelocityRadS
        lastTelemetryPending = snap.pendingFirstPinch
        lastTelemetryDetectedMs = snap.lastDetectedTimestampMs
        _telemetry.value = snap
    }

    private companion object {
        const val SAMPLING_PERIOD_US = 20_000 // 50 Hz (matches SENSOR_DELAY_GAME)
        const val GRAVITY_SAMPLING_PERIOD_US = 100_000 // 10 Hz
        const val TIMEOUT_SLACK_MS = 5L
        const val TELEMETRY_INTERVAL_MS = 66L // ~15 fps max on calibration screen
        const val TELEMETRY_EPSILON = 0.05f
        const val STARTUP_GRACE_MS = 450L
        const val TOUCH_SUPPRESSION_MS = 450L
        const val TOUCH_NOTIFY_DEBOUNCE_MS = 80L
    }
}
