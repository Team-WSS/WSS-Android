package com.into.websoso.feature.collection.model

import com.into.websoso.domain.collection.model.Collection
import com.into.websoso.domain.collection.model.CollectionNovel
import com.into.websoso.domain.collection.model.PublicCollection

/** 컬렉션 불러오기 바텀시트의 카드 한 장입니다. 내·좋아요한·전체 컬렉션을 같은 모양으로 보여줍니다. */
internal data class CollectionLinkItem(
    val id: Long,
    val name: String,
    val description: String?,
    val novelCount: Int,
    val novels: List<CollectionNovel>,
    val isPublic: Boolean,
)

internal fun Collection.toLinkItem(): CollectionLinkItem =
    CollectionLinkItem(
        id = id,
        name = name,
        description = description,
        novelCount = novelCount,
        novels = recentNovels,
        isPublic = isPublic,
    )

internal fun PublicCollection.toLinkItem(): CollectionLinkItem =
    CollectionLinkItem(
        id = id,
        name = name,
        description = description,
        novelCount = novelCount,
        novels = recentNovels,
        isPublic = true,
    )
