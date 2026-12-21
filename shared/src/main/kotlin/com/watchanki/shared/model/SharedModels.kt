package com.watchanki.shared.model

import kotlinx.serialization.Serializable

@Serializable
data class DeckSummary(
    val id: Long,
    val name: String,
    val shortName: String,
    val depth: Int = 0,
    val newCount: Int = 0,
    val learnCount: Int = 0,
    val reviewCount: Int = 0,
) {
    val totalDue: Int get() = newCount + learnCount + reviewCount
}

@Serializable
data class RatingIntervals(
    val again: String = "",
    val hard: String = "",
    val good: String = "",
    val easy: String = "",
)

@Serializable
data class StudyCardPayload(
    val cardId: Long,
    val noteId: Long,
    val cardOrd: Int,
    val deckId: Long,
    val frontHtml: String,
    val backHtml: String,
    val intervalLabels: RatingIntervals = RatingIntervals(),
    val mediaFilenames: List<String> = emptyList(),
    val buttonCount: Int = 4,
    val deckName: String = "",
)

@Serializable
data class ReviewSubmission(
    val cardId: Long,
    val noteId: Long,
    val cardOrd: Int,
    /** Semantic ease: 1 = Again, 2 = Hard, 3 = Good, 4 = Easy. */
    val ease: Int,
    val timeTakenMs: Long,
    val timestampMs: Long,
    val buttonCount: Int = 4,
)

@Serializable
data class AuthTransferPayload(
    val username: String,
    val password: String,
    val customSyncUrl: String? = null,
)

@Serializable
data class SyncSnapshot(
    val syncedAtMs: Long,
    val decks: List<DeckSummary>,
    val totalDue: Int,
    val reviewedToday: Int = 0,
)
