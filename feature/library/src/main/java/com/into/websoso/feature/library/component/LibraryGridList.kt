package com.into.websoso.feature.library.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.into.websoso.feature.library.model.NovelUiModel

@Composable
internal fun LibraryGridList(
    itemCount: Int,
    novelAt: (Int) -> NovelUiModel?,
    gridState: LazyGridState,
    isAppending: Boolean,
    modifier: Modifier = Modifier,
    onItemClick: (NovelUiModel) -> Unit = {},
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(itemCount) { index ->
            novelAt(index)?.let { novel ->
                NovelGridListItem(
                    item = novel,
                    onItemClick = { onItemClick(novel) },
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            if (isAppending) {
                CircularProgressIndicator(modifier = Modifier.padding(16.dp))
            }
        }
    }
}
