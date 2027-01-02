package com.into.websoso.feature.collection

import com.into.websoso.feature.collection.model.CollectionLinkItem
import com.into.websoso.feature.collection.model.CollectionLinkSelection
import com.into.websoso.feature.collection.model.LinkableCollection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionLinkSelectionTest {
    @Test
    fun `처음에는 아무것도 고르지 않아 연결할 컬렉션이 없다`() {
        assertNull(CollectionLinkSelection().selected)
    }

    @Test
    fun `이미 연결한 컬렉션을 처음 선택으로 받는다`() {
        val selection = CollectionLinkSelection(LinkableCollection(id = 1L, name = "회빙환"))

        assertTrue(selection.isSelected(item(id = 1L)))
        assertFalse(selection.isSelected(item(id = 2L)))
    }

    @Test
    fun `카드를 누르면 그 컬렉션 하나만 고른다`() {
        val selection = CollectionLinkSelection()
            .click(item(id = 1L, name = "회빙환"))
            .click(item(id = 2L, name = "로판"))

        assertEquals(LinkableCollection(id = 2L, name = "로판"), selection.selected)
        assertFalse(selection.isSelected(item(id = 1L)))
    }

    @Test
    fun `고른 카드를 다시 누르면 선택이 풀린다`() {
        val selection = CollectionLinkSelection()
            .click(item(id = 1L))
            .click(item(id = 1L))

        assertNull(selection.selected)
    }

    @Test
    fun `탭을 바꿔도 같은 ID의 카드는 고른 상태로 보인다`() {
        // 내 컬렉션 탭에서 고른 공개 컬렉션이 전체 컬렉션 탭에도 있다.
        val selection = CollectionLinkSelection().click(item(id = 1L, name = "회빙환"))
        val sameCollectionInPublicTab = item(id = 1L, name = "회빙환", description = "전체 탭 카드")

        assertTrue(selection.isSelected(sameCollectionInPublicTab))
        assertEquals(LinkableCollection(id = 1L, name = "회빙환"), selection.selected)
    }

    @Test
    fun `나만 보는 컬렉션은 고를 수 없고 기존 선택을 그대로 둔다`() {
        val privateCollection = item(id = 3L, isPublic = false)
        val selection = CollectionLinkSelection().click(item(id = 1L))

        assertFalse(selection.isSelectable(privateCollection))
        assertEquals(selection, selection.click(privateCollection))
        assertNull(CollectionLinkSelection().click(privateCollection).selected)
    }

    @Test
    fun `공개 컬렉션은 고를 수 있다`() {
        assertTrue(CollectionLinkSelection().isSelectable(item(id = 1L, isPublic = true)))
    }

    private fun item(
        id: Long,
        name: String = "컬렉션$id",
        description: String? = null,
        isPublic: Boolean = true,
    ): CollectionLinkItem =
        CollectionLinkItem(
            id = id,
            name = name,
            description = description,
            novelCount = 1,
            novels = emptyList(),
            isPublic = isPublic,
        )
}
