package com.into.websoso.core.network.datasource.feed.model.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 피드 상세에 붙는 연결 컬렉션입니다. 목록 필드에 설명과 표지(최대 5개)가 더해집니다.
 * 사용할 수 없는 컬렉션(삭제·비공개·차단)은 isAvailable만 false이고 나머지는 모두 null입니다.
 * 서버가 필드를 빼도 파싱이 깨지지 않도록 모든 필드에 기본값을 둡니다.
 */
@Serializable
data class FeedDetailCollectionResponseDto(
    @SerialName("isAvailable")
    val isAvailable: Boolean? = null,
    @SerialName("collectionId")
    val collectionId: Long? = null,
    @SerialName("collectionName")
    val collectionName: String? = null,
    @SerialName("collectionDescription")
    val collectionDescription: String? = null,
    @SerialName("novelCount")
    val novelCount: Int? = null,
    @SerialName("novelImages")
    val novelImages: List<String>? = null,
)
