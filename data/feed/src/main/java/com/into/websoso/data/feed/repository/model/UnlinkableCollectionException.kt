package com.into.websoso.data.feed.repository.model

/**
 * 피드에 연결하려는 컬렉션을 쓸 수 없어(비공개·차단·없음) 서버가 피드 저장을 거절했습니다.
 * 피드는 저장되지 않았으므로, 연결을 풀고 다시 저장하면 됩니다.
 */
class UnlinkableCollectionException(
    cause: Throwable,
) : Exception(cause) {
    companion object {
        /** 연결 불가를 뜻하는 서버 에러 코드입니다. 상태 코드가 아니라 본문의 code로 구분합니다. */
        val ERROR_CODES: Set<String> = setOf(
            "FEED-006", // 비공개 컬렉션
            "BLOCK-007", // 차단한(된) 사용자의 컬렉션
            "COLLECTION-001", // 없는 컬렉션
        )
    }
}
