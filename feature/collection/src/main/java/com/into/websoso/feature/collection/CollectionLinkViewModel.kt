package com.into.websoso.feature.collection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.into.websoso.domain.collection.CollectionRepository
import com.into.websoso.feature.collection.model.CollectionLinkItem
import com.into.websoso.feature.collection.model.CollectionLinkTab
import com.into.websoso.feature.collection.model.toLinkItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** 컬렉션 불러오기 바텀시트의 탭별 목록을 불러옵니다. 각 탭은 처음 보일 때 불러옵니다. */
@HiltViewModel
internal class CollectionLinkViewModel
    @Inject
    constructor(
        repository: CollectionRepository,
    ) : ViewModel() {
        private val myCollections = repository
            .getMyCollections()
            .map { page -> page.map { it.toLinkItem() } }
            .cachedIn(viewModelScope)
        private val likedCollections = repository
            .getLikedCollections()
            .map { page -> page.map { it.toLinkItem() } }
            .cachedIn(viewModelScope)
        private val publicCollections = repository
            .getPublicCollections()
            .map { page -> page.map { it.toLinkItem() } }
            .cachedIn(viewModelScope)

        fun collections(tab: CollectionLinkTab): Flow<PagingData<CollectionLinkItem>> =
            when (tab) {
                CollectionLinkTab.MY_COLLECTION -> myCollections
                CollectionLinkTab.LIKED_COLLECTION -> likedCollections
                CollectionLinkTab.PUBLIC_COLLECTION -> publicCollections
            }
    }
