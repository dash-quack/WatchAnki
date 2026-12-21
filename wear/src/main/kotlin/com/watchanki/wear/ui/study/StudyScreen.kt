package com.watchanki.wear.ui.study

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButton
import androidx.wear.compose.material3.Text
import com.watchanki.wear.audio.CardAudioPlayer
import com.watchanki.wear.gesture.GestureInput
import com.watchanki.wear.gesture.HapticFeedbackHelper
import com.watchanki.wear.gesture.PinchAndWristGestureEngine
import com.watchanki.wear.gesture.watchOneHandedAction
import com.watchanki.wear.ui.components.RatingBar
import com.watchanki.wear.ui.components.RichCardRenderer
import com.watchanki.wear.ui.components.StudyGestureFeedbackOverlay
import com.watchanki.wear.ui.components.WatchAnkiIcons
import com.watchanki.wear.ui.theme.WatchAnkiColors
import com.watchanki.wear.widget.WidgetRefreshHelper
import java.io.File

@Immutable
private data class StudyLayoutMetrics(
    val topBarTop: Dp,
    val topBarHorizontal: Dp,
    val cardHorizontal: Dp,
    val bottomActionBottom: Dp,
    val bottomActionHorizontal: Dp,
    val fourButtonBottom: Dp,
    val fourButtonTopRowHorizontal: Dp,
    val fourButtonBottomRowHorizontal: Dp,
    val emptyStateHorizontal: Dp,
    val maxImageHeight: Dp,
)

private fun computeStudyLayoutMetrics(
    isRound: Boolean,
    screenWidthDp: Int,
    screenHeightDp: Int,
): StudyLayoutMetrics {
    if (!isRound) {
        return StudyLayoutMetrics(
            topBarTop = 8.dp,
            topBarHorizontal = 10.dp,
            cardHorizontal = 10.dp,
            bottomActionBottom = 8.dp,
            bottomActionHorizontal = 10.dp,
            fourButtonBottom = 8.dp,
            fourButtonTopRowHorizontal = 10.dp,
            fourButtonBottomRowHorizontal = 10.dp,
            emptyStateHorizontal = 16.dp,
            maxImageHeight = 120.dp,
        )
    }
    val d = minOf(screenWidthDp, screenHeightDp)
    return StudyLayoutMetrics(
        topBarTop = (d * 0.08f).dp.coerceAtLeast(12.dp),
        topBarHorizontal = (d * 0.225f).dp,
        cardHorizontal = (d * 0.11f).dp,
        bottomActionBottom = (d * 0.09f).dp.coerceAtLeast(14.dp),
        bottomActionHorizontal = (d * 0.185f).dp,
        fourButtonBottom = (d * 0.08f).dp.coerceAtLeast(12.dp),
        fourButtonTopRowHorizontal = (d * 0.12f).dp,
        fourButtonBottomRowHorizontal = (d * 0.22f).dp,
        emptyStateHorizontal = (d * 0.14f).dp,
        maxImageHeight = (d * 0.42f).dp.coerceIn(72.dp, 120.dp),
    )
}

@Composable
fun StudyScreen(
    state: StudyUiState,
    resolveMediaFile: (String) -> File?,
    hapticHelper: HapticFeedbackHelper,
    onShowAnswer: () -> Unit,
    onRate: (Int) -> Unit,
    onUndo: () -> Unit,
    onGestureInput: (GestureInput, () -> Unit) -> Unit,
    onBackToDecks: () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val metrics = remember(
        configuration.isScreenRound,
        configuration.screenWidthDp,
        configuration.screenHeightDp,
    ) {
        computeStudyLayoutMetrics(
            isRound = configuration.isScreenRound,
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }

    val audioPlayer = remember(context) {
        CardAudioPlayer(context = context.applicationContext, resolveMedia = resolveMediaFile)
    }
    val gestureEngine = remember(context) {
        PinchAndWristGestureEngine(context.applicationContext, emitTelemetry = false)
    }

    val keepScreenOnActive = state.settings.keepScreenOnStudying && !state.isLoading && state.card != null
    DisposableEffect(keepScreenOnActive) {
        val window = (context as? Activity)?.window
        if (keepScreenOnActive) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(audioPlayer) {
        onDispose { audioPlayer.release() }
    }

    LaunchedEffect(
        state.settings.pinchThreshold,
        state.settings.doublePinchWindowMs,
        state.settings.wristTurnThresholdRadS,
        state.settings.wristSide,
        state.settings.gestureMapping,
        state.settings.hideHardAndEasy,
        state.isBackVisible,
    ) {
        gestureEngine.configure(
            pinchThreshold = state.settings.pinchThreshold,
            doublePinchWindowMs = state.settings.doublePinchWindowMs,
            wristTurnThresholdRadS = state.settings.wristTurnThresholdRadS,
            wristSide = state.settings.wristSide,
            doublePinchMapped = state.settings.gestureMapping.isDoublePinchMapped(
                isBack = state.isBackVisible,
                hideHardAndEasy = state.settings.hideHardAndEasy,
            ),
        )
    }

    // Lifecycle-scoped sensor registration + flush debounced Tile/Complication updates on exit.
    DisposableEffect(lifecycleOwner, gestureEngine, state.settings.imuGesturesEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (state.settings.imuGesturesEnabled) gestureEngine.start()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    gestureEngine.stop()
                    WidgetRefreshHelper.flushIfPending(context)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (state.settings.imuGesturesEnabled &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            gestureEngine.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            gestureEngine.stop()
            WidgetRefreshHelper.flushIfPending(context)
        }
    }

    val latestState by rememberUpdatedState(state)
    val latestOnGestureInput by rememberUpdatedState(onGestureInput)
    val replayCurrentAudio = remember(audioPlayer) {
        {
            val s = latestState
            val activeContent = if (s.isBackVisible) s.parsedBack else s.parsedFront
            activeContent?.audioFiles?.let { refs ->
                if (refs.isNotEmpty()) audioPlayer.playAll(refs)
            }
            Unit
        }
    }

    LaunchedEffect(gestureEngine) {
        gestureEngine.gestures.collect { input ->
            hapticHelper.playForGesture(input)
            latestOnGestureInput(input, replayCurrentAudio)
        }
    }

    LaunchedEffect(state.autoPlayTriggerSeq, state.card?.cardId, state.isBackVisible) {
        if (!state.isBackVisible) {
            scrollState.scrollTo(0)
            if (state.settings.autoPlayAudioFront) {
                state.parsedFront?.audioFiles?.let { if (it.isNotEmpty()) audioPlayer.playAll(it) }
            }
        } else if (state.settings.autoPlayAudioBack) {
            state.parsedBack?.audioFiles?.let { if (it.isNotEmpty()) audioPlayer.playAll(it) }
        }
    }

    LaunchedEffect(state.card?.cardId, state.isLoading) {
        if (!state.isLoading && state.card != null) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WatchAnkiColors.SurfaceCanvas)
            .pointerInput(gestureEngine) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed }) {
                            gestureEngine.notifyScreenTouch()
                        }
                    }
                }
            },
    ) {
        when {
            state.isLoading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }

            state.card == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = metrics.emptyStateHorizontal,
                            vertical = metrics.emptyStateHorizontal,
                        ),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = WatchAnkiIcons.CheckCircle,
                        contentDescription = "Done",
                        tint = WatchAnkiColors.SemanticGood,
                        modifier = Modifier.size(34.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "All caught up!",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WatchAnkiColors.TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onBackToDecks,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WatchAnkiColors.SurfaceCard,
                            contentColor = WatchAnkiColors.AccentPrimary,
                        ),
                        label = { Text("Back to Decks", fontSize = 12.sp) },
                    )
                }
            }

            else -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = metrics.topBarTop,
                                start = metrics.topBarHorizontal,
                                end = metrics.topBarHorizontal,
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onUndo,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = WatchAnkiIcons.Undo,
                                contentDescription = "Undo",
                                tint = WatchAnkiColors.TextFurigana,
                                modifier = Modifier.size(15.dp),
                            )
                        }

                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val d = state.deck
                            if (d != null) {
                                Text(
                                    text = "${d.newCount}",
                                    fontSize = 9.5.sp,
                                    color = WatchAnkiColors.AccentPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Text(
                                    text = "${d.learnCount}",
                                    fontSize = 9.5.sp,
                                    color = WatchAnkiColors.SemanticAgain,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Text(
                                    text = "${d.reviewCount}",
                                    fontSize = 9.5.sp,
                                    color = WatchAnkiColors.SemanticGood,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            } else {
                                Text(
                                    text = if (state.isBackVisible) "Answer" else "Question",
                                    fontSize = 9.5.sp,
                                    color = WatchAnkiColors.TextFurigana,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        IconButton(
                            onClick = replayCurrentAudio,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = WatchAnkiIcons.VolumeUp,
                                contentDescription = "Replay Audio",
                                tint = WatchAnkiColors.TextFurigana,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .rotaryScrollable(
                                behavior = RotaryScrollableDefaults.behavior(scrollableState = scrollState),
                                focusRequester = focusRequester,
                            )
                            .focusRequester(focusRequester)
                            .focusable()
                            .verticalScroll(scrollState)
                            .padding(horizontal = metrics.cardHorizontal, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        state.parsedFront?.let { front ->
                            RichCardRenderer(
                                content = front,
                                resolvedImages = state.resolvedImages,
                                resolveMediaFile = resolveMediaFile,
                                playingLabelFlow = audioPlayer.playingLabel,
                                onPlayAudio = { audioPlayer.playSingle(it) },
                                maxImageHeight = metrics.maxImageHeight,
                            )
                        }

                        if (state.isBackVisible) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(1.dp)
                                    .background(WatchAnkiColors.SurfaceSubtle),
                            )
                            Spacer(Modifier.height(8.dp))
                            state.parsedBack?.let { back ->
                                RichCardRenderer(
                                    content = back,
                                    resolvedImages = state.resolvedImages,
                                    resolveMediaFile = resolveMediaFile,
                                    playingLabelFlow = audioPlayer.playingLabel,
                                    onPlayAudio = { audioPlayer.playSingle(it) },
                                    maxImageHeight = metrics.maxImageHeight,
                                )
                            }
                        }

                        state.statusMessage?.let { msg ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = msg,
                                fontSize = 9.sp,
                                color = WatchAnkiColors.TextFurigana,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    if (!state.isBackVisible) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = metrics.bottomActionHorizontal,
                                    end = metrics.bottomActionHorizontal,
                                    top = 4.dp,
                                    bottom = metrics.bottomActionBottom,
                                ),
                        ) {
                            Button(
                                onClick = onShowAnswer,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .watchOneHandedAction(
                                        label = "Show Answer",
                                        enabled = state.settings.wearOsNativeGesturesEnabled,
                                        onAction = onShowAnswer,
                                        secondaryUndoLabel = "Undo",
                                        onSecondaryUndo = onUndo,
                                    ),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = WatchAnkiColors.AccentPrimary,
                                    contentColor = WatchAnkiColors.SurfaceCanvas,
                                ),
                                label = {
                                    Text(
                                        text = "Show Answer",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth(),
                                        textAlign = TextAlign.Center,
                                    )
                                },
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    top = 4.dp,
                                    bottom = if (state.settings.hideHardAndEasy) {
                                        metrics.bottomActionBottom
                                    } else {
                                        metrics.fourButtonBottom
                                    },
                                ),
                        ) {
                            RatingBar(
                                intervals = state.card.intervalLabels,
                                hideHardAndEasy = state.settings.hideHardAndEasy,
                                onRate = onRate,
                                twoButtonHorizontalPadding = metrics.bottomActionHorizontal,
                                fourButtonTopRowHorizontalPadding = metrics.fourButtonTopRowHorizontal,
                                fourButtonBottomRowHorizontalPadding = metrics.fourButtonBottomRowHorizontal,
                                modifier = Modifier.watchOneHandedAction(
                                    label = "Good",
                                    enabled = state.settings.wearOsNativeGesturesEnabled,
                                    onAction = { onRate(3) },
                                    secondaryUndoLabel = "Undo",
                                    onSecondaryUndo = onUndo,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Isolated rim feedback overlay (collects pendingFirstPinch without recomposing StudyScreen)
        StudyGestureFeedbackOverlay(
            pendingFirstPinchFlow = gestureEngine.pendingFirstPinch,
            lastAction = state.lastGestureAction,
            lastActionSeq = state.lastGestureActionSeq,
            hapticHelper = hapticHelper,
        )
    }
}
