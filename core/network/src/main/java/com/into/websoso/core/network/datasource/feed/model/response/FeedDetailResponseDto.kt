package com.into.websoso.core.network.datasource.feed.model.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FeedDetailResponseDto(
    @SerialName("userId")
    val userId: Long,
    @SerialName("feedId")
    val feedId: Long,
    @SerialName("nickname")
    val nickname: String,
    @SerialName("avatarImage")
    val avatarImage: String,
    @SerialName("createdDate")
    val createdDate: String,
    @SerialName("feedContent")
    val feedContent: String,
    @SerialName("likeCount")
    val likeCount: Int,
    @SerialName("isLiked")
    val isLiked: Boolean,
    @SerialName("commentCount")
    val commentCount: Int,
    @SerialName("novelId")
    val novelId: Long?,
    @SerialName("title")
    val title: String?,
    @SerialName("novelRating")
    val novelRating: Float?,
    @SerialName("novelRatingCount")
    val novelRatingCount: Int?,
    @SerialName("isSpoiler")
    val isSpoiler: Boolean,
    @SerialName("isModified")
    val isModified: Boolean,
    @SerialName("isMyFeed")
    val isMyFeed: Boolean,
    @SerialName("isPublic")
    val isPublic: Boolean,
    @SerialName("images")
    val images: List<String>,
    @SerialName("novelThumbnailImage")
    val novelThumbnailImage: String?,
    @SerialName("novelGenre")
    val novelGenre: String?,
    @SerialName("novelAuthor")
    val novelAuthor: String?,
    @SerialName("feedWriterNovelRating")
    val feedWriterNovelRating: Float?,
    @SerialName("novelDescription")
    val novelDescription: String?,
    // 운영 서버에 아직 없는 필드라 빠져도 파싱되도록 기본값을 둔다.
    @SerialName("collection")
    val collection: FeedDetailCollectionResponseDto? = null,
)
