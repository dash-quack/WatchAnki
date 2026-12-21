package com.watchanki.mobile.sync

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.watchanki.mobile.ankidroid.AnkiDroidBridge
import com.watchanki.shared.model.AuthTransferPayload
import com.watchanki.shared.model.SyncSnapshot
import com.watchanki.shared.protocol.WearDataPaths
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MobileWearSyncManager(
    private val context: Context,
    private val ankiDroidBridge: AnkiDroidBridge = AnkiDroidBridge(context),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val nodeClient by lazy { Wearable.getNodeClient(context) }
    private val dataClient by lazy { Wearable.getDataClient(context) }
    private val messageClient by lazy { Wearable.getMessageClient(context) }
    private val channelClient by lazy { Wearable.getChannelClient(context) }

    suspend fun getConnectedWatches(): List<Node> = runCatching {
        nodeClient.connectedNodes.await()
    }.getOrDefault(emptyList())

    suspend fun sendStandaloneCredentials(
        username: String,
        password: String,
        customSyncUrl: String?,
    ): Result<Int> = runCatching {
        val watches = getConnectedWatches()
        if (watches.isEmpty()) error("No connected Galaxy Watch 6 found")
        val payload = AuthTransferPayload(
            username = username.trim(),
            password = password,
            customSyncUrl = customSyncUrl?.takeIf { it.isNotBlank() }?.trim(),
        )
        val bytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        watches.forEach { node ->
            messageClient.sendMessage(node.id, WearDataPaths.AUTH_TRANSFER, bytes).await()
        }
        watches.size
    }

    suspend fun pushDecksAndQueue(mediaTreeUri: Uri?): Result<String> = runCatching {
        if (!ankiDroidBridge.hasApiPermission()) {
            error("Grant AnkiDroid API permission first")
        }
        val decks = ankiDroidBridge.getDecks()
        val cards = ankiDroidBridge.getDueCards(decks)
        val now = System.currentTimeMillis()
        val totalDue = decks.sumOf { it.totalDue }
        val snapshot = SyncSnapshot(
            syncedAtMs = now,
            decks = decks,
            totalDue = totalDue,
        )

        val decksRequest = PutDataMapRequest.create(WearDataPaths.DECKS).apply {
            dataMap.putString(WearDataPaths.KEY_PAYLOAD_JSON, json.encodeToString(snapshot))
            dataMap.putLong(WearDataPaths.KEY_SYNCED_AT, now)
        }.asPutDataRequest().setUrgent()
        dataClient.putDataItem(decksRequest).await()

        val queueRequest = PutDataMapRequest.create(WearDataPaths.QUEUE).apply {
            dataMap.putString(WearDataPaths.KEY_PAYLOAD_JSON, json.encodeToString(cards))
            dataMap.putLong(WearDataPaths.KEY_SYNCED_AT, now)
        }.asPutDataRequest().setUrgent()
        dataClient.putDataItem(queueRequest).await()

        var mediaSent = 0
        if (mediaTreeUri != null) {
            val watches = getConnectedWatches()
            val uniqueMedia = cards.flatMap { it.mediaFilenames }.distinct()
            for (node in watches) {
                for (filename in uniqueMedia) {
                    val stream = ankiDroidBridge.openMediaStream(mediaTreeUri, filename) ?: continue
                    runCatching {
                        val channel = channelClient.openChannel(
                            node.id,
                            WearDataPaths.mediaPath(filename),
                        ).await()
                        val out = channelClient.getOutputStream(channel).await()
                        stream.use { input ->
                            out.use { output -> input.copyTo(output) }
                        }
                        channelClient.close(channel).await()
                        mediaSent++
                    }
                }
            }
        }

        "Pushed ${decks.size} decks, ${cards.size} cards" +
            if (mediaSent > 0) ", $mediaSent media files" else ""
    }

    companion object {
        private const val PREFS_NAME = "watchanki_mobile_prefs"
        private const val KEY_MEDIA_TREE_URI = "media_tree_uri"
        private const val KEY_AUTO_PUSH = "auto_push_enabled"

        fun saveMediaTreeUri(context: Context, uri: Uri?) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MEDIA_TREE_URI, uri?.toString())
                .apply()
        }

        fun loadMediaTreeUri(context: Context): Uri? =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_MEDIA_TREE_URI, null)
                ?.let(Uri::parse)

        fun setAutoPush(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_AUTO_PUSH, enabled)
                .apply()
        }

        fun isAutoPushEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_AUTO_PUSH, true)
    }
}
