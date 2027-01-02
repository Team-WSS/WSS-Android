package com.into.websoso.ui.feedDetail

import android.view.View

interface FeedDetailClickListener {
    fun onLikeButtonClick(
        view: View,
        feedId: Long,
    )

    fun onNovelInfoClick(novelId: Long)

    fun onCollectionClick(collectionId: Long)

    fun onProfileClick(
        userId: Long,
        isMyFeed: Boolean,
    )

    fun onFeedDetailClick(view: View)

    fun onFeedImageClick(
        index: Int,
        imageUrls: List<String>,
    )
}
