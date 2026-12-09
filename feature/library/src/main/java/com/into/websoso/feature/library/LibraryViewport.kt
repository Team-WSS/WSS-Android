package com.into.websoso.feature.library

import com.into.websoso.feature.library.model.NovelUiModel

internal class LibraryViewport(
    val novels: List<NovelUiModel>,
    private val firstIndex: Int,
    val scrollOffset: Int,
    private val visibleCount: Int,
) {
    /** Returns null while another page could change the answer or is needed to fill the viewport. */
    fun restoredIndex(
        loaded: List<NovelUiModel>,
        endReached: Boolean,
    ): Int? {
        val firstId = novels[firstIndex].novelId
        val index = loaded.indexOfFirst { it.novelId == firstId }
        if (!endReached) {
            return index.takeIf { it >= 0 && loaded.size - it >= visibleCount }
        }
        if (index >= 0) return index

        val newIndices = loaded.mapIndexed { i, novel -> novel.novelId to i }.toMap()
        for (i in firstIndex + 1 until novels.size) {
            newIndices[novels[i].novelId]?.let { return it }
        }
        // The old tail disappeared. Stay as close as the remaining list allows.
        return firstIndex.coerceAtMost(loaded.lastIndex.coerceAtLeast(0))
    }
}
