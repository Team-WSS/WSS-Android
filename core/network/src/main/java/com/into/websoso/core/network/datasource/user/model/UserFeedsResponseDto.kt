package com.into.websoso.core.network.datasource.user.model

import com.into.websoso.core.network.datasource.feed.model.response.FeedCollectionResponseDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserFeedsResponseDto(
    @SerialName("feeds")
    val feeds: List<UserFeedResponseDto>,
    @SerialName("feedsCount")
    val feedsCount: Int,
    @SerialName("isLoadable")
    val isLoadable: Boolean,
) {
    @Serializable
    data class UserFeedResponseDto(
        @SerialName("commentCount")
        val commentCount: Int,
        @SerialName("createdDate")
        val createdDate: String,
        @SerialName("feedContent")
        val feedContent: String,
        @SerialName("feedId")
        val feedId: Long,
        @SerialName("isLiked")
        val isLiked: Boolean,
        @SerialName("isModified")
        val isModified: Boolean,
        @SerialName("isSpoiler")
        val isSpoiler: Boolean,
        @SerialName("isPublic")
        val isPublic: Boolean,
        @SerialName("likeCount")
        val likeCount: Int,
        @SerialName("novelId")
        val novelId: Long?,
        @SerialName("novelRating")
        val novelRating: Float?,
        @SerialName("novelRatingCount")
        val novelRatingCount: Int?,
        @SerialName("genre")
        val genre: String?,
        @SerialName("userNovelRating")
        val userNovelRating: Float?,
        @SerialName("thumbnailUrl")
        val thumbnailUrl: String?,
        @SerialName("imageCount")
        val imageCount: Int,
        @SerialName("feedWriterNovelRating")
        val feedWriterNovelRating: Float?,
        @SerialName("title")
        val title: String?,
        // 운영 서버에 아직 없는 필드라 빠져도 파싱되도록 기본값을 둔다.
        @SerialName("collection")
        val collection: FeedCollectionResponseDto? = null,
    )
}
