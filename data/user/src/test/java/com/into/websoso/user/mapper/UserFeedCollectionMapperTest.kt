package com.into.websoso.user.mapper

import com.into.websoso.core.network.datasource.feed.model.response.FeedCollectionResponseDto
import com.into.websoso.core.network.datasource.user.model.UserFeedsResponseDto
import com.into.websoso.user.model.UserFeedsEntity.UserFeedCollectionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UserFeedCollectionMapperTest {
    @Test
    fun `연결하지 않은 내 피드는 컬렉션이 없다`() {
        assertNull(userFeed(collection = null).toData().collection)
    }

    @Test
    fun `사용 가능한 컬렉션은 ID와 이름과 작품 수를 담는다`() {
        val feed = userFeed(FeedCollectionResponseDto(true, 3L, "회빙환 모음", 12))

        assertEquals(UserFeedCollectionEntity.Available(id = 3L, name = "회빙환 모음", novelCount = 12), feed.toData().collection)
    }

    @Test
    fun `사용 불가 컬렉션은 Unavailable이다`() {
        assertEquals(UserFeedCollectionEntity.Unavailable, userFeed(FeedCollectionResponseDto(false)).toData().collection)
    }

    @Test
    fun `사용 가능이어도 ID나 이름이 없으면 Unavailable이다`() {
        assertEquals(UserFeedCollectionEntity.Unavailable, FeedCollectionResponseDto(true, null, "이름", 1).toData())
        assertEquals(UserFeedCollectionEntity.Unavailable, FeedCollectionResponseDto(true, 3L, null, 1).toData())
        assertEquals(UserFeedCollectionEntity.Unavailable, FeedCollectionResponseDto(null, 3L, "이름", 1).toData())
    }

    @Test
    fun `작품 수가 빠지면 0으로 본다`() {
        assertEquals(
            UserFeedCollectionEntity.Available(id = 3L, name = "이름", novelCount = 0),
            FeedCollectionResponseDto(true, 3L, "이름", null).toData(),
        )
    }

    private fun userFeed(collection: FeedCollectionResponseDto?): UserFeedsResponseDto.UserFeedResponseDto =
        UserFeedsResponseDto.UserFeedResponseDto(
            commentCount = 0,
            createdDate = "2026-12-18",
            feedContent = "내용",
            feedId = 7L,
            isLiked = false,
            isModified = false,
            isSpoiler = false,
            isPublic = true,
            likeCount = 0,
            novelId = null,
            novelRating = null,
            novelRatingCount = null,
            genre = null,
            userNovelRating = null,
            thumbnailUrl = null,
            imageCount = 0,
            feedWriterNovelRating = null,
            title = null,
            collection = collection,
        )
}
