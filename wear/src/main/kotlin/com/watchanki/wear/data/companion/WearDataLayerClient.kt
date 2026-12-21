package com.watchanki.wear.data.companion

import android.content.Context
import com.google.android.gms.wearable.Wearable
import com.watchanki.shared.model.ReviewSubmission
import com.watchanki.shared.protocol.WearDataPaths
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class WearDataLayerClient(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val messageClient by lazy { Wearable.getMessageClient(context) }
    private val nodeClient by lazy { Wearable.getNodeClient(context) }

    suspend fun getConnectedPhoneNodeIds(): List<String> = runCatching {
        nodeClient.connectedNodes.await().map { it.id }
    }.getOrDefault(emptyList())

    suspend fun requestSync(): Result<Unit> = runCatching {
        val nodes = getConnectedPhoneNodeIds()
        if (nodes.isEmpty()) error("No paired phone connected")
        nodes.forEach { nodeId ->
            messageClient.sendMessage(nodeId, WearDataPaths.REQUEST_SYNC, ByteArray(0)).await()
        }
    }

    suspend fun sendReview(submission: ReviewSubmission): Result<Unit> = runCatching {
        val nodes = getConnectedPhoneNodeIds()
        if (nodes.isEmpty()) error("Phone disconnected — review queued offline")
        val bytes = json.encodeToString(submission).toByteArray(Charsets.UTF_8)
        nodes.forEach { nodeId ->
            messageClient.sendMessage(nodeId, WearDataPaths.REVIEW, bytes).await()
        }
    }

    suspend fun sendUndo(): Result<Unit> = runCatching {
        val nodes = getConnectedPhoneNodeIds()
        if (nodes.isEmpty()) error("Phone disconnected")
        nodes.forEach { nodeId ->
            messageClient.sendMessage(nodeId, WearDataPaths.UNDO, ByteArray(0)).await()
        }
    }
}
