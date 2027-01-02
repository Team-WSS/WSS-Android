package com.into.websoso.ui.createFeed.model

/**
 * 피드 작성·수정 화면에서 연결한 컬렉션입니다. 연결하지 않았으면 이 값이 없습니다(null).
 */
data class LinkedCollectionModel(
    val id: Long,
    val name: String,
)
