package com.into.websoso.feature.collection

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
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
import com.into.websoso.core.designsystem.theme.Black
import com.into.websoso.core.designsystem.theme.Gray200
import com.into.websoso.core.designsystem.theme.Gray300
import com.into.websoso.core.designsystem.theme.Gray70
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

/**
 * 피드에 연결할 컬렉션을 고르는 바텀시트입니다.
 * [selectedCollection]은 이미 연결한 컬렉션으로, 처음 선택 상태가 됩니다.
 * 「해당 컬렉션 연결」을 누르면 고른 컬렉션을 [onConnect]로 넘깁니다. 닫는 것은 호출한 쪽이 합니다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionLinkBottomSheet(
    selectedCollection: LinkableCollection?,
    onConnect: (LinkableCollection) -> Unit,
    onDismiss: () -> Unit,
) {
    val viewModel: CollectionLinkViewModel = hiltViewModel()
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by rememberSaveable { mutableStateOf(CollectionLinkTab.MY_COLLECTION) }
    var selection by remember { mutableStateOf(CollectionLinkSelection(selectedCollection)) }
    val collections = viewModel.collections(selectedTab).collectAsLazyPagingItems()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = White,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    ) {
        CollectionLinkContent(
            selectedTab = selectedTab,
            collections = collections,
            selection = selection,
            onTabSelected = { selectedTab = it },
            onCollectionClick = { collection ->
                if (!selection.isSelectable(collection)) {
                    Toast.makeText(context, R.string.collection_link_private_unavailable, Toast.LENGTH_SHORT).show()
                }
                selection = selection.click(collection)
            },
            onConnectClick = { selection.selected?.let(onConnect) },
            onCloseClick = onDismiss,
        )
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
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp),
    ) {
        Text(
            text = stringResource(R.string.collection_link_title),
            style = WebsosoTheme.typography.title1,
            color = Black,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .debouncedClickable(role = Role.Button, onClick = onCloseClick)
                .padding(all = 20.dp),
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
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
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

@Composable
private fun CollectionLinkConnectButton(
    isEnabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .height(53.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isEnabled) Primary100 else Gray70)
            .debouncedClickable(enabled = isEnabled, role = Role.Button, onClick = onClick),
    ) {
        Text(
            text = stringResource(R.string.collection_link_connect),
            style = WebsosoTheme.typography.title2,
            color = if (isEnabled) White else Gray200,
        )
    }
}

private const val SHEET_HEIGHT_FRACTION = 0.9f
