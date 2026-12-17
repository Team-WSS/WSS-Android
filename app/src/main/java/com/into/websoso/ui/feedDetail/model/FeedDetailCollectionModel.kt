package com.into.websoso.ui.feedDetail.model

import com.into.websoso.data.feed.model.FeedDetailEntity

/** 피드 상세에 보여줄 연결 컬렉션입니다. 연결하지 않은 피드는 이 값이 없습니다(null). */
sealed interface FeedDetailCollectionModel {
    data class Available(
        val id: Long,
        val name: String,
        val description: String?,
        val novelCount: Int,
        val novelImages: List<String>,
    ) : FeedDetailCollectionModel
}

/** 사용할 수 없는 컬렉션은 아직 보여주지 않습니다. */
fun FeedDetailEntity.CollectionEntity.toFeedDetailCollectionModel(): FeedDetailCollectionModel? =
    when (this) {
        is FeedDetailEntity.CollectionEntity.Available -> FeedDetailCollectionModel.Available(
            id = id,
            name = name,
            description = description,
            novelCount = novelCount,
            novelImages = novelImages,
        )

        FeedDetailEntity.CollectionEntity.Unavailable -> null
    }
