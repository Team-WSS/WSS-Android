package com.into.websoso.feature.collection

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.into.websoso.core.common.extensions.debouncedClickable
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
