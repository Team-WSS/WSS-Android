package com.into.websoso.data.feed.mapper

import com.into.websoso.core.network.datasource.feed.model.response.FeedCollectionResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedDetailCollectionResponseDto
import com.into.websoso.data.feed.model.FeedDetailEntity
import com.into.websoso.data.feed.model.LinkedCollectionEntity
import com.into.websoso.data.feed.repository.feedResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedCollectionMapperTest {
    @Test
    fun `연결하지 않은 피드는 컬렉션이 없다`() {
        val feed = feedResponse(feedId = 1L, isLiked = false, likeCount = 0).copy(collection = null)

        assertNull(feed.toData().collection)
    }

    @Test
    fun `사용 가능한 컬렉션은 ID와 이름과 작품 수를 담는다`() {
        val feed = feedResponse(feedId = 1L, isLiked = false, likeCount = 0)
            .copy(collection = FeedCollectionResponseDto(true, 3L, "회빙환 모음", 12))

        assertEquals(LinkedCollectionEntity.Available(id = 3L, name = "회빙환 모음", novelCount = 12), feed.toData().collection)
    }

    @Test
    fun `사용 불가 컬렉션은 Unavailable이다`() {
        assertEquals(LinkedCollectionEntity.Unavailable, FeedCollectionResponseDto(isAvailable = false).toData())
    }

    @Test
    fun `사용 가능이어도 ID나 이름이 없으면 Unavailable이다`() {
        assertEquals(LinkedCollectionEntity.Unavailable, FeedCollectionResponseDto(true, null, "이름", 1).toData())
        assertEquals(LinkedCollectionEntity.Unavailable, FeedCollectionResponseDto(true, 3L, null, 1).toData())
    }

    @Test
    fun `isAvailable이 빠지면 Unavailable이다`() {
        assertEquals(LinkedCollectionEntity.Unavailable, FeedCollectionResponseDto(null, 3L, "이름", 1).toData())
    }

    @Test
    fun `작품 수가 빠지면 0으로 본다`() {
        assertEquals(
            LinkedCollectionEntity.Available(id = 3L, name = "이름", novelCount = 0),
            FeedCollectionResponseDto(true, 3L, "이름", null).toData(),
        )
    }

    @Test
    fun `상세의 사용 가능한 컬렉션은 설명과 표지를 담는다`() {
        val collection = FeedDetailCollectionResponseDto(true, 3L, "이름", "설명", 12, listOf("a.png", "b.png")).toData()

        assertEquals(
            FeedDetailEntity.CollectionEntity.Available(
                id = 3L,
                name = "이름",
                description = "설명",
                novelCount = 12,
                novelImages = listOf("a.png", "b.png"),
            ),
            collection,
        )
    }

    @Test
    fun `상세의 표지와 설명이 빠지면 빈 목록과 null이다`() {
        val collection = FeedDetailCollectionResponseDto(true, 3L, "이름", null, 2, null).toData()

        assertEquals(
            FeedDetailEntity.CollectionEntity.Available(
                id = 3L,
                name = "이름",
                description = null,
                novelCount = 2,
                novelImages = emptyList(),
            ),
            collection,
        )
    }

    @Test
    fun `상세의 사용 불가 컬렉션은 Unavailable이다`() {
        assertEquals(FeedDetailEntity.CollectionEntity.Unavailable, FeedDetailCollectionResponseDto(isAvailable = false).toData())
        assertEquals(FeedDetailEntity.CollectionEntity.Unavailable, FeedDetailCollectionResponseDto(true, null, "이름").toData())
    }
}
