package com.into.websoso.feature.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.into.websoso.core.common.extensions.debouncedClickable
import com.into.websoso.core.designsystem.theme.Gray300
import com.into.websoso.core.designsystem.theme.Primary100
import com.into.websoso.core.designsystem.theme.WebsosoTheme
import com.into.websoso.core.designsystem.theme.White
import com.into.websoso.core.resource.R
import com.into.websoso.feature.collection.component.CollectionLinkCard
import com.into.websoso.feature.collection.component.CollectionNetworkError
import com.into.websoso.feature.collection.component.CollectionTabRow
import com.into.websoso.feature.collection.model.CollectionLinkItem
import com.into.websoso.feature.collection.model.CollectionLinkSelection
import com.into.websoso.feature.collection.model.CollectionLinkTab
import com.into.websoso.feature.collection.model.LinkableCollection
import kotlin.math.roundToInt

/**
 * 피드에 연결할 컬렉션을 고르는 바텀시트입니다.
 * [selectedCollection]은 이미 연결한 컬렉션입니다. 사용자가 시트에서 직접 고르기 전까지는 이 값을 선택 상태로 보여 줘서,
 * 수정 화면의 기존 연결이 시트를 연 뒤에 와도 반영됩니다.
 * 「해당 컬렉션 연결」을 누르면 고른 컬렉션을 [onConnect]로 넘깁니다. 닫는 것은 호출한 쪽이 합니다.
 * 나만 보는 컬렉션은 고를 수 없고, 누르면 [onPrivateCollectionClick]으로 알립니다.
 * 앱 공용 토스트가 app 모듈에 있어 이 모듈에서는 띄울 수 없으므로, 안내는 호출한 쪽이 띄웁니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionLinkBottomSheet(
    selectedCollection: LinkableCollection?,
    onConnect: (LinkableCollection) -> Unit,
    onDismiss: () -> Unit,
    onPrivateCollectionClick: () -> Unit,
) {
    val viewModel: CollectionLinkViewModel = hiltViewModel()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by rememberSaveable { mutableStateOf(CollectionLinkTab.MY_COLLECTION) }
    var userSelection by remember { mutableStateOf<CollectionLinkSelection?>(null) }
    val selection = userSelection ?: CollectionLinkSelection(selectedCollection)
    val collections = viewModel.collections(selectedTab).collectAsLazyPagingItems()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.blockUpwardOvershoot(sheetState),
        sheetState = sheetState,
        containerColor = White,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        // 기본값을 쓰면 시트가 상태바에 닿을 때 높이가 바뀌어, 위로 튕기는 애니메이션이 다시 시작된다.
        contentWindowInsets = { WindowInsets(0) },
    ) {
        CollectionLinkContent(
            selectedTab = selectedTab,
            collections = collections,
            selection = selection,
            onTabSelected = { selectedTab = it },
            onCollectionClick = { collection ->
                if (selection.isSelectable(collection)) {
                    userSelection = selection.click(collection)
                } else {
                    onPrivateCollectionClick()
                }
            },
            onConnectClick = { selection.selected?.let(onConnect) },
            onCloseClick = onDismiss,
        )
    }
}

/** 시트를 위로 빠르게 튕겨도 펼친 높이보다 올라가지 않게, 넘어간 만큼 내려서 배치한다. */
@OptIn(ExperimentalMaterial3Api::class)
private fun Modifier.blockUpwardOvershoot(sheetState: SheetState): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val expandedTop = (constraints.maxHeight - placeable.height).coerceAtLeast(0)
        layout(placeable.width, placeable.height) {
            val overshoot = (expandedTop - sheetState.requireOffset().roundToInt()).coerceAtLeast(0)
            placeable.place(0, overshoot)
        }
    }

@Composable
private fun CollectionLinkContent(
    selectedTab: CollectionLinkTab,
    collections: LazyPagingItems<CollectionLinkItem>,
    selection: CollectionLinkSelection,
    onTabSelected: (CollectionLinkTab) -> Unit,
    onCollectionClick: (CollectionLinkItem) -> Unit,
    onConnectClick: () -> Unit,
    onCloseClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(SHEET_HEIGHT_FRACTION)
            .navigationBarsPadding(),
    ) {
        CollectionLinkHeader(onCloseClick = onCloseClick)
        CollectionTabRow(
            titles = CollectionLinkTab.entries.map { stringResource(it.titleRes) },
            selectedIndex = selectedTab.ordinal,
            onTabSelected = { onTabSelected(CollectionLinkTab.entries[it]) },
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            CollectionLinkList(
                collections = collections,
                selection = selection,
                onCollectionClick = onCollectionClick,
            )
            CollectionLinkListState(
                tab = selectedTab,
                collections = collections,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        CollectionLinkConnectButton(
            isEnabled = selection.selected != null,
            onClick = onConnectClick,
        )
    }
}

@Composable
private fun CollectionLinkHeader(onCloseClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp),
    ) {
        Text(
            text = stringResource(R.string.collection_link_title),
            style = WebsosoTheme.typography.title1,
            color = Gray300,
            modifier = Modifier
                .weight(1f)
                .padding(start = 5.dp, bottom = 15.dp),
        )
        // 누르는 영역은 48dp로 두고, 둘레 여백으로 아이콘을 시트 위·오른쪽에서 20dp 떨어진 자리에 맞춘다.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(horizontal = 9.dp, vertical = 8.5.dp)
                .size(48.dp)
                .debouncedClickable(role = Role.Button, onClick = onCloseClick),
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_cancel_modal),
                contentDescription = stringResource(R.string.collection_link_close),
                tint = Gray300,
            )
        }
    }
}

@Composable
private fun CollectionLinkList(
    collections: LazyPagingItems<CollectionLinkItem>,
    selection: CollectionLinkSelection,
    onCollectionClick: (CollectionLinkItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(count = collections.itemCount, key = collections.itemKey { it.id }) { index ->
            collections[index]?.let { collection ->
                CollectionLinkCard(
                    collection = collection,
                    isSelected = selection.isSelected(collection),
                    onClick = { onCollectionClick(collection) },
                )
            }
        }
        if (collections.loadState.append is LoadState.Loading) {
            item { CircularProgressIndicator() }
        }
        if (collections.itemCount > 0 &&
            (collections.loadState.append is LoadState.Error || collections.loadState.refresh is LoadState.Error)
        ) {
            item { TextButton(onClick = collections::retry) { Text(stringResource(R.string.collection_retry)) } }
        }
    }
}

/** 목록이 비어 있을 때 불러오는 중, 실패, 빈 목록을 보여준다. */
@Composable
private fun CollectionLinkListState(
    tab: CollectionLinkTab,
    collections: LazyPagingItems<CollectionLinkItem>,
    modifier: Modifier = Modifier,
) {
    if (collections.itemCount > 0) return
    when (collections.loadState.refresh) {
        is LoadState.Loading -> CircularProgressIndicator(modifier)

        is LoadState.Error -> CollectionNetworkError(collections::retry, modifier)

        is LoadState.NotLoading -> CollectionEmpty(
            message = stringResource(
                if (tab == CollectionLinkTab.LIKED_COLLECTION) R.string.collection_liked_empty else R.string.collection_empty,
            ),
            modifier = modifier,
        )
    }
}

/** 디자인에 비활성 모양이 없어 늘 같은 모양으로 그리고, 고른 컬렉션이 없으면 눌러도 반응하지 않는다. */
@Composable
private fun CollectionLinkConnectButton(
    isEnabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.5.dp, vertical = 10.dp)
            .height(53.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Primary100)
            .debouncedClickable(enabled = isEnabled, role = Role.Button, onClick = onClick),
    ) {
        Text(
            text = stringResource(R.string.collection_link_connect),
            style = WebsosoTheme.typography.title2,
            color = White,
        )
    }
}

private const val SHEET_HEIGHT_FRACTION = 0.9f
