package com.watchanki.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf

class MainActivity : ComponentActivity() {

    private val pendingStudyDeckId = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        val app = application as WatchAnkiApplication
        setContent {
            WatchAnkiApp(
                app = app,
                initialStudyDeckId = pendingStudyDeckId.value,
                onInitialStudyConsumed = { pendingStudyDeckId.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val shouldOpen = intent.getBooleanExtra(EXTRA_OPEN_STUDY, false) ||
            intent.action == ACTION_STUDY_NOW
        if (shouldOpen) {
            pendingStudyDeckId.value = intent.getLongExtra(EXTRA_DECK_ID, 0L)
        }
    }

    companion object {
        const val ACTION_STUDY_NOW = "com.watchanki.wear.ACTION_STUDY_NOW"
        const val EXTRA_DECK_ID = "extra_deck_id"
        const val EXTRA_OPEN_STUDY = "extra_open_study"
    }
}
