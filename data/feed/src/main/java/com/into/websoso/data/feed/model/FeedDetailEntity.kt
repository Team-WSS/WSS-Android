package com.into.websoso.data.feed.model

data class FeedDetailEntity(
    val user: UserEntity,
    val createdDate: String,
    val id: Long,
    val content: String,
    val likeCount: Int,
    val isLiked: Boolean,
    val commentCount: Int,
    val isModified: Boolean,
    val isSpoiler: Boolean,
    val isMyFeed: Boolean,
    val isPublic: Boolean,
    val novel: NovelEntity?,
    val images: List<String>,
    val imageCount: Int,
    val collection: CollectionEntity?,
) {
    data class UserEntity(
        val id: Long,
        val nickname: String,
        val avatarImage: String,
    )

    data class NovelEntity(
        val id: Long,
        val title: String,
        val rating: Float?,
        val ratingCount: Int,
        val thumbnail: String,
        val genre: String,
        val author: String,
        val description: String,
        val feedWriterNovelRating: Float?,
    )

    /**
     * 피드에 연결된 컬렉션입니다. 연결하지 않은 피드는 이 값이 없습니다(null).
     */
    sealed interface CollectionEntity {
        data class Available(
            val id: Long,
            val name: String,
            val description: String?,
            val novelCount: Int,
            val novelImages: List<String>,
        ) : CollectionEntity

        /** 삭제·비공개·차단 등으로 볼 수 없는 컬렉션입니다. */
        data object Unavailable : CollectionEntity
    }
}
