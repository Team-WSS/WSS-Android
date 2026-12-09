package com.into.websoso.feature.library

import com.into.websoso.domain.library.model.AttractivePoints
import com.into.websoso.feature.library.model.NovelUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryViewportTest {
    private val viewport = LibraryViewport(novels(1..60), firstIndex = 42, scrollOffset = 17, visibleCount = 9)

    @Test
    fun `waits for the anchor even if a successor arrives first`() {
        assertNull(viewport.restoredIndex(novels(44..63), endReached = false))
        assertEquals(20, viewport.restoredIndex(novels(44..63) + novels(43..43), true))
    }

    @Test
    fun `waits for enough cards below the anchor to show the original row height`() {
        assertNull(viewport.restoredIndex(novels(1..43), endReached = false))
        assertEquals(42, viewport.restoredIndex(novels(1..60).filterNot { it.novelId == 44L }, false))
        assertEquals(17, viewport.scrollOffset)
    }

    @Test
    fun `chooses the first surviving successor in the previous order`() {
        val reordered = novels(46..60) + novels(1..42) + novels(45..45)
        assertEquals(reordered.lastIndex, viewport.restoredIndex(reordered, true))
    }

    @Test
    fun `handles an empty library and a removed tail`() {
        assertEquals(0, viewport.restoredIndex(emptyList(), true))
        assertEquals(9, viewport.restoredIndex(novels(1..10), true))
    }

    private fun novels(ids: IntRange) =
        ids.map { id ->
            NovelUiModel(
                novelId = id.toLong(),
                title = id.toString(),
                startDate = null,
                endDate = null,
                novelImage = "",
                readStatus = null,
                userNovelRating = null,
                novelRating = 0f,
                attractivePoints = AttractivePoints(),
                keywords = emptyList(),
                myFeeds = emptyList(),
                isInterest = false,
            )
        }
}
