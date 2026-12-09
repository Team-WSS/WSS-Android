package com.into.websoso.data.repository

import com.into.websoso.data.library.LibraryChanges
import com.into.websoso.data.model.NovelRatingEntity
import com.into.websoso.data.remote.api.UserNovelApi
import com.into.websoso.data.remote.request.NovelRatingRequestDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class UserNovelRatingChangeTest {
    private val api = InMemoryUserNovelApi()
    private val repository = UserNovelRepository(api)
    private val rating = NovelRatingEntity(
        novelId = NOVEL_ID,
        readStatus = "WATCHING",
        startDate = null,
        endDate = null,
        userNovelRating = 3f,
        charmPoints = emptyList(),
        userKeywords = emptyList(),
    )

    @Test
    fun `새 평가를 저장하면 서재 변경을 기록한다`() =
        runTest {
            val before = LibraryChanges.checkpoint()

            repository.saveNovelRating(rating, isAlreadyRated = false)

            val saved = api.ratings.getValue(NOVEL_ID)
            assertEquals("WATCHING", saved.status)
            assertEquals(3f, saved.userNovelRating, 0f)
            assertEquals(true, LibraryChanges.changedSince(before))
        }

    @Test
    fun `독서 상태만 바꾸면 변경된 상태를 저장하고 서재 변경을 기록한다`() =
        runTest {
            repository.saveNovelRating(rating, isAlreadyRated = false)
            val before = LibraryChanges.checkpoint()

            repository.saveNovelRating(rating.copy(readStatus = "WATCHED"), isAlreadyRated = true)

            val saved = api.ratings.getValue(NOVEL_ID)
            assertEquals("WATCHED", saved.status)
            assertEquals(3f, saved.userNovelRating, 0f)
            assertEquals(true, LibraryChanges.changedSince(before))
        }

    @Test
    fun `별점만 바꾸면 변경된 별점을 저장하고 서재 변경을 기록한다`() =
        runTest {
            repository.saveNovelRating(rating, isAlreadyRated = false)
            val before = LibraryChanges.checkpoint()

            repository.saveNovelRating(rating.copy(userNovelRating = 4.5f), isAlreadyRated = true)

            val saved = api.ratings.getValue(NOVEL_ID)
            assertEquals("WATCHING", saved.status)
            assertEquals(4.5f, saved.userNovelRating, 0f)
            assertEquals(true, LibraryChanges.changedSince(before))
        }

    @Test
    fun `기존 평가를 삭제하면 그 작품의 평가를 지우고 서재 변경을 기록한다`() =
        runTest {
            repository.saveNovelRating(rating, isAlreadyRated = false)
            val before = LibraryChanges.checkpoint()

            repository.deleteUserNovel(NOVEL_ID)

            assertFalse(NOVEL_ID in api.ratings)
            assertEquals(true, LibraryChanges.changedSince(before))
        }

    private class InMemoryUserNovelApi : UserNovelApi {
        val ratings = mutableMapOf<Long, NovelRatingRequestDto>()

        override suspend fun postNovelRating(novelRatingRequestDto: NovelRatingRequestDto) {
            val novelId = requireNotNull(novelRatingRequestDto.novelId)
            check(novelId !in ratings)
            ratings[novelId] = novelRatingRequestDto
        }

        override suspend fun putNovelRating(
            novelId: Long,
            novelRatingRequestDto: NovelRatingRequestDto,
        ) {
            check(novelId in ratings)
            ratings[novelId] = novelRatingRequestDto
        }

        override suspend fun deleteUserNovel(novelId: Long) {
            checkNotNull(ratings.remove(novelId))
        }

        override suspend fun fetchNovelRating(novelId: Long): Nothing = error("Unexpected rating lookup for $novelId")
    }

    private companion object {
        const val NOVEL_ID = 44L
    }
}
