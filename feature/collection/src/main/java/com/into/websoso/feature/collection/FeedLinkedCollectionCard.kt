package com.into.websoso.feature.collection

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.into.websoso.core.common.extensions.debouncedClickable
import com.into.websoso.core.designsystem.theme.Gray200
import com.into.websoso.core.designsystem.theme.Gray300
import com.into.websoso.core.designsystem.theme.Gray80
import com.into.websoso.core.designsystem.theme.WebsosoTheme
import com.into.websoso.core.resource.R
import com.into.websoso.domain.collection.model.CollectionNovel
import com.into.websoso.feature.collection.component.CollectionCardContainer
import com.into.websoso.feature.collection.component.CollectionCardHeader
import com.into.websoso.feature.collection.component.CollectionCovers

private const val FEED_COVER_COUNT = 5

/**
 * 피드 상세에 붙는 연결 컬렉션 카드입니다. 컬렉션 목록 카드와 같은 모양(이름 >, 설명 · 작품 N, 표지 줄)이고,
 * 누르면 [onClick]으로 컬렉션 상세 이동을 맡깁니다.
 */
@Composable
fun FeedLinkedCollectionCard(
    name: String,
    description: String?,
    novelCount: Int,
    novelImageUrls: List<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CollectionCardContainer(
        modifier
            .fillMaxWidth()
            .debouncedClickable(role = Role.Button, onClick = onClick),
    ) {
        CollectionCardHeader(
            name = name,
            description = description,
            novelCount = novelCount,
        )
        // 피드 상세 응답은 표지 주소만 주므로, 목록 카드의 표지 줄에 넘길 수 있게 작품 모양으로 감싼다.
        CollectionCovers(
            novels = novelImageUrls.mapIndexed { index, imageUrl ->
                CollectionNovel(id = index.toLong(), title = "", imageUrl = imageUrl, author = "")
            },
            coverCount = FEED_COVER_COUNT,
        )
    }
}

/**
 * 피드에 연결했지만 삭제·비공개·차단으로 볼 수 없는 컬렉션의 안내 카드입니다. 누를 수 없습니다.
 */
@Composable
fun FeedUnavailableCollectionCard(modifier: Modifier = Modifier) {
    CollectionCardContainer(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.feed_collection_unavailable_title),
                color = Gray300,
                style = WebsosoTheme.typography.title2,
            )
            Text(
                text = stringResource(R.string.feed_collection_unavailable_description),
                color = Gray200,
                style = WebsosoTheme.typography.label1,
            )
        }
        // Figma: 위아래 20 + 아이콘 48 = 높이 88, 모서리 10, gray.80
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Gray80),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_collection_empty),
                contentDescription = null,
                modifier = Modifier.size(39.dp, 48.dp),
            )
        }
    }
}
