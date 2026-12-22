package com.watchanki.wear.ui.decks

import com.watchanki.shared.model.DeckSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckTreeVisibilityTest {

    private fun deck(id: Long, name: String): DeckSummary {
        val parts = name.split("::")
        return DeckSummary(
            id = id,
            name = name,
            shortName = parts.last(),
            depth = parts.size - 1,
        )
    }

    @Test
    fun flatDecksAreAllVisibleWithNoChildren() {
        val decks = listOf(
            deck(1L, "Japanese"),
            deck(2L, "Spanish"),
            deck(3L, "History"),
        )

        val result = buildVisibleDeckItems(decks, emptySet())
        assertEquals(listOf(1L, 2L, 3L), result.map { it.deck.id })
        assertTrue(result.all { !it.hasChildren && !it.isCollapsed && it.hiddenSubdeckCount == 0 })
    }

    @Test
    fun twoLevelHierarchyCollapsesChildrenAndReportsHiddenCount() {
        val decks = listOf(
            deck(1L, "Parent"),
            deck(2L, "Parent::Child1"),
            deck(3L, "Parent::Child2"),
            deck(4L, "Other"),
        )

        val expanded = buildVisibleDeckItems(decks, emptySet())
        assertEquals(listOf(1L, 2L, 3L, 4L), expanded.map { it.deck.id })
        assertTrue(expanded[0].hasChildren)
        assertFalse(expanded[0].isCollapsed)
        assertEquals(0, expanded[0].hiddenSubdeckCount)

        val collapsed = buildVisibleDeckItems(decks, setOf(1L))
        assertEquals(listOf(1L, 4L), collapsed.map { it.deck.id })
        assertTrue(collapsed[0].hasChildren)
        assertTrue(collapsed[0].isCollapsed)
        assertEquals(2, collapsed[0].hiddenSubdeckCount)
    }

    @Test
    fun threeLevelHierarchyPreservesNestedCollapseState() {
        val decks = listOf(
            deck(1L, "A"),
            deck(2L, "A::B"),
            deck(3L, "A::B::C"),
        )

        // Collapsing A hides both A::B and A::B::C.
        val collapseA = buildVisibleDeckItems(decks, setOf(1L))
        assertEquals(listOf(1L), collapseA.map { it.deck.id })
        assertTrue(collapseA[0].isCollapsed)
        assertEquals(2, collapseA[0].hiddenSubdeckCount)

        // Collapsing only A::B keeps A and A::B visible and hides A::B::C.
        val collapseB = buildVisibleDeckItems(decks, setOf(2L))
        assertEquals(listOf(1L, 2L), collapseB.map { it.deck.id })
        assertFalse(collapseB[0].isCollapsed)
        assertEquals(0, collapseB[0].hiddenSubdeckCount)
        assertTrue(collapseB[1].hasChildren)
        assertTrue(collapseB[1].isCollapsed)
        assertEquals(1, collapseB[1].hiddenSubdeckCount)

        // Collapsing both A and A::B, then expanding A, leaves A::B collapsed and A::B::C hidden.
        val collapseBoth = buildVisibleDeckItems(decks, setOf(1L, 2L))
        assertEquals(listOf(1L), collapseBoth.map { it.deck.id })
        val expandAOnly = buildVisibleDeckItems(decks, setOf(2L))
        assertEquals(listOf(1L, 2L), expandAOnly.map { it.deck.id })
        assertTrue(expandAOnly[1].isCollapsed)
        assertEquals(1, expandAOnly[1].hiddenSubdeckCount)
    }

    @Test
    fun similarPrefixSiblingDoesNotMatchWithoutDelimiter() {
        val decks = listOf(
            deck(1L, "Jap"),
            deck(2L, "Japanese"),
            deck(3L, "Japanese::Vocab"),
        )

        val result = buildVisibleDeckItems(decks, setOf(1L))
        assertEquals(listOf(1L, 2L, 3L), result.map { it.deck.id })
        assertFalse(result[0].hasChildren)
        assertFalse(result[0].isCollapsed)
        assertEquals(0, result[0].hiddenSubdeckCount)
        assertTrue(result[1].hasChildren)
    }
}
