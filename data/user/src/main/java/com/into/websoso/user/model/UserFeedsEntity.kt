package com.into.websoso.user.model

data class UserFeedsEntity(
    val isLoadable: Boolean,
    val feedsCount: Int,
    val feeds: List<UserFeedEntity>,
) {
    data class UserFeedEntity(
        val feedId: Long,
        val isSpoiler: Boolean,
        val feedContent: String,
        val createdDate: String,
        val isModified: Boolean,
        val isLiked: Boolean,
        val isPublic: Boolean,
        val likeCount: Int,
        val commentCount: Int,
        val novelId: Long?,
        val title: String?,
        val novelRatingCount: Int?,
        val novelRating: Float?,
        val genre: String?,
        val userNovelRating: Float?,
        val thumbnailUrl: String?,
        val imageCount: Int,
        val feedWriterNovelRating: Float?,
        val collection: UserFeedCollectionEntity?,
    )

    /**
     * 피드에 연결된 컬렉션입니다. 연결하지 않은 피드는 이 값이 없습니다(null).
     */
    sealed interface UserFeedCollectionEntity {
        data class Available(
            val id: Long,
            val name: String,
            val novelCount: Int,
        ) : UserFeedCollectionEntity

        /** 삭제·비공개·차단 등으로 볼 수 없는 컬렉션입니다. */
        data object Unavailable : UserFeedCollectionEntity
    }
}
