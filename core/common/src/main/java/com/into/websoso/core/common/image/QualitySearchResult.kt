package com.into.websoso.core.common.image

/**
 * 품질 탐색 결과입니다. [bytes]는 [quality]로 인코딩한 결과이고, [encodeCount]는 탐색하면서 인코딩한 횟수입니다.
 */
internal class QualitySearchResult(
    val quality: Int,
    val bytes: ByteArray,
    val encodeCount: Int,
)
