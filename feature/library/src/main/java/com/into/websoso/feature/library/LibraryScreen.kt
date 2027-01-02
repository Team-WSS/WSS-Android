package com.into.websoso.feature.library

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState.Loading
import androidx.paging.LoadState.NotLoading
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.into.websoso.core.common.extensions.collectAsEventWithLifecycle
import com.into.websoso.core.designsystem.theme.White
import com.into.websoso.core.resource.R.string.storage_other_user_empty_status
import com.into.websoso.domain.library.model.AttractivePoint
import com.into.websoso.domain.library.model.Genre
import com.into.websoso.domain.library.model.ReadStatus
import com.into.websoso.domain.library.model.SeriesStatus
import com.into.websoso.domain.library.model.SortCriteria
import com.into.websoso.feature.library.component.LibraryEmptyView
import com.into.websoso.feature.library.component.LibraryFilterEmptyView
import com.into.websoso.feature.library.component.LibraryFilterTopBar
import com.into.websoso.feature.library.component.LibraryGridList
import com.into.websoso.feature.library.component.LibraryList
import com.into.websoso.feature.library.component.LibrarySortBottomSheet
import com.into.websoso.feature.library.component.LibraryTopBar
import com.into.websoso.feature.library.component.OtherUserLibraryTopBar
import com.into.websoso.feature.library.filter.LibraryFilterBottomSheetScreen
import com.into.websoso.feature.library.filter.LibraryFilterTab
import com.into.websoso.feature.library.model.LibraryFilterUiModel
import com.into.websoso.feature.library.model.LibraryUiState
import com.into.websoso.feature.library.model.NovelUiModel
import kotlinx.coroutines.launch

private const val SCROLL_POSITION_TOP = 0

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    navigateToNormalExploreActivity: () -> Unit,
    navigateToNovelDetailActivity: (novelId: Long) -> Unit,
    libraryViewModel: LibraryViewModel,
    navigateToNotificationSettingActivity: (() -> Unit)? = null,
    isMyLibrary: Boolean = true,
    onBackClick: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val uiState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val filterUiState by libraryViewModel.tempFilterUiState.collectAsStateWithLifecycle()
    val pages by libraryViewModel.pages.collectAsStateWithLifecycle()
    val novels = pages.flow.collectAsLazyPagingItems()
    val latestEffect by rememberUpdatedState(libraryViewModel.scrollToTopEvent)
    val isNovelsRefreshing = novels.loadState.refresh is Loading
    var isShowBottomSheet by remember { mutableStateOf(false) }
    var isShowSortBottomSheet by remember { mutableStateOf(false) }
    var filterInitialTab by remember { mutableStateOf(LibraryFilterTab.READ_STATUS) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val previousNovels = pages.viewport?.let { viewport ->
        restoreLibraryViewport(viewport, novels, onRestored = { index ->
            if (uiState.isGrid) {
                gridState.requestScrollToItem(index, viewport.scrollOffset)
            } else {
                listState.requestScrollToItem(index, viewport.scrollOffset)
            }
            libraryViewModel.finishRestoration()
        })
    }
    val bottomSheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { true },
    )
    val sortSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    latestEffect.collectAsEventWithLifecycle {
        if (uiState.isGrid) {
            gridState.scrollToItem(SCROLL_POSITION_TOP)
        } else {
            listState.scrollToItem(SCROLL_POSITION_TOP)
        }
    }

    val context = LocalContext.current
    val latestKeywordLimitEvent by rememberUpdatedState(libraryViewModel.keywordLimitEvent)
    latestKeywordLimitEvent.collectAsEventWithLifecycle {
        Toast.makeText(context, "최대 20개까지 선택 가능해요", Toast.LENGTH_SHORT).show()
    }

    LibraryScreen(
        novels = novels,
        previousNovels = previousNovels,
        onRefresh = {
            libraryViewModel.finishRestoration()
            novels.refresh()
        },
        uiState = uiState,
        filterUiState = filterUiState,
        listState = listState,
        gridState = gridState,
        sheetState = bottomSheetState,
        sortSheetState = sortSheetState,
        isShowBottomSheet = isShowBottomSheet,
        isShowSortBottomSheet = isShowSortBottomSheet,
        isNovelsRefreshing = isNovelsRefreshing,
        isMyLibrary = isMyLibrary,
        initialFilterTab = filterInitialTab,
        onBackClick = onBackClick,
        onDismissRequest = {
            scope.launch {
                isShowBottomSheet = false
                bottomSheetState.hide()
            }
        },
        onSortDismiss = {
            scope.launch {
                isShowSortBottomSheet = false
                sortSheetState.hide()
            }
        },
        onSortSelected = libraryViewModel::updateSortCriteria,
        onFilterClick = { tab ->
            filterInitialTab = tab
            scope
                .launch {
                    isShowBottomSheet = true
                    bottomSheetState.show()
                }.invokeOnCompletion {
                    libraryViewModel.updateMyLibraryFilter()
                }
        },
        onSortClick = {
            scope.launch {
                isShowSortBottomSheet = true
                sortSheetState.show()
            }
        },
        onToggleViewType = libraryViewModel::updateViewType,
        onItemClick = { novel ->
            if (isMyLibrary) {
                val items = previousNovels ?: novels.itemSnapshotList.items
                val viewport = if (uiState.isGrid) {
                    val layout = gridState.layoutInfo
                    val visible = layout.visibleItemsInfo.filter {
                        it.index < items.size && it.offset.y + it.size.height > layout.viewportStartOffset
                    }
                    visible.firstOrNull()?.let {
                        LibraryViewport(items, it.index, -it.offset.y, visible.size + layout.maxSpan)
                    }
                } else {
                    val layout = listState.layoutInfo
                    val visible = layout.visibleItemsInfo.filter {
                        it.index < items.size && it.offset + it.size > layout.viewportStartOffset
                    }
                    visible.firstOrNull()?.let {
                        LibraryViewport(items, it.index, -it.offset, visible.size + 1)
                    }
                }
                libraryViewModel.rememberDetailViewport(viewport)
            }
            navigateToNovelDetailActivity(novel.novelId)
        },
        onSearchClick = navigateToNormalExploreActivity,
        onExploreClick = navigateToNormalExploreActivity,
        onNotificationManageClick = navigateToNotificationSettingActivity,
        onInterestClick = libraryViewModel::updateInterestedNovels,
        onAttractivePointClick = libraryViewModel::updateAttractivePoints,
        onReadStatusClick = libraryViewModel::updateReadStatus,
        onGenreClick = libraryViewModel::updateGenre,
        onSeriesStatusClick = libraryViewModel::updateSeriesStatus,
        onRatingRangeChange = libraryViewModel::updateRatingRange,
        onRatinglessToggle = libraryViewModel::updateRatingless,
        onRatingRemove = libraryViewModel::clearRating,
        onKeywordClick = libraryViewModel::updateKeyword,
        onResetClick = libraryViewModel::resetFilter,
        onFilterSearchClick = libraryViewModel::searchFilteredNovels,
    )
}

/** Keep showing the old page until the fresh presenter can lay out the entire target row. */
@Composable
private fun restoreLibraryViewport(
    viewport: LibraryViewport,
    novels: LazyPagingItems<NovelUiModel>,
    onRestored: (Int) -> Unit,
): List<NovelUiModel>? {
    val snapshot = novels.itemSnapshotList
    val refresh = novels.loadState.refresh
    val append = novels.loadState.append
    val index = remember(viewport, snapshot, refresh, append) {
        if (refresh is NotLoading) viewport.restoredIndex(snapshot.items, append.endOfPaginationReached) else null
    }
    if (index != null) {
        // Request the position in the same composition that first presents the new items.
        SideEffect { onRestored(index) }
        return null
    }
    LaunchedEffect(novels, snapshot, refresh, append) {
        if (refresh is NotLoading && append is NotLoading && snapshot.isNotEmpty()) {
            novels[snapshot.lastIndex] // Tell Paging to append while the old viewport is on screen.
        }
    }
    return viewport.novels
}

// 당겨서 새로고침은 중첩 스크롤로 동작해 스크롤 가능한 자식이 없으면 제스처가 전달되지 않는다.
// 빈 화면은 스크롤할 내용이 없으므로 화면 높이만큼 차지하는 항목 하나로 감싸 제스처만 살린다.
@Composable
private fun RefreshableContainer(content: @Composable () -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Box(modifier = Modifier.fillParentMaxSize()) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryScreen(
    novels: LazyPagingItems<NovelUiModel>,
    previousNovels: List<NovelUiModel>?,
    onRefresh: () -> Unit,
    uiState: LibraryUiState,
    filterUiState: LibraryFilterUiModel,
    listState: LazyListState,
    gridState: LazyGridState,
    sheetState: SheetState,
    sortSheetState: SheetState,
    isNovelsRefreshing: Boolean,
    isShowBottomSheet: Boolean,
    isShowSortBottomSheet: Boolean,
    isMyLibrary: Boolean,
    initialFilterTab: LibraryFilterTab,
    onBackClick: () -> Unit,
    onDismissRequest: () -> Unit,
    onSortDismiss: () -> Unit,
    onSortSelected: (SortCriteria) -> Unit,
    onFilterClick: (LibraryFilterTab) -> Unit,
    onSortClick: () -> Unit,
    onToggleViewType: () -> Unit,
    onItemClick: (NovelUiModel) -> Unit,
    onSearchClick: () -> Unit,
    onExploreClick: () -> Unit,
    onInterestClick: () -> Unit,
    onAttractivePointClick: (AttractivePoint) -> Unit,
    onReadStatusClick: (ReadStatus) -> Unit,
    onGenreClick: (Genre) -> Unit,
    onSeriesStatusClick: (SeriesStatus) -> Unit,
    onRatingRangeChange: (Float, Float) -> Unit,
    onRatinglessToggle: () -> Unit,
    onRatingRemove: () -> Unit,
    onKeywordClick: (String) -> Unit,
    onResetClick: () -> Unit,
    onFilterSearchClick: () -> Unit,
    onNotificationManageClick: (() -> Unit)?,
) {
    val view = LocalView.current
    val itemCount = previousNovels?.size ?: novels.itemCount
    val novelAt: (Int) -> NovelUiModel? = previousNovels?.let { it::get } ?: novels::get

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(White),
    ) {
        if (isMyLibrary) {
            Spacer(modifier = Modifier.height(20.dp))

            LibraryTopBar(onSearchClick = onSearchClick)

            LibraryFilterTopBar(
                libraryFilterUiModel = uiState.libraryFilterUiModel,
                totalCount = uiState.novelTotalCount,
                isGrid = uiState.isGrid,
                onFilterClick = onFilterClick,
                onSortClick = onSortClick,
                onToggleViewType = onToggleViewType,
                onInterestClick = onInterestClick,
                onNotificationManageClick = onNotificationManageClick,
            )
        } else {
            OtherUserLibraryTopBar(
                totalCount = uiState.novelTotalCount,
                sortCriteria = uiState.libraryFilterUiModel.sortCriteria,
                isGrid = uiState.isGrid,
                onBackClick = onBackClick,
                onSortClick = onSortClick,
                onToggleViewType = onToggleViewType,
            )
        }

        PullToRefreshBox(
            isRefreshing = isNovelsRefreshing,
            onRefresh = {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                onRefresh()
            },
        ) {
            when {
                itemCount == 0 &&
                    novels.loadState.refresh !is Loading -> {
                    RefreshableContainer {
                        when {
                            !isMyLibrary -> {
                                LibraryEmptyView(messageRes = storage_other_user_empty_status)
                            }

                            uiState.libraryFilterUiModel.isFilterApplied -> {
                                LibraryFilterEmptyView()
                            }

                            else -> {
                                LibraryEmptyView(onExploreClick = onExploreClick)
                            }
                        }
                    }
                }

                uiState.isGrid -> {
                    LibraryGridList(
                        itemCount = itemCount,
                        novelAt = novelAt,
                        gridState = gridState,
                        isAppending = previousNovels == null && novels.loadState.append is Loading,
                        onItemClick = onItemClick,
                    )
                }

                else -> {
                    LibraryList(
                        itemCount = itemCount,
                        novelAt = novelAt,
                        listState = listState,
                        onItemClick = onItemClick,
                    )
                }
            }
        }
    }

    if (isShowBottomSheet) {
        LibraryFilterBottomSheetScreen(
            filterUiState = filterUiState,
            sheetState = sheetState,
            initialTab = initialFilterTab,
            onDismissRequest = onDismissRequest,
            onReadStatusClick = onReadStatusClick,
            onGenreClick = onGenreClick,
            onSeriesStatusClick = onSeriesStatusClick,
            onAttractivePointClick = onAttractivePointClick,
            onRatingRangeChange = onRatingRangeChange,
            onRatinglessToggle = onRatinglessToggle,
            onRatingRemove = onRatingRemove,
            onKeywordClick = onKeywordClick,
            onResetClick = onResetClick,
            onFilterSearchClick = onFilterSearchClick,
        )
    }

    if (isShowSortBottomSheet) {
        LibrarySortBottomSheet(
            selectedSortCriteria = uiState.libraryFilterUiModel.sortCriteria,
            sheetState = sortSheetState,
            onDismissRequest = onSortDismiss,
            onSortSelected = onSortSelected,
        )
    }
}
