package com.watchanki.mobile.ankidroid

import android.net.Uri

/**
 * Subset of AnkiDroid's ContentProvider contract (`com.ichi2.anki.flashcards`).
 * Note: `DECK_COUNTS` JSON array order is strictly `[learn, review, new]`.
 */
object FlashCardsContract {
    const val AUTHORITY = "com.ichi2.anki.flashcards"
    const val READ_WRITE_PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"
    const val ANKIDROID_PACKAGE = "com.ichi2.anki"

    val AUTHORITY_URI: Uri = Uri.parse("content://$AUTHORITY")

    object Deck {
        val CONTENT_ALL_URI: Uri = Uri.withAppendedPath(AUTHORITY_URI, "decks")
        const val DECK_ID = "deck_id"
        const val DECK_NAME = "deck_name"
        /** JSON array string in order: `[learn_count, review_count, new_count]`. */
        const val DECK_COUNTS = "deck_count"
    }

    object ReviewInfo {
        val CONTENT_URI: Uri = Uri.withAppendedPath(AUTHORITY_URI, "schedule")
        const val NOTE_ID = "note_id"
        const val CARD_ORD = "card_ord"
        const val BUTTON_COUNT = "button_count"
        const val NEXT_REVIEW_TIMES = "next_review_times"
        const val MEDIA_FILES = "media_files"
        const val EASE = "ease"
        const val TIME_TAKEN = "time_taken"
        const val BURY = "bury"
    }

    object Card {
        const val QUESTION = "question"
        const val ANSWER = "answer"
        const val QUESTION_SIMPLE = "question_simple"
        const val ANSWER_SIMPLE = "answer_simple"

        fun cardUri(noteId: Long, cardOrd: Int): Uri =
            AUTHORITY_URI.buildUpon()
                .appendPath("notes")
                .appendPath(noteId.toString())
                .appendPath("cards")
                .appendPath(cardOrd.toString())
                .build()
    }
}
