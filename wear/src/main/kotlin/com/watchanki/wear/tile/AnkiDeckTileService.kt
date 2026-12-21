package com.watchanki.wear.tile

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.ButtonColors
import androidx.wear.protolayout.material3.button
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.material3.textEdgeButton
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.types.argb
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.watchanki.shared.model.DeckSummary
import com.watchanki.wear.MainActivity
import com.watchanki.wear.WatchAnkiApplication
import com.watchanki.wear.data.standalone.AnkiSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.guava.future

class AnkiDeckTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest,
    ): ListenableFuture<TileBuilders.Tile> = serviceScope.future {
        val app = application as WatchAnkiApplication

        if (requestParams.currentState.lastClickableId == CLICK_SYNC) {
            AnkiSyncWorker.enqueueImmediate(applicationContext)
        }

        val cachedDecks = app.repository.decks.firstOrNull().orEmpty()
        val decks = if (cachedDecks.isNotEmpty()) {
            cachedDecks
        } else {
            runCatching { app.repository.refreshDecks().getOrNull() }.getOrNull().orEmpty()
        }
        val topLevel = decks.filter { it.depth == 0 }.ifEmpty { decks }
        val totalNew = topLevel.sumOf { it.newCount }
        val totalLearn = topLevel.sumOf { it.learnCount }
        val totalReview = topLevel.sumOf { it.reviewCount }
        val totalDue = totalNew + totalLearn + totalReview
        val topDecks = decks.sortedByDescending { it.totalDue }.take(2)

        val layoutElement = buildTileLayout(
            context = applicationContext,
            deviceConfiguration = requestParams.deviceConfiguration,
            totalDue = totalDue,
            totalNew = totalNew,
            totalLearn = totalLearn,
            totalReview = totalReview,
            topDecks = topDecks,
        )

        val timeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(
                        LayoutElementBuilders.Layout.Builder()
                            .setRoot(layoutElement)
                            .build(),
                    )
                    .build(),
            )
            .build()

        TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(30 * 60 * 1000L)
            .setTileTimeline(timeline)
            .build()
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> = serviceScope.future {
        ResourceBuilders.Resources.Builder()
            .setVersion(RESOURCES_VERSION)
            .build()
    }

    private fun buildTileLayout(
        context: Context,
        deviceConfiguration: androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters,
        totalDue: Int,
        totalNew: Int,
        totalLearn: Int,
        totalReview: Int,
        topDecks: List<DeckSummary>,
    ): LayoutElementBuilders.LayoutElement {
        val mostUrgentDeckId = topDecks.firstOrNull()?.id ?: 0L

        return materialScope(
            context = context,
            deviceConfiguration = deviceConfiguration,
            allowDynamicTheme = false,
        ) {
            primaryLayout(
                titleSlot = {
                    text(
                        text = "$totalDue due".layoutString,
                    )
                },
                mainSlot = {
                    LayoutElementBuilders.Column.Builder()
                        .setWidth(expand())
                        .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                        .addContent(
                            text(
                                text = "$totalNew new · $totalLearn lrn · $totalReview rev".layoutString,
                            ),
                        )
                        .addContent(
                            LayoutElementBuilders.Spacer.Builder()
                                .setHeight(androidx.wear.protolayout.DimensionBuilders.dp(6f))
                                .build(),
                        )
                        .apply {
                            if (topDecks.isEmpty()) {
                                addContent(
                                    button(
                                        width = expand(),
                                        height = wrap(),
                                        onClick = clickable(
                                            id = CLICK_SYNC,
                                            action = ActionBuilders.LoadAction.Builder().build(),
                                        ),
                                        colors = ButtonColors(
                                            containerColor = 0xFF141619.toInt().argb,
                                            labelColor = 0xFFF5F7FA.toInt().argb,
                                        ),
                                        labelContent = {
                                            text(text = "Sync Decks".layoutString)
                                        },
                                    ),
                                )
                            } else {
                                topDecks.forEach { deck ->
                                    addContent(
                                        button(
                                            width = expand(),
                                            height = wrap(),
                                            onClick = clickable(
                                                id = "deck_${deck.id}",
                                                action = launchStudyAction(context, deck.id),
                                            ),
                                            colors = ButtonColors(
                                                containerColor = 0xFF141619.toInt().argb,
                                                labelColor = 0xFFF5F7FA.toInt().argb,
                                                secondaryLabelColor = 0xFF9AA4B2.toInt().argb,
                                            ),
                                            labelContent = {
                                                text(text = deck.shortName.take(18).layoutString)
                                            },
                                            secondaryLabelContent = {
                                                text(text = "${deck.totalDue} due".layoutString)
                                            },
                                        ),
                                    )
                                    addContent(
                                        LayoutElementBuilders.Spacer.Builder()
                                            .setHeight(androidx.wear.protolayout.DimensionBuilders.dp(3f))
                                            .build(),
                                    )
                                }
                            }
                        }
                        .build()
                },
                bottomSlot = {
                    textEdgeButton(
                        onClick = clickable(
                            id = CLICK_STUDY_NOW,
                            action = launchStudyAction(context, mostUrgentDeckId),
                        ),
                        labelContent = {
                            text(text = "Study Now".layoutString)
                        },
                    )
                },
            )
        }
    }

    private fun launchStudyAction(context: Context, deckId: Long): ActionBuilders.LaunchAction {
        val activityBuilder = ActionBuilders.AndroidActivity.Builder()
            .setPackageName(context.packageName)
            .setClassName(MainActivity::class.java.name)
            .addKeyToExtraMapping(
                MainActivity.EXTRA_DECK_ID,
                ActionBuilders.longExtra(deckId),
            )
            .addKeyToExtraMapping(
                MainActivity.EXTRA_OPEN_STUDY,
                ActionBuilders.booleanExtra(true),
            )
        return ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(activityBuilder.build())
            .build()
    }

    private companion object {
        const val RESOURCES_VERSION = "1"
        const val CLICK_STUDY_NOW = "watchanki_study_now"
        const val CLICK_SYNC = "watchanki_sync_now"
    }
}
