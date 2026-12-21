package com.watchanki.wear.data.companion

import com.watchanki.shared.model.AuthTransferPayload
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * In-process bus delivering one-time Standalone login credentials sent from the Android phone
 * companion (`/watchanki/auth_transfer`) to [com.watchanki.wear.ui.auth.LoginScreen].
 */
object AuthTransferBus {
    private val _incoming = MutableSharedFlow<AuthTransferPayload>(replay = 1, extraBufferCapacity = 4)
    val incoming: SharedFlow<AuthTransferPayload> = _incoming.asSharedFlow()

    fun emit(payload: AuthTransferPayload) {
        _incoming.tryEmit(payload)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun consume() {
        _incoming.resetReplayCache()
    }
}
