package com.into.websoso.feature.collection.model

/**
 * 컬렉션 불러오기 바텀시트의 선택 상태입니다.
 * 한 번에 하나만 고를 수 있고, 컬렉션 ID로 기억해 탭을 바꿔도 선택이 유지됩니다.
 */
internal data class CollectionLinkSelection(
    val selected: LinkableCollection? = null,
) {
    fun isSelected(item: CollectionLinkItem): Boolean = selected?.id == item.id

    /** 고른 카드를 다시 누르면 선택을 풀고, 다른 카드를 누르면 그 카드로 바꿉니다. */
    fun click(item: CollectionLinkItem): CollectionLinkSelection =
        if (isSelected(item)) {
            CollectionLinkSelection()
        } else {
            CollectionLinkSelection(LinkableCollection(id = item.id, name = item.name))
        }
}
