package com.watchanki.wear.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.watchanki.wear.data.prefs.AppSettings
import com.watchanki.wear.gesture.GestureTelemetry
import com.watchanki.wear.gesture.HapticFeedbackHelper
import com.watchanki.wear.gesture.PinchAndWristGestureEngine
import com.watchanki.wear.gesture.WristSide
import com.watchanki.wear.ui.theme.WatchAnkiColors
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

@Composable
fun GestureCalibrationScreen(
    settings: AppSettings,
    hapticHelper: HapticFeedbackHelper,
    onWristSideChange: (WristSide) -> Unit,
    onPinchThresholdChange: (Float) -> Unit,
    onDoublePinchWindowChange: (Long) -> Unit,
    onWristTurnThresholdChange: (Float) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = rememberTransformingLazyColumnState()

    val engine = remember(context) {
        PinchAndWristGestureEngine(context.applicationContext, emitTelemetry = true)
    }
    var lastHitLabel by remember { mutableStateOf("Try pinch or wrist turn") }

    LaunchedEffect(
        settings.pinchThreshold,
        settings.doublePinchWindowMs,
        settings.wristTurnThresholdRadS,
        settings.wristSide,
    ) {
        engine.configure(
            pinchThreshold = settings.pinchThreshold,
            doublePinchWindowMs = settings.doublePinchWindowMs,
            wristTurnThresholdRadS = settings.wristTurnThresholdRadS,
            wristSide = settings.wristSide,
            doublePinchMapped = true,
        )
    }

    DisposableEffect(lifecycleOwner, engine) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> engine.start()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> engine.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            engine.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            engine.stop()
        }
    }

    LaunchedEffect(engine) {
        engine.gestures.collect { input ->
            hapticHelper.playForGesture(input)
            lastHitLabel = "Detected: ${input.label}"
        }
    }

    ScreenScaffold(scrollState = listState) {
        TransformingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(WatchAnkiColors.SurfaceCanvas),
        ) {
            item(key = "header", contentType = "header") {
                ListHeader {
                    Text(
                        text = "Calibrate Gestures",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = WatchAnkiColors.TextPrimary,
                    )
                }
            }

            // Isolated live telemetry pad: high-frequency updates stay scoped here.
            item(key = "live_pad", contentType = "meter") {
                LiveCalibrationPad(
                    telemetryFlow = engine.telemetry,
                    lastHitLabel = lastHitLabel,
                    pinchThreshold = settings.pinchThreshold,
                    wristTurnThresholdRadS = settings.wristTurnThresholdRadS,
                )
            }

            item(key = "wrist_side", contentType = "button") {
                Button(
                    onClick = {
                        val next = if (settings.wristSide == WristSide.LEFT) WristSide.RIGHT else WristSide.LEFT
                        onWristSideChange(next)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WatchAnkiColors.SurfaceCard,
                        contentColor = WatchAnkiColors.TextPrimary,
                    ),
                    label = { Text("Wrist Side", fontSize = 12.sp) },
                    secondaryLabel = {
                        Text(settings.wristSide.label, fontSize = 10.sp, color = WatchAnkiColors.AccentPrimary)
                    },
                )
            }

            item(key = "pinch_threshold", contentType = "stepper") {
                StepperRow(
                    title = "Pinch Threshold",
                    valueLabel = String.format("%.1f m/s²", settings.pinchThreshold),
                    onMinus = { onPinchThresholdChange(settings.pinchThreshold - 0.3f) },
                    onPlus = { onPinchThresholdChange(settings.pinchThreshold + 0.3f) },
                )
            }

            item(key = "double_pinch_window", contentType = "stepper") {
                StepperRow(
                    title = "Double-Pinch Window",
                    valueLabel = "${settings.doublePinchWindowMs} ms",
                    onMinus = { onDoublePinchWindowChange(settings.doublePinchWindowMs - 30L) },
                    onPlus = { onDoublePinchWindowChange(settings.doublePinchWindowMs + 30L) },
                )
            }

            item(key = "wrist_turn_speed", contentType = "stepper") {
                StepperRow(
                    title = "Wrist Turn Speed",
                    valueLabel = String.format("%.1f rad/s", settings.wristTurnThresholdRadS),
                    onMinus = { onWristTurnThresholdChange(settings.wristTurnThresholdRadS - 0.4f) },
                    onPlus = { onWristTurnThresholdChange(settings.wristTurnThresholdRadS + 0.4f) },
                )
            }

            item(key = "reset_defaults", contentType = "button") {
                Button(
                    onClick = {
                        onPinchThresholdChange(4.2f)
                        onDoublePinchWindowChange(380L)
                        onWristTurnThresholdChange(5.2f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WatchAnkiColors.SurfaceSubtle,
                        contentColor = WatchAnkiColors.TextPrimary,
                    ),
                    label = {
                        Text(
                            text = "Reset Defaults",
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun LiveCalibrationPad(
    telemetryFlow: StateFlow<GestureTelemetry>,
    lastHitLabel: String,
    pinchThreshold: Float,
    wristTurnThresholdRadS: Float,
) {
    val telemetry by telemetryFlow.collectAsStateWithLifecycle()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (telemetry.pendingFirstPinch) {
                    WatchAnkiColors.AccentPrimary.copy(alpha = 0.25f)
                } else {
                    WatchAnkiColors.SurfaceCard
                },
            )
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (telemetry.pendingFirstPinch) "Pinch #1 — Waiting…" else lastHitLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = WatchAnkiColors.AccentPrimary,
                textAlign = TextAlign.Center,
            )
            SensorMeterBar(
                label = "Jerk",
                value = telemetry.jerkMagnitude,
                max = 9.0f,
                threshold = pinchThreshold,
                color = WatchAnkiColors.SemanticGood,
            )
            SensorMeterBar(
                label = "Roll",
                value = abs(telemetry.rollVelocityRadS),
                max = 10.0f,
                threshold = wristTurnThresholdRadS,
                color = WatchAnkiColors.SemanticHard,
            )
        }
    }
}

@Composable
private fun SensorMeterBar(
    label: String,
    value: Float,
    max: Float,
    threshold: Float,
    color: Color,
) {
    val fraction = (value / max).coerceIn(0f, 1f)
    val fillColor = if (value >= threshold) color else WatchAnkiColors.AccentPrimary
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            color = WatchAnkiColors.TextFurigana,
            modifier = Modifier.padding(end = 2.dp),
        )
        Spacer(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(WatchAnkiColors.SurfaceSubtle)
                .drawBehind {
                    if (fraction > 0f) {
                        drawRect(
                            color = fillColor,
                            size = Size(width = size.width * fraction, height = size.height),
                        )
                    }
                },
        )
    }
}

@Composable
private fun StepperRow(
    title: String,
    valueLabel: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(WatchAnkiColors.SurfaceCard)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, fontSize = 10.sp, color = WatchAnkiColors.TextFurigana)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onMinus,
                modifier = Modifier.height(32.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WatchAnkiColors.SurfaceSubtle,
                    contentColor = WatchAnkiColors.TextPrimary,
                ),
                label = { Text("-", fontSize = 14.sp, fontWeight = FontWeight.Bold) },
            )
            Text(valueLabel, fontSize = 11.sp, color = WatchAnkiColors.TextPrimary, fontWeight = FontWeight.Medium)
            Button(
                onClick = onPlus,
                modifier = Modifier.height(32.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WatchAnkiColors.SurfaceSubtle,
                    contentColor = WatchAnkiColors.TextPrimary,
                ),
                label = { Text("+", fontSize = 14.sp, fontWeight = FontWeight.Bold) },
            )
        }
    }
}
