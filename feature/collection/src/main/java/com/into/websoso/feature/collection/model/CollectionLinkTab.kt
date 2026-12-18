package com.into.websoso.feature.collection.model

import androidx.annotation.StringRes
import com.into.websoso.core.resource.R.string.collection_liked
import com.into.websoso.core.resource.R.string.collection_link_public
import com.into.websoso.core.resource.R.string.collection_my

/** 피드에 연결할 컬렉션을 고르는 바텀시트의 탭입니다. */
internal enum class CollectionLinkTab(
    @get:StringRes val titleRes: Int,
) {
    MY_COLLECTION(collection_my),
    LIKED_COLLECTION(collection_liked),
    PUBLIC_COLLECTION(collection_link_public),
}
