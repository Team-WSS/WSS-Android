package com.into.websoso.core.network.common

import com.into.websoso.core.network.datasource.feed.model.response.FeedCollectionResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedDetailCollectionResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedDetailResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedResponseDto
import com.into.websoso.core.network.datasource.user.model.UserFeedsResponseDto
import com.into.websoso.core.network.di.NetworkModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 운영 서버에 아직 collection이 없어도 피드 응답 파싱이 깨지지 않는지 앱과 같은 Json 설정으로 확인한다.
 */
class FeedCollectionResponseParsingTest {
    private val json = NetworkModule.provideJson()

    @Test
    fun `소소피드 카드에 collection이 없으면 null로 읽는다`() {
        val feed = json.decodeFromString<FeedResponseDto>(feedJson(collection = null))

        assertNull(feed.collection)
    }

    @Test
    fun `소소피드 카드의 collection이 null이면 null로 읽는다`() {
        val feed = json.decodeFromString<FeedResponseDto>(feedJson(collection = "null"))

        assertNull(feed.collection)
    }

    @Test
    fun `소소피드 카드의 사용 가능한 collection을 읽는다`() {
        val feed = json.decodeFromString<FeedResponseDto>(
            feedJson("""{"isAvailable":true,"collectionId":3,"collectionName":"회빙환 모음","novelCount":12}"""),
        )

        assertEquals(FeedCollectionResponseDto(true, 3L, "회빙환 모음", 12), feed.collection)
    }

    @Test
    fun `소소피드 카드의 사용 불가 collection은 isAvailable만 읽는다`() {
        val feed = json.decodeFromString<FeedResponseDto>(
            feedJson("""{"isAvailable":false,"collectionId":null,"collectionName":null,"novelCount":null}"""),
        )

        assertEquals(FeedCollectionResponseDto(isAvailable = false), feed.collection)
    }

    @Test
    fun `collection 안의 필드가 빠져도 파싱한다`() {
        val feed = json.decodeFromString<FeedResponseDto>(feedJson("""{"collectionName":"이름만"}"""))

        assertEquals(FeedCollectionResponseDto(collectionName = "이름만"), feed.collection)
    }

    @Test
    fun `내 피드 카드에 collection이 없으면 null로 읽는다`() {
        val feed = json.decodeFromString<UserFeedsResponseDto.UserFeedResponseDto>(userFeedJson(collection = null))

        assertNull(feed.collection)
    }

    @Test
    fun `내 피드 카드의 collection을 읽는다`() {
        val feed = json.decodeFromString<UserFeedsResponseDto.UserFeedResponseDto>(
            userFeedJson("""{"isAvailable":true,"collectionId":3,"collectionName":"회빙환 모음","novelCount":12}"""),
        )

        assertEquals(FeedCollectionResponseDto(true, 3L, "회빙환 모음", 12), feed.collection)
    }

    @Test
    fun `피드 상세에 collection이 없으면 null로 읽는다`() {
        val feed = json.decodeFromString<FeedDetailResponseDto>(feedDetailJson(collection = null))

        assertNull(feed.collection)
    }

    @Test
    fun `피드 상세의 collection은 설명과 표지까지 읽는다`() {
        val feed = json.decodeFromString<FeedDetailResponseDto>(
            feedDetailJson(
                """{"isAvailable":true,"collectionId":3,"collectionName":"회빙환 모음","collectionDescription":"설명",""" +
                    """"novelCount":12,"novelImages":["a.png","b.png"]}""",
            ),
        )

        assertEquals(
            FeedDetailCollectionResponseDto(true, 3L, "회빙환 모음", "설명", 12, listOf("a.png", "b.png")),
            feed.collection,
        )
    }

    private fun feedJson(collection: String?): String =
        """
        {"userId":1,"nickname":"닉네임","avatarImage":"a.png","feedId":7,"createdDate":"2026-12-18",
        "feedContent":"내용","likeCount":0,"isLiked":false,"commentCount":0,"novelId":null,"title":null,
        "novelRating":null,"novelRatingCount":null,"isSpoiler":false,"isModified":false,"isMyFeed":false,
        "isPublic":true,"thumbnailUrl":null,"imageCount":0,"genreName":null,"userNovelRating":null,
        "feedWriterNovelRating":null${collection.asField()}}
        """.trimIndent()

    private fun userFeedJson(collection: String?): String =
        """
        {"commentCount":0,"createdDate":"2026-12-18","feedContent":"내용","feedId":7,"isLiked":false,
        "isModified":false,"isSpoiler":false,"isPublic":true,"likeCount":0,"novelId":null,"novelRating":null,
        "novelRatingCount":null,"genre":null,"userNovelRating":null,"thumbnailUrl":null,"imageCount":0,
        "feedWriterNovelRating":null,"title":null${collection.asField()}}
        """.trimIndent()

    private fun feedDetailJson(collection: String?): String =
        """
        {"userId":1,"feedId":7,"nickname":"닉네임","avatarImage":"a.png","createdDate":"2026-12-18",
        "feedContent":"내용","likeCount":0,"isLiked":false,"commentCount":0,"novelId":null,"title":null,
        "novelRating":null,"novelRatingCount":null,"isSpoiler":false,"isModified":false,"isMyFeed":true,
        "isPublic":true,"images":[],"novelThumbnailImage":null,"novelGenre":null,"novelAuthor":null,
        "feedWriterNovelRating":null,"novelDescription":null${collection.asField()}}
        """.trimIndent()

    private fun String?.asField(): String = this?.let { ""","collection":$it""" }.orEmpty()
}
