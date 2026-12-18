package com.into.websoso.feature.collection.model

/** 피드에 연결할 컬렉션입니다. 컬렉션 불러오기 바텀시트에 넘기는 처음 선택이자 돌려받는 결과입니다. */
data class LinkableCollection(
    val id: Long,
    val name: String,
)
