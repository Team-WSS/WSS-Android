package com.into.websoso.data.feed.model

/**
 * 피드에 연결된 컬렉션입니다. 연결하지 않은 피드는 이 값이 없습니다(null).
 */
sealed interface LinkedCollectionEntity {
    data class Available(
        val id: Long,
        val name: String,
        val novelCount: Int,
    ) : LinkedCollectionEntity

    /** 삭제·비공개·차단 등으로 볼 수 없는 컬렉션입니다. */
    data object Unavailable : LinkedCollectionEntity
}
