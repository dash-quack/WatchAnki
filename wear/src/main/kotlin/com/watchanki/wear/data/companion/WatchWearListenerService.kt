package com.watchanki.wear.data.companion

import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.watchanki.shared.model.AuthTransferPayload
import com.watchanki.shared.protocol.WearDataPaths
import com.watchanki.wear.WatchAnkiApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.Json

class WatchWearListenerService : WearableListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val companionRepo: CompanionAnkiRepository
        get() = (application as WatchAnkiApplication).companionRepository

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        dataEvents.forEach { event ->
            if (event.type != DataEvent.TYPE_CHANGED) return@forEach
            val path = event.dataItem.uri.path ?: return@forEach
            val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
            val payloadJson = dataMap.getString(WearDataPaths.KEY_PAYLOAD_JSON) ?: return@forEach
            when (path) {
                WearDataPaths.DECKS -> scope.launch { companionRepo.onSnapshotReceived(payloadJson) }
                WearDataPaths.QUEUE -> scope.launch { companionRepo.onQueueReceived(payloadJson) }
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            WearDataPaths.AUTH_TRANSFER -> {
                val raw = String(messageEvent.data, Charsets.UTF_8)
                runCatching { json.decodeFromString<AuthTransferPayload>(raw) }
                    .onSuccess { AuthTransferBus.emit(it) }
            }
        }
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (!channel.path.startsWith(WearDataPaths.MEDIA_PREFIX)) return
        scope.launch {
            runCatching {
                val inputStream = Wearable.getChannelClient(this@WatchWearListenerService)
                    .getInputStream(channel)
                    .await()
                companionRepo.saveIncomingMedia(channel.path, inputStream)
            }
        }
    }
}
