package com.into.websoso.feature.collection.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.into.websoso.core.common.extensions.debouncedClickable
import com.into.websoso.core.designsystem.theme.Gray200
import com.into.websoso.core.designsystem.theme.WebsosoTheme
import com.into.websoso.core.resource.R
import com.into.websoso.feature.collection.model.CollectionLinkItem

private const val LINK_COVER_COUNT = 5

/** 컬렉션 불러오기 바텀시트의 카드. 컬렉션 목록 카드와 같은 모양에 선택 표시를 더한다. */
@Composable
internal fun CollectionLinkCard(
    collection: CollectionLinkItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CollectionCardContainer(
        modifier
            .fillMaxWidth()
            .debouncedClickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = isSelected },
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.weight(1f)) {
                CollectionCardHeader(
                    name = collection.name,
                    description = collection.description,
                    novelCount = collection.novelCount,
                    showArrow = false,
                    descriptionStyle = WebsosoTheme.typography.label1,
                )
            }
            Image(
                imageVector = ImageVector.vectorResource(
                    if (isSelected) R.drawable.ic_terms_agreement_selected else R.drawable.ic_novel_unselected,
                ),
                contentDescription = null,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(24.dp),
            )
        }
        CollectionCovers(collection.novels, LINK_COVER_COUNT)
        if (!collection.isPublic) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_lock), null, tint = Gray200, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.collection_create_private), color = Gray200, style = WebsosoTheme.typography.label1)
            }
        }
    }
}
