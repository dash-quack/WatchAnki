package com.watchanki.wear.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.watchanki.wear.gesture.GestureAction
import com.watchanki.wear.gesture.HapticFeedbackHelper
import com.watchanki.wear.ui.theme.WatchAnkiColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

/**
 * Isolated gesture feedback overlay that collects [pendingFirstPinchFlow] locally so
 * pending-pinch state changes and rim flashes never recompose StudyScreen or RichCardRenderer.
 */
@Composable
fun StudyGestureFeedbackOverlay(
    pendingFirstPinchFlow: StateFlow<Boolean>,
    lastAction: GestureAction?,
    lastActionSeq: Int,
    hapticHelper: HapticFeedbackHelper,
    modifier: Modifier = Modifier,
) {
    val pendingFirstPinch by pendingFirstPinchFlow.collectAsStateWithLifecycle()

    LaunchedEffect(pendingFirstPinch) {
        if (pendingFirstPinch) hapticHelper.playPendingPinchCue()
    }

    GestureHaloOverlay(
        pendingFirstPinch = pendingFirstPinch,
        lastAction = lastAction,
        lastActionSeq = lastActionSeq,
        modifier = modifier,
    )
}

@Composable
fun GestureHaloOverlay(
    pendingFirstPinch: Boolean,
    lastAction: GestureAction?,
    lastActionSeq: Int,
    modifier: Modifier = Modifier,
) {
    var flashedColor by remember { mutableStateOf(Color.Transparent) }

    LaunchedEffect(lastActionSeq) {
        if (lastActionSeq == 0 || lastAction == null) return@LaunchedEffect
        flashedColor = when (lastAction) {
            GestureAction.GOOD -> WatchAnkiColors.SemanticGood
            GestureAction.AGAIN -> WatchAnkiColors.SemanticAgain
            GestureAction.HARD -> WatchAnkiColors.SemanticHard
            GestureAction.EASY -> WatchAnkiColors.SemanticEasy
            GestureAction.SHOW_ANSWER,
            GestureAction.UNDO,
            GestureAction.REPLAY_AUDIO,
            GestureAction.BURY,
            -> WatchAnkiColors.AccentPrimary
            GestureAction.NONE -> Color.Transparent
        }
        delay(320L)
        flashedColor = Color.Transparent
    }

    val targetColor = when {
        flashedColor != Color.Transparent -> flashedColor.copy(alpha = 0.85f)
        pendingFirstPinch -> WatchAnkiColors.AccentPrimary.copy(alpha = 0.55f)
        else -> Color.Transparent
    }

    val animatedColorState = animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 120),
        label = "gesture_halo",
    )

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val strokePx = 4.dp.toPx()
                val stroke = Stroke(width = strokePx)
                val radius = (size.minDimension - strokePx) / 2f
                onDrawBehind {
                    val color = animatedColorState.value
                    if (color.alpha > 0.01f) {
                        drawCircle(
                            color = color,
                            radius = radius,
                            style = stroke,
                        )
                    }
                }
            },
    )
}
