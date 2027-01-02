package com.into.websoso.feed.mapper

import com.into.websoso.data.feed.model.LinkedCollectionEntity
import com.into.websoso.feed.model.Feed
import com.into.websoso.user.model.MyProfileEntity
import com.into.websoso.user.model.UserFeedsEntity
import com.into.websoso.user.model.UserFeedsEntity.UserFeedCollectionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedLinkedCollectionMapperTest {
    private val profile = MyProfileEntity(nickname = "닉네임", intro = "", avatarImage = "a.png", genrePreferences = emptyList())

    @Test
    fun `내 피드의 연결 컬렉션이 피드 캐시와 도메인 모델까지 이어진다`() {
        val feedEntity = userFeed(UserFeedCollectionEntity.Available(3L, "회빙환 모음", 12)).toFeedEntity(profile, userId = 1L)

        assertEquals(LinkedCollectionEntity.Available(3L, "회빙환 모음", 12), feedEntity.collection)
        assertEquals(Feed.LinkedCollection.Available(3L, "회빙환 모음", 12), feedEntity.toDomain().linkedCollection)
    }

    @Test
    fun `내 피드의 사용 불가 컬렉션은 Unavailable로 이어진다`() {
        val feedEntity = userFeed(UserFeedCollectionEntity.Unavailable).toFeedEntity(profile, userId = 1L)

        assertEquals(LinkedCollectionEntity.Unavailable, feedEntity.collection)
        assertEquals(Feed.LinkedCollection.Unavailable, feedEntity.toDomain().linkedCollection)
    }

    @Test
    fun `연결하지 않은 내 피드는 컬렉션이 없다`() {
        val feedEntity = userFeed(collection = null).toFeedEntity(profile, userId = 1L)

        assertNull(feedEntity.collection)
        assertNull(feedEntity.toDomain().linkedCollection)
    }

    @Test
    fun `다른 사람 프로필용 내 피드 변환도 연결 컬렉션을 담는다`() {
        val feed = userFeed(UserFeedCollectionEntity.Available(3L, "이름", 1)).toDomain(id = 1L, myProfile = profile)

        assertEquals(Feed.LinkedCollection.Available(3L, "이름", 1), feed.linkedCollection)
    }

    private fun userFeed(collection: UserFeedCollectionEntity?): UserFeedsEntity.UserFeedEntity =
        UserFeedsEntity.UserFeedEntity(
            feedId = 7L,
            isSpoiler = false,
            feedContent = "내용",
            createdDate = "2026-12-18",
            isModified = false,
            isLiked = false,
            isPublic = true,
            likeCount = 0,
            commentCount = 0,
            novelId = null,
            title = null,
            novelRatingCount = null,
            novelRating = null,
            genre = null,
            userNovelRating = null,
            thumbnailUrl = null,
            imageCount = 0,
            feedWriterNovelRating = null,
            collection = collection,
        )
}
