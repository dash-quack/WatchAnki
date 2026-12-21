package com.watchanki.wear.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.watchanki.wear.MainActivity
import com.watchanki.wear.R
import com.watchanki.wear.WatchAnkiApplication
import kotlinx.coroutines.flow.firstOrNull

class AnkiComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        buildComplicationData(
            type = type,
            totalDue = 34,
            reviewedToday = 16,
            topDeckName = "Japanese Core 2k",
            topDeckId = 0L,
        )

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val app = application as WatchAnkiApplication
        val decks = app.repository.decks.firstOrNull().orEmpty()
        val settings = app.settingsStore.settings.firstOrNull()
        val topLevel = decks.filter { it.depth == 0 }.ifEmpty { decks }
        val totalDue = topLevel.sumOf { it.totalDue }
        val reviewedToday = settings?.reviewedToday ?: 0
        val topDeck = topLevel.maxByOrNull { it.totalDue }

        return buildComplicationData(
            type = request.complicationType,
            totalDue = totalDue,
            reviewedToday = reviewedToday,
            topDeckName = topDeck?.shortName ?: "All caught up",
            topDeckId = topDeck?.id ?: 0L,
        )
    }

    private fun buildComplicationData(
        type: ComplicationType,
        totalDue: Int,
        reviewedToday: Int,
        topDeckName: String,
        topDeckId: Long,
    ): ComplicationData? {
        val icon = MonochromaticImage.Builder(
            Icon.createWithResource(this, R.drawable.ic_watchanki_monochrome),
        ).build()
        val tapIntent = studyPendingIntent(topDeckId)
        val contentDesc = PlainComplicationText.Builder("$totalDue Anki cards due").build()

        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder(totalDue.toString()).build(),
                contentDescription = contentDesc,
            )
                .setTitle(PlainComplicationText.Builder("Anki").build())
                .setMonochromaticImage(icon)
                .setTapAction(tapIntent)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("$totalDue due · $topDeckName").build(),
                contentDescription = contentDesc,
            )
                .setMonochromaticImage(icon)
                .setTapAction(tapIntent)
                .build()

            ComplicationType.RANGED_VALUE -> {
                val totalTarget = (reviewedToday + totalDue).coerceAtLeast(1)
                RangedValueComplicationData.Builder(
                    value = reviewedToday.toFloat().coerceIn(0f, totalTarget.toFloat()),
                    min = 0f,
                    max = totalTarget.toFloat(),
                    contentDescription = contentDesc,
                )
                    .setText(PlainComplicationText.Builder(totalDue.toString()).build())
                    .setTitle(PlainComplicationText.Builder("Due").build())
                    .setMonochromaticImage(icon)
                    .setTapAction(tapIntent)
                    .build()
            }

            ComplicationType.MONOCHROMATIC_IMAGE -> MonochromaticImageComplicationData.Builder(
                monochromaticImage = icon,
                contentDescription = contentDesc,
            )
                .setTapAction(tapIntent)
                .build()

            else -> null
        }
    }

    private fun studyPendingIntent(deckId: Long): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_STUDY_NOW
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_DECK_ID, deckId)
            putExtra(MainActivity.EXTRA_OPEN_STUDY, true)
        }
        return PendingIntent.getActivity(
            this,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
