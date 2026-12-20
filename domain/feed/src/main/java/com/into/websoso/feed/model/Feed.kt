package com.into.websoso.feed.model

data class Feed(
    val user: User,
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
    val imageUrls: List<String>,
    val imageCount: Int,
    val novel: Novel,
    val genreName: String?,
    val userNovelRating: Float?,
    val feedWriterNovelRating: Float?,
    val linkedCollection: LinkedCollection?,
) {
    data class User(
        val id: Long,
        val nickname: String,
        val avatarImage: String,
    )

    data class Novel(
        val id: Long?,
        val title: String?,
        val rating: Float?,
        val ratingCount: Int?,
    )

    /**
     * 피드에 연결된 컬렉션입니다. 연결하지 않은 피드는 이 값이 없습니다(null).
     * kotlin.collections.Collection과 이름이 겹치지 않도록 LinkedCollection으로 부릅니다.
     */
    sealed interface LinkedCollection {
        data class Available(
            val id: Long,
            val name: String,
            val novelCount: Int,
        ) : LinkedCollection

        /** 삭제·비공개·차단 등으로 볼 수 없는 컬렉션입니다. */
        data object Unavailable : LinkedCollection
    }
}
