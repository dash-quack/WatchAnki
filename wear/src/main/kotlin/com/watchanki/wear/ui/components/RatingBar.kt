package com.watchanki.wear.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Text
import com.watchanki.shared.model.RatingIntervals
import com.watchanki.wear.ui.theme.WatchAnkiColors

/**
 * Focused rating bar for Galaxy Watch 6:
 * - When [hideHardAndEasy] is true (default), ONLY **Again** and **Good** are composed.
 *   Hard and Easy composables are NOT added to the composition tree at all.
 * - When [hideHardAndEasy] is false, renders a 2x2 trapezoid grid shaped to fit a circular rim.
 */
@Composable
fun RatingBar(
    intervals: RatingIntervals,
    hideHardAndEasy: Boolean,
    onRate: (ease: Int) -> Unit,
    modifier: Modifier = Modifier,
    twoButtonHorizontalPadding: Dp = 0.dp,
    fourButtonTopRowHorizontalPadding: Dp = 0.dp,
    fourButtonBottomRowHorizontalPadding: Dp = 0.dp,
) {
    if (hideHardAndEasy) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = twoButtonHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RatingPillButton(
                label = "Again",
                interval = intervals.again,
                containerColor = WatchAnkiColors.SemanticAgainContainer,
                accentColor = WatchAnkiColors.SemanticAgain,
                labelFontSize = 11.5.sp,
                labelLineHeight = 13.sp,
                intervalFontSize = 8.5.sp,
                intervalLineHeight = 10.sp,
                onClick = { onRate(1) },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
            )
            RatingPillButton(
                label = "Good",
                interval = intervals.good,
                containerColor = WatchAnkiColors.SemanticGoodContainer,
                accentColor = WatchAnkiColors.SemanticGood,
                labelFontSize = 11.5.sp,
                labelLineHeight = 13.sp,
                intervalFontSize = 8.5.sp,
                intervalLineHeight = 10.sp,
                onClick = { onRate(3) },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
            )
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = fourButtonTopRowHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                RatingPillButton(
                    label = "Again",
                    interval = intervals.again,
                    containerColor = WatchAnkiColors.SemanticAgainContainer,
                    accentColor = WatchAnkiColors.SemanticAgain,
                    labelFontSize = 10.5.sp,
                    labelLineHeight = 12.sp,
                    intervalFontSize = 8.sp,
                    intervalLineHeight = 9.5.sp,
                    onClick = { onRate(1) },
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp),
                )
                RatingPillButton(
                    label = "Hard",
                    interval = intervals.hard,
                    containerColor = WatchAnkiColors.SemanticHardContainer,
                    accentColor = WatchAnkiColors.SemanticHard,
                    labelFontSize = 10.5.sp,
                    labelLineHeight = 12.sp,
                    intervalFontSize = 8.sp,
                    intervalLineHeight = 9.5.sp,
                    onClick = { onRate(2) },
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = fourButtonBottomRowHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                RatingPillButton(
                    label = "Good",
                    interval = intervals.good,
                    containerColor = WatchAnkiColors.SemanticGoodContainer,
                    accentColor = WatchAnkiColors.SemanticGood,
                    labelFontSize = 10.5.sp,
                    labelLineHeight = 12.sp,
                    intervalFontSize = 8.sp,
                    intervalLineHeight = 9.5.sp,
                    onClick = { onRate(3) },
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp),
                )
                RatingPillButton(
                    label = "Easy",
                    interval = intervals.easy,
                    containerColor = WatchAnkiColors.SemanticEasyContainer,
                    accentColor = WatchAnkiColors.SemanticEasy,
                    labelFontSize = 10.5.sp,
                    labelLineHeight = 12.sp,
                    intervalFontSize = 8.sp,
                    intervalLineHeight = 9.5.sp,
                    onClick = { onRate(4) },
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp),
                )
            }
        }
    }
}

@Composable
private fun RatingPillButton(
    label: String,
    interval: String,
    containerColor: Color,
    accentColor: Color,
    labelFontSize: TextUnit,
    labelLineHeight: TextUnit,
    intervalFontSize: TextUnit,
    intervalLineHeight: TextUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = accentColor,
        ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                fontSize = labelFontSize,
                lineHeight = labelLineHeight,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (interval.isNotBlank()) {
                Text(
                    text = interval,
                    fontSize = intervalFontSize,
                    lineHeight = intervalLineHeight,
                    color = WatchAnkiColors.TextFurigana,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
