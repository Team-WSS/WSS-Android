package com.into.websoso.ui.createFeed.model

import android.net.Uri

/**
 * 피드 수정 화면에서 서버에 이미 있던 사진의 불러오기 상태입니다.
 */
sealed interface ExistingImagesState {
    /** 기존 사진을 다 불러왔거나 불러올 사진이 없어, 저장하거나 사진을 추가할 수 있는 상태인지 여부입니다. */
    val isReady: Boolean
        get() = this == None || this is Loaded

    /** 새 글 작성이라 불러올 기존 사진이 없습니다. */
    data object None : ExistingImagesState

    /** 서버에서 피드를 조회해 기존 사진을 내려받고 압축하는 중입니다. */
    data object Loading : ExistingImagesState

    /** 기존 사진을 모두 불러왔습니다. 서버의 사진이 0장이면 빈 목록입니다. 사용자가 지운 사진은 목록에서 빠집니다. */
    data class Loaded(
        val images: List<Uri>,
    ) : ExistingImagesState

    /** 피드 조회, 다운로드, 압축 중 하나라도 실패했습니다. */
    data object Failed : ExistingImagesState
}
