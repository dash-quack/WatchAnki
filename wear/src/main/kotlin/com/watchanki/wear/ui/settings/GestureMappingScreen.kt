package com.watchanki.wear.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.watchanki.wear.gesture.GestureAction
import com.watchanki.wear.gesture.GestureInput
import com.watchanki.wear.gesture.GestureMappingConfig
import com.watchanki.wear.ui.theme.WatchAnkiColors

@Composable
fun GestureMappingScreen(
    mapping: GestureMappingConfig,
    hideHardAndEasy: Boolean,
    onUpdateMapping: (GestureMappingConfig) -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val frontOptions = GestureAction.availableActions(isBack = false, hideHardAndEasy = hideHardAndEasy)
    val backOptions = GestureAction.availableActions(isBack = true, hideHardAndEasy = hideHardAndEasy)

    fun cycle(current: GestureAction, options: List<GestureAction>): GestureAction {
        val idx = options.indexOf(current)
        return options[(idx + 1) % options.size]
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
            item(key = "header_front", contentType = "header") {
                ListHeader {
                    Text(
                        text = "Card Front",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = WatchAnkiColors.AccentPrimary,
                    )
                }
            }

            item(key = "front_single", contentType = "row") {
                MappingRow(
                    input = GestureInput.SINGLE_PINCH,
                    action = mapping.frontSinglePinch,
                    onClick = {
                        onUpdateMapping(mapping.copy(frontSinglePinch = cycle(mapping.frontSinglePinch, frontOptions)))
                    },
                )
            }
            item(key = "front_double", contentType = "row") {
                MappingRow(
                    input = GestureInput.DOUBLE_PINCH,
                    action = mapping.frontDoublePinch,
                    onClick = {
                        onUpdateMapping(mapping.copy(frontDoublePinch = cycle(mapping.frontDoublePinch, frontOptions)))
                    },
                )
            }
            item(key = "front_wrist", contentType = "row") {
                MappingRow(
                    input = GestureInput.WRIST_TURN,
                    action = mapping.frontWristTurn,
                    onClick = {
                        onUpdateMapping(mapping.copy(frontWristTurn = cycle(mapping.frontWristTurn, frontOptions)))
                    },
                )
            }

            item(key = "header_back", contentType = "header") {
                ListHeader {
                    Text(
                        text = "Card Back",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = WatchAnkiColors.SemanticGood,
                    )
                }
            }

            item(key = "back_single", contentType = "row") {
                MappingRow(
                    input = GestureInput.SINGLE_PINCH,
                    action = mapping.backSinglePinch,
                    onClick = {
                        onUpdateMapping(mapping.copy(backSinglePinch = cycle(mapping.backSinglePinch, backOptions)))
                    },
                )
            }
            item(key = "back_double", contentType = "row") {
                MappingRow(
                    input = GestureInput.DOUBLE_PINCH,
                    action = mapping.backDoublePinch,
                    onClick = {
                        onUpdateMapping(mapping.copy(backDoublePinch = cycle(mapping.backDoublePinch, backOptions)))
                    },
                )
            }
            item(key = "back_wrist", contentType = "row") {
                MappingRow(
                    input = GestureInput.WRIST_TURN,
                    action = mapping.backWristTurn,
                    onClick = {
                        onUpdateMapping(mapping.copy(backWristTurn = cycle(mapping.backWristTurn, backOptions)))
                    },
                )
            }
        }
    }
}

@Composable
private fun MappingRow(
    input: GestureInput,
    action: GestureAction,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = WatchAnkiColors.SurfaceCard,
            contentColor = WatchAnkiColors.TextPrimary,
        ),
        label = { Text(input.label, fontSize = 12.sp) },
        secondaryLabel = {
            Text(
                text = action.label,
                fontSize = 10.sp,
                color = WatchAnkiColors.AccentPrimary,
            )
        },
    )
}
