package com.into.websoso.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.into.websoso.data.feed.repository.UpdatedFeedRepository
import com.into.websoso.feature.feed.model.FeedOrder
import com.into.websoso.feature.feed.model.FeedTab
import com.into.websoso.feature.feed.model.MyFeedFilter
import com.into.websoso.feature.feed.model.SosoFeedType
import com.into.websoso.feature.feed.model.toFeedUiModel
import com.into.websoso.feed.GetFeedsUseCase
import com.into.websoso.feed.GetMyFeedsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FeedViewModel
    @Inject
    constructor(
        private val getFeedsUseCase: GetFeedsUseCase,
        private val getMyFeedsUseCase: GetMyFeedsUseCase,
        private val feedRepository: UpdatedFeedRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(FeedUiState())
        val uiState = _uiState.asStateFlow()
        val likeSyncStates = feedRepository.likeSyncStates
        val isLikeRestoreFailed = feedRepository.isLikeRestoreFailed
        val hasUnrestoredLikes = feedRepository.hasUnrestoredLikes

        fun retryLikes() = feedRepository.retryPendingLikes()

        fun acknowledgeUnrestoredLikes() = feedRepository.acknowledgeUnrestoredLikes()

        /**
         * 서버 값과 달라졌을 수 있어 다시 받아야 하는 목록입니다. 첫 페이지를 다시 받는 데 성공하면 빠집니다.
         * 저장이 성공하면 모든 목록을 여기에 넣고, 보고 있는 목록은 바로, 나머지는 그 목록으로 넘어갈 때 한 번 새로고침합니다.
         * 이 화면이 새로 만들어지면 저장 신호를 놓쳤을 수 있어, 처음 보이는 목록을 뺀 나머지를 넣습니다.
         * 평소 탭 전환은 지금처럼 이미 받은 목록을 그대로 씁니다.
         */
        private val staleSources = mutableSetOf<FeedSource>()

        init {
            staleSources += FeedSource.entries - uiState.value.currentSource
            collectFeedRefreshEvent()
            collectFeedFlows()
            fetchNextPage()
        }

        private fun collectFeedRefreshEvent() {
            viewModelScope.launch {
                feedRepository.feedRefreshEvent.collect {
                    staleSources += FeedSource.entries
                    refresh()
                }
            }
        }

        private fun collectFeedFlows() {
            viewModelScope.launch {
                getFeedsUseCase.sosoAllFlow.collect { feeds ->
                    val uiFeeds = feeds.map { it.toFeedUiModel() }.toImmutableList()
                    _uiState.update { state ->
                        val updatedAllData = state.sosoAllData.copy(feeds = uiFeeds)
                        if (state.selectedTab == FeedTab.SOSO_FEED && state.sosoCategory == SosoFeedType.ALL) {
                            state.copy(sosoAllData = updatedAllData).updateCurrentSource(updatedAllData)
                        } else {
                            state.copy(sosoAllData = updatedAllData)
                        }
                    }
                }
            }
            viewModelScope.launch {
                getFeedsUseCase.sosoRecommendedFlow.collect { feeds ->
                    val uiFeeds = feeds.map { it.toFeedUiModel() }.toImmutableList()
                    _uiState.update { state ->
                        val updatedRecData = state.sosoRecommendationData.copy(feeds = uiFeeds)
                        if (state.selectedTab == FeedTab.SOSO_FEED && state.sosoCategory == SosoFeedType.RECOMMENDED) {
                            state
                                .copy(sosoRecommendationData = updatedRecData)
                                .updateCurrentSource(updatedRecData)
                        } else {
                            state.copy(sosoRecommendationData = updatedRecData)
                        }
                    }
                }
            }
            viewModelScope.launch {
                getMyFeedsUseCase.myFeedsFlow.collect { feeds ->
                    val uiFeeds = feeds.map { it.toFeedUiModel() }.toImmutableList()
                    _uiState.update { state ->
                        val updatedMyData = state.myFeedData.copy(feeds = uiFeeds)
                        if (state.selectedTab == FeedTab.MY_FEED) {
                            state.copy(myFeedData = updatedMyData).updateCurrentSource(updatedMyData)
                        } else {
                            state.copy(myFeedData = updatedMyData)
                        }
                    }
                }
            }
        }

        fun fetchNextPage(feedId: Long? = null) {
            val state = uiState.value
            val current = state.currentData
            val lastFeedId = feedId ?: current.lastId

            val tab = state.selectedTab
            val category = state.sosoCategory

            if ((state.loading && feedId == null) || (!current.isLoadable && lastFeedId != 0L)) return
            val source = state.currentSource
            val wasStale = lastFeedId == 0L && staleSources.remove(source)

            _uiState.update { it.copy(loading = true) }

            viewModelScope.launch {
                runCatching {
                    when (tab) {
                        FeedTab.MY_FEED -> {
                            getMyFeedsUseCase(
                                lastFeedId = lastFeedId,
                                genres = state.currentFilter.selectedGenres.map { it.tag },
                                isVisible = state.currentFilter.isVisible,
                                sortCriteria = state.myFeedData.sort.name
                                    .uppercase(),
                                isUnVisible = state.currentFilter.isUnVisible,
                            )
                        }

                        FeedTab.SOSO_FEED -> {
                            getFeedsUseCase(
                                feedsOption = category.name.uppercase(),
                                lastFeedId = lastFeedId,
                            )
                        }
                    }
                }.onSuccess { result ->
                    _uiState.update { currentState ->
                        val newLastId = if (result.isLoadable) {
                            result.feeds.lastOrNull()?.id ?: 0L
                        } else {
                            currentState.currentData.lastId
                        }

                        when (tab) {
                            FeedTab.MY_FEED -> currentState.copy(
                                myFeedData = currentState.myFeedData.copy(
                                    totalCount = result.totalCount,
                                    lastId = if (result.isLoadable) {
                                        currentState.myFeedData.feeds
                                            .lastOrNull()
                                            ?.id
                                            ?: 0L
                                    } else {
                                        currentState.myFeedData.lastId
                                    },
                                    isLoadable = result.isLoadable,
                                ),
                                loading = false,
                                isRefreshing = false,
                            )

                            FeedTab.SOSO_FEED -> if (category == SosoFeedType.ALL) {
                                currentState.copy(
                                    sosoAllData = currentState.sosoAllData.copy(
                                        lastId = newLastId,
                                        isLoadable = result.isLoadable,
                                    ),
                                    loading = false,
                                    isRefreshing = false,
                                )
                            } else {
                                currentState.copy(
                                    sosoRecommendationData = currentState.sosoRecommendationData.copy(
                                        lastId = newLastId,
                                        isLoadable = result.isLoadable,
                                    ),
                                    loading = false,
                                    isRefreshing = false,
                                )
                            }
                        }
                    }
                }.onFailure {
                    // 다시 받지 못했으면 "다시 받아야 함" 표시를 되돌려, 다음에 이 목록으로 넘어올 때 또 새로고침합니다.
                    if (wasStale) staleSources += source
                    _uiState.update { it.copy(loading = false, isRefreshing = false, error = true) }
                }
            }
        }

        /**
         * [새로고침] 기존 데이터를 지우지 않고 isRefreshing만 켠 후 재요청
         * 데이터 교체는 Repository가 Flow를 방출할 때 자연스럽게 이루어짐
         */
        fun refresh() {
            _uiState.update { it.copy(isRefreshing = true) }
            fetchNextPage(feedId = 0L)
        }

        fun updateLike(selectedFeedId: Long) = feedRepository.toggleLikeLocal(selectedFeedId)

        fun updateRemovedFeed(feedId: Long) {
            _uiState.update { it.copy(loading = true) }
            viewModelScope.launch {
                feedRepository.saveRemovedFeed(feedId)
                _uiState.update { it.copy(loading = false) }
            }
        }

        fun updateReportedSpoilerFeed(feedId: Long) {
            viewModelScope.launch { feedRepository.saveSpoilerFeed(feedId) }
        }

        fun updateReportedImpertinenceFeed(feedId: Long) {
            viewModelScope.launch { feedRepository.saveImpertinenceFeed(feedId) }
        }

        override fun onCleared() {
            super.onCleared()
            feedRepository.syncPendingLikes()
        }

        // --- 기타 탭/필터 로직 ---
        fun updateMyFeedSort(sort: FeedOrder) {
            if (uiState.value.myFeedData.sort == sort) return
            _uiState.update { it.copy(myFeedData = FeedSourceData(sort = sort)) }
            fetchNextPage(feedId = 0L)
        }

        fun updateTab(tab: FeedTab) {
            _uiState.update { it.copy(selectedTab = tab) }
            fetchCurrentSourceIfNeeded()
        }

        fun updateSosoCategory(category: SosoFeedType) {
            if (uiState.value.sosoCategory == category) return
            _uiState.update { it.copy(sosoCategory = category) }
            fetchCurrentSourceIfNeeded()
        }

        /** 넘어간 목록이 비어 있으면 처음부터 받고, 다른 목록에서 글을 저장한 뒤라면 한 번 새로고침합니다. */
        private fun fetchCurrentSourceIfNeeded() {
            val state = uiState.value
            when {
                state.currentData.feeds.isEmpty() -> fetchNextPage(feedId = 0L)
                state.currentSource in staleSources -> refresh()
            }
        }

        fun applyMyFilter(filter: MyFeedFilter) {
            _uiState.update { state ->
                val resetMyData = state.myFeedData.copy(
                    lastId = 0L,
                    isLoadable = true,
                )
                state.copy(
                    currentFilter = filter,
                    myFeedData = resetMyData,
                    isRefreshing = true,
                    error = false,
                )
            }
            fetchNextPage(feedId = 0L)
        }
    }
