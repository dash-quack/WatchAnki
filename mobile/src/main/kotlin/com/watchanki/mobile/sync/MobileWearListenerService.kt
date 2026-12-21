package com.watchanki.mobile.sync

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.watchanki.mobile.ankidroid.AnkiDroidBridge
import com.watchanki.shared.model.ReviewSubmission
import com.watchanki.shared.protocol.WearDataPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class MobileWearListenerService : WearableListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        val bridge = AnkiDroidBridge(applicationContext)
        val syncManager = MobileWearSyncManager(applicationContext, bridge)

        when (messageEvent.path) {
            WearDataPaths.REQUEST_SYNC -> {
                scope.launch {
                    val mediaUri = MobileWearSyncManager.loadMediaTreeUri(applicationContext)
                    syncManager.pushDecksAndQueue(mediaUri)
                }
            }

            WearDataPaths.REVIEW -> {
                val raw = String(messageEvent.data, Charsets.UTF_8)
                scope.launch {
                    runCatching { json.decodeFromString<ReviewSubmission>(raw) }
                        .onSuccess { submission ->
                            bridge.submitReview(submission)
                        }
                }
            }
        }
    }
}
