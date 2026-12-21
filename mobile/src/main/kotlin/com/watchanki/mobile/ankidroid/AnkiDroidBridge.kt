package com.watchanki.mobile.ankidroid

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.watchanki.shared.model.DeckSummary
import com.watchanki.shared.model.RatingIntervals
import com.watchanki.shared.model.ReviewSubmission
import com.watchanki.shared.model.StudyCardPayload
import com.watchanki.shared.parser.CardContentParser
import org.json.JSONArray
import java.io.InputStream

class AnkiDroidBridge(private val context: Context) {

    fun isAnkiDroidInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(FlashCardsContract.ANKIDROID_PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun hasApiPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, FlashCardsContract.READ_WRITE_PERMISSION) ==
            PackageManager.PERMISSION_GRANTED

    fun getDecks(): List<DeckSummary> {
        if (!hasApiPermission()) return emptyList()
        val result = mutableListOf<DeckSummary>()
        val cursor = context.contentResolver.query(
            FlashCardsContract.Deck.CONTENT_ALL_URI,
            arrayOf(
                FlashCardsContract.Deck.DECK_ID,
                FlashCardsContract.Deck.DECK_NAME,
                FlashCardsContract.Deck.DECK_COUNTS,
            ),
            null,
            null,
            null,
        ) ?: return emptyList()

        cursor.use { c ->
            val idIdx = c.getColumnIndex(FlashCardsContract.Deck.DECK_ID)
            val nameIdx = c.getColumnIndex(FlashCardsContract.Deck.DECK_NAME)
            val countIdx = c.getColumnIndex(FlashCardsContract.Deck.DECK_COUNTS)
            while (c.moveToNext()) {
                val id = if (idIdx >= 0) c.getLong(idIdx) else continue
                val fullName = if (nameIdx >= 0) c.getString(nameIdx) else continue
                val countsRaw = if (countIdx >= 0) c.getString(countIdx) else "[]"
                val counts = parseDeckCounts(countsRaw)
                val depth = fullName.split("::").size - 1
                result += DeckSummary(
                    id = id,
                    name = fullName,
                    shortName = fullName.substringAfterLast("::"),
                    depth = depth,
                    learnCount = counts.first,
                    reviewCount = counts.second,
                    newCount = counts.third,
                )
            }
        }
        return result.sortedBy { it.name.lowercase() }
    }

    /**
     * Fetches due cards across the given [decks] (up to [maxPerDeck] per deck, capped at [maxTotal]).
     */
    fun getDueCards(
        decks: List<DeckSummary>,
        maxPerDeck: Int = 15,
        maxTotal: Int = 40,
    ): List<StudyCardPayload> {
        if (!hasApiPermission()) return emptyList()
        val out = mutableListOf<StudyCardPayload>()

        for (deck in decks.sortedByDescending { it.totalDue }) {
            if (out.size >= maxTotal) break
            if (deck.totalDue <= 0) continue
            val remaining = (maxTotal - out.size).coerceAtMost(maxPerDeck)
            out += fetchDueCardsForDeck(deck.id, deck.shortName, remaining)
        }
        return out
    }

    private fun fetchDueCardsForDeck(
        deckId: Long,
        deckName: String,
        limit: Int,
    ): List<StudyCardPayload> {
        val result = mutableListOf<StudyCardPayload>()
        val cursor = context.contentResolver.query(
            FlashCardsContract.ReviewInfo.CONTENT_URI,
            arrayOf(
                FlashCardsContract.ReviewInfo.NOTE_ID,
                FlashCardsContract.ReviewInfo.CARD_ORD,
                FlashCardsContract.ReviewInfo.BUTTON_COUNT,
                FlashCardsContract.ReviewInfo.NEXT_REVIEW_TIMES,
                FlashCardsContract.ReviewInfo.MEDIA_FILES,
            ),
            "limit=?, deckID=?",
            arrayOf(limit.toString(), deckId.toString()),
            null,
        ) ?: return emptyList()

        cursor.use { c ->
            val noteIdx = c.getColumnIndex(FlashCardsContract.ReviewInfo.NOTE_ID)
            val ordIdx = c.getColumnIndex(FlashCardsContract.ReviewInfo.CARD_ORD)
            val btnIdx = c.getColumnIndex(FlashCardsContract.ReviewInfo.BUTTON_COUNT)
            val timesIdx = c.getColumnIndex(FlashCardsContract.ReviewInfo.NEXT_REVIEW_TIMES)
            val mediaIdx = c.getColumnIndex(FlashCardsContract.ReviewInfo.MEDIA_FILES)

            while (c.moveToNext()) {
                val noteId = if (noteIdx >= 0) c.getLong(noteIdx) else continue
                val cardOrd = if (ordIdx >= 0) c.getInt(ordIdx) else continue
                val buttonCount = if (btnIdx >= 0) c.getInt(btnIdx) else 4
                val intervals = parseIntervals(
                    raw = if (timesIdx >= 0) c.getString(timesIdx) else null,
                    buttonCount = buttonCount,
                )
                val (frontHtml, backHtml) = queryCardHtml(noteId, cardOrd) ?: continue
                val apiMedia = parseJsonStringList(if (mediaIdx >= 0) c.getString(mediaIdx) else null)
                val parsedMedia = CardContentParser.extractMediaFilenames(frontHtml, backHtml)
                val mergedMedia = (apiMedia + parsedMedia).distinct()

                // Deterministic synthetic cardId combining noteId and cardOrd when API doesn't expose card_id.
                val syntheticCardId = (noteId shl 8) xor (cardOrd.toLong() and 0xFFL)
                result += StudyCardPayload(
                    cardId = syntheticCardId,
                    noteId = noteId,
                    cardOrd = cardOrd,
                    deckId = deckId,
                    frontHtml = frontHtml,
                    backHtml = backHtml,
                    intervalLabels = intervals,
                    mediaFilenames = mergedMedia,
                    buttonCount = buttonCount,
                    deckName = deckName,
                )
            }
        }
        return result
    }

    private fun queryCardHtml(noteId: Long, cardOrd: Int): Pair<String, String>? {
        val uri = FlashCardsContract.Card.cardUri(noteId, cardOrd)
        val cursor = context.contentResolver.query(
            uri,
            arrayOf(
                FlashCardsContract.Card.QUESTION,
                FlashCardsContract.Card.ANSWER,
                FlashCardsContract.Card.QUESTION_SIMPLE,
                FlashCardsContract.Card.ANSWER_SIMPLE,
            ),
            null,
            null,
            null,
        ) ?: return null

        return cursor.use { c ->
            if (!c.moveToFirst()) return@use null
            val qIdx = c.getColumnIndex(FlashCardsContract.Card.QUESTION)
            val aIdx = c.getColumnIndex(FlashCardsContract.Card.ANSWER)
            val qSimpleIdx = c.getColumnIndex(FlashCardsContract.Card.QUESTION_SIMPLE)
            val aSimpleIdx = c.getColumnIndex(FlashCardsContract.Card.ANSWER_SIMPLE)
            val question = (if (qIdx >= 0) c.getString(qIdx) else null)
                ?.takeIf { it.isNotBlank() }
                ?: (if (qSimpleIdx >= 0) c.getString(qSimpleIdx) else "")
            val answer = (if (aIdx >= 0) c.getString(aIdx) else null)
                ?.takeIf { it.isNotBlank() }
                ?: (if (aSimpleIdx >= 0) c.getString(aSimpleIdx) else "")
            question to answer
        }
    }

    fun submitReview(submission: ReviewSubmission): Boolean {
        if (!hasApiPermission()) return false
        val mappedEase = mapSemanticEaseForAnkiDroid(submission.ease, submission.buttonCount)
        val values = ContentValues().apply {
            put(FlashCardsContract.ReviewInfo.NOTE_ID, submission.noteId)
            put(FlashCardsContract.ReviewInfo.CARD_ORD, submission.cardOrd)
            put(FlashCardsContract.ReviewInfo.EASE, mappedEase)
            put(FlashCardsContract.ReviewInfo.TIME_TAKEN, submission.timeTakenMs.coerceIn(0L, 60_000L))
        }
        val updated = runCatching {
            context.contentResolver.update(
                FlashCardsContract.ReviewInfo.CONTENT_URI,
                values,
                null,
                null,
            )
        }.getOrDefault(0)
        return updated > 0
    }

    fun openMediaStream(treeUri: Uri, filename: String): InputStream? {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        val file = root.findFile(filename) ?: return null
        return runCatching { context.contentResolver.openInputStream(file.uri) }.getOrNull()
    }

    /**
     * AnkiDroid `DECK_COUNTS` JSON array order is strictly `[learn, review, new]`.
     */
    private fun parseDeckCounts(raw: String?): Triple<Int, Int, Int> = runCatching {
        if (raw.isNullOrBlank()) return Triple(0, 0, 0)
        val arr = JSONArray(raw)
        val learn = arr.optInt(0, 0)
        val review = arr.optInt(1, 0)
        val newCount = arr.optInt(2, 0)
        Triple(learn, review, newCount)
    }.getOrDefault(Triple(0, 0, 0))

    private fun parseIntervals(raw: String?, buttonCount: Int): RatingIntervals = runCatching {
        if (raw.isNullOrBlank()) return RatingIntervals()
        val arr = JSONArray(raw)
        when (buttonCount) {
            2 -> RatingIntervals(
                again = arr.optString(0, ""),
                good = arr.optString(1, ""),
            )
            3 -> RatingIntervals(
                again = arr.optString(0, ""),
                good = arr.optString(1, ""),
                easy = arr.optString(2, ""),
            )
            else -> RatingIntervals(
                again = arr.optString(0, ""),
                hard = arr.optString(1, ""),
                good = arr.optString(2, ""),
                easy = arr.optString(3, ""),
            )
        }
    }.getOrDefault(RatingIntervals())

    private fun parseJsonStringList(raw: String?): List<String> = runCatching {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = JSONArray(raw)
        List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    private fun mapSemanticEaseForAnkiDroid(semanticEase: Int, buttonCount: Int): Int = when (buttonCount) {
        2 -> if (semanticEase <= 1) 1 else 2
        3 -> when (semanticEase) {
            1 -> 1
            4 -> 3
            else -> 2
        }
        else -> semanticEase.coerceIn(1, 4)
    }
}
