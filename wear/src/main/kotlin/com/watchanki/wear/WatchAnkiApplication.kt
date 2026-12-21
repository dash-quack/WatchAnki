package com.watchanki.wear

import android.app.Application
import android.content.ComponentCallbacks2
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.crossfade
import com.watchanki.wear.data.HybridAnkiRepository
import com.watchanki.wear.data.companion.CompanionAnkiRepository
import com.watchanki.wear.data.companion.WearDataLayerClient
import com.watchanki.wear.data.prefs.AppSettingsStore
import com.watchanki.wear.data.prefs.SecureCredentialStore
import com.watchanki.wear.data.standalone.AnkiSyncWorker
import com.watchanki.wear.data.standalone.RustBackendManager
import com.watchanki.wear.data.standalone.StandaloneAnkiRepository
import com.watchanki.wear.gesture.GestureDispatcher
import com.watchanki.wear.gesture.HapticFeedbackHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WatchAnkiApplication : Application(), SingletonImageLoader.Factory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var settingsStore: AppSettingsStore
        private set
    lateinit var credentialStore: SecureCredentialStore
        private set
    lateinit var backendManager: RustBackendManager
        private set
    lateinit var gestureDispatcher: GestureDispatcher
        private set

    val standaloneRepository: StandaloneAnkiRepository by lazy {
        StandaloneAnkiRepository(
            context = this,
            backendManager = backendManager,
            credentialStore = credentialStore,
            settingsStore = settingsStore,
        )
    }

    val dataLayerClient: WearDataLayerClient by lazy {
        WearDataLayerClient(this)
    }

    val companionRepository: CompanionAnkiRepository by lazy {
        CompanionAnkiRepository(
            context = this,
            dataLayerClient = dataLayerClient,
            settingsStore = settingsStore,
        )
    }

    val repository: HybridAnkiRepository by lazy {
        HybridAnkiRepository(
            settingsStore = settingsStore,
            standalone = standaloneRepository,
            companion = companionRepository,
        )
    }

    val hapticHelper: HapticFeedbackHelper by lazy {
        HapticFeedbackHelper(this)
    }

    override fun onCreate() {
        super.onCreate()
        settingsStore = AppSettingsStore(this)
        credentialStore = SecureCredentialStore(this)
        backendManager = RustBackendManager(this)
        gestureDispatcher = GestureDispatcher()

        // Offload Keystore decryption and WorkManager init off the main thread for fast cold start.
        credentialStore.preloadAsync(appScope)
        appScope.launch {
            runCatching { AnkiSyncWorker.schedulePeriodic(this@WatchAnkiApplication) }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.12)
                    .build()
            }
            .diskCache(null) // Anki media is already stored on local flash.
            .crossfade(false)
            .allowHardware(true)
            .allowRgb565(true)
            .build()

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching { SingletonImageLoader.get(this).memoryCache?.clear() }
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            backendManager.trimMemory()
        }
    }
}
