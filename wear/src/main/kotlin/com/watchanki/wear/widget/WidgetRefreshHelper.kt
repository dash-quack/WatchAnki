package com.watchanki.wear.widget

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.watchanki.wear.complication.AnkiComplicationService
import com.watchanki.wear.tile.AnkiDeckTileService

object WidgetRefreshHelper {
    private const val DEFAULT_DEBOUNCE_MS = 15_000L

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingAppContext: Context? = null
    private var pendingRunnable: Runnable? = null

    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        cancelPending()
        dispatchRefresh(appContext)
    }

    /**
     * Coalesces rapid bursts of card reviews into at most one Tile + Complication IPC update
     * every [delayMs]. Call [flushIfPending] when leaving the study screen so widgets stay fresh.
     */
    fun requestRefreshDebounced(context: Context, delayMs: Long = DEFAULT_DEBOUNCE_MS) {
        val appContext = context.applicationContext
        synchronized(lock) {
            pendingAppContext = appContext
            if (pendingRunnable != null) return
            val runnable = Runnable {
                val target: Context?
                synchronized(lock) {
                    target = pendingAppContext
                    pendingAppContext = null
                    pendingRunnable = null
                }
                target?.let(::dispatchRefresh)
            }
            pendingRunnable = runnable
            mainHandler.postDelayed(runnable, delayMs)
        }
    }

    fun flushIfPending(context: Context) {
        val shouldRefresh: Boolean
        synchronized(lock) {
            val runnable = pendingRunnable
            if (runnable != null) {
                mainHandler.removeCallbacks(runnable)
                pendingRunnable = null
                pendingAppContext = null
                shouldRefresh = true
            } else {
                shouldRefresh = false
            }
        }
        if (shouldRefresh) {
            dispatchRefresh(context.applicationContext)
        }
    }

    private fun cancelPending() {
        synchronized(lock) {
            pendingRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingRunnable = null
            pendingAppContext = null
        }
    }

    private fun dispatchRefresh(appContext: Context) {
        runCatching {
            TileService.getUpdater(appContext).requestUpdate(AnkiDeckTileService::class.java)
        }
        runCatching {
            ComplicationDataSourceUpdateRequester
                .create(appContext, ComponentName(appContext, AnkiComplicationService::class.java))
                .requestUpdateAll()
        }
    }
}
