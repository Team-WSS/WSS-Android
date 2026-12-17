package com.into.websoso.ui.createFeed.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.into.websoso.core.common.extensions.debouncedClickable
import com.into.websoso.core.designsystem.theme.Black
import com.into.websoso.core.designsystem.theme.Gray50
import com.into.websoso.core.designsystem.theme.Gray80
import com.into.websoso.core.designsystem.theme.Primary100
import com.into.websoso.core.designsystem.theme.WebsosoTheme
import com.into.websoso.core.resource.R.drawable.ic_collection_novel_add
import com.into.websoso.core.resource.R.drawable.ic_link
import com.into.websoso.core.resource.R.drawable.ic_novel_rating_search_cancel
import com.into.websoso.core.resource.R.string.create_feed_collection_label
import com.into.websoso.core.resource.R.string.create_feed_connect_collection
import com.into.websoso.core.resource.R.string.create_feed_load_collection
import com.into.websoso.core.resource.R.string.create_feed_remove_collection
import com.into.websoso.ui.createFeed.model.LinkedCollectionModel

/**
 * 피드 작성 화면의 「컬렉션 연결」 영역입니다. 작품 연결 영역 아래에 놓입니다.
 * 연결한 컬렉션이 있으면 버튼 아래에 작품 연결 칩과 같은 모양의 칩을 보여주고, ×로 연결을 풉니다.
 */
@Composable
fun CreateFeedCollectionSection(
    linkedCollection: LinkedCollectionModel?,
    onLoadClick: () -> Unit,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        Text(
            text = stringResource(create_feed_connect_collection),
            style = WebsosoTheme.typography.title2,
            color = Black,
        )
        Spacer(Modifier.height(16.dp))
        CollectionLoadButton(onClick = onLoadClick)
        if (linkedCollection != null) {
            Spacer(Modifier.height(12.dp))
            LinkedCollectionChip(
                name = linkedCollection.name,
                onRemoveClick = onRemoveClick,
            )
        }
    }
}

@Composable
private fun LinkedCollectionChip(
    name: String,
    onRemoveClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 1.dp, color = Gray80, shape = RoundedCornerShape(14.dp))
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(ic_link),
            contentDescription = null,
            tint = Primary100,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = Primary100)) { append(stringResource(create_feed_collection_label)) }
                append(" ")
                append(name)
            },
            style = WebsosoTheme.typography.title3,
            color = Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp, end = 8.dp),
        )
        Icon(
            imageVector = ImageVector.vectorResource(ic_novel_rating_search_cancel),
            contentDescription = stringResource(create_feed_remove_collection),
            tint = Color.Unspecified,
            modifier = Modifier
                .debouncedClickable(role = Role.Button, onClick = onRemoveClick)
                .padding(16.dp)
                .size(18.dp),
        )
    }
}

/** 작품 검색창과 같은 연한 회색 상자에 보라 글씨로 「컬렉션 불러오기 +」를 보여준다. */
@Composable
private fun CollectionLoadButton(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Gray50)
            .debouncedClickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(create_feed_load_collection),
            style = WebsosoTheme.typography.title3,
            color = Primary100,
        )
        Icon(
            imageVector = ImageVector.vectorResource(ic_collection_novel_add),
            contentDescription = null,
            tint = Primary100,
            modifier = Modifier.size(12.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CreateFeedCollectionSectionPreview() {
    WebsosoTheme {
        CreateFeedCollectionSection(
            linkedCollection = LinkedCollectionModel(id = 1L, name = "회귀·빙의·환생 모음"),
            onLoadClick = {},
            onRemoveClick = {},
        )
    }
}
