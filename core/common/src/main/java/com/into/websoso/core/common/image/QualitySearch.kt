package com.into.websoso.core.common.image

/**
 * 인코딩 결과가 [maxBytes] 이하가 되는 가장 높은 품질을 [minQuality]~[maxQuality] 범위에서 찾습니다.
 *
 * - [maxQuality]로 먼저 인코딩하고, 이미 [maxBytes] 이하면 바로 반환합니다.
 * - 그렇지 않으면 [minQuality]~([maxQuality] - 1)을 이진 탐색합니다.
 *   그래서 인코딩 횟수는 1 + (범위 크기의 log2 내림 + 1)을 넘지 않습니다. 5~100이면 최대 8번입니다.
 * - 용량이 품질에 따라 단조롭게 변하지 않아도, 실제로 인코딩해서 [maxBytes] 이하로 확인한 품질 중
 *   가장 높은 것을 반환합니다. 탐색하지 않은 품질은 확인하지 않으므로, 이 경우 전체 범위에서 가장 높은 품질이라는 보장은 없습니다.
 * - [minQuality]로도 [maxBytes]를 넘으면 [minQuality]의 결과를 그대로 반환합니다.
 *
 * @param encode 품질을 받아 인코딩한 바이트를 반환합니다. 반환한 바이트는 그대로 결과로 쓰이며 다시 인코딩하지 않습니다.
 */
internal fun searchHighestQuality(
    maxBytes: Long,
    minQuality: Int,
    maxQuality: Int,
    encode: (quality: Int) -> ByteArray,
): QualitySearchResult {
    require(minQuality <= maxQuality) { "minQuality($minQuality)는 maxQuality($maxQuality) 이하여야 합니다." }

    var encodeCount = 0

    fun encodeAt(quality: Int): ByteArray {
        encodeCount++
        return encode(quality)
    }

    val highest = encodeAt(maxQuality)
    if (highest.size <= maxBytes) return QualitySearchResult(maxQuality, highest, encodeCount)

    var best: Pair<Int, ByteArray>? = null
    var lowest: Pair<Int, ByteArray> = maxQuality to highest
    var low = minQuality
    var high = maxQuality - 1
    while (low <= high) {
        val quality = (low + high) / 2
        val bytes = encodeAt(quality)
        if (quality < lowest.first) lowest = quality to bytes
        if (bytes.size <= maxBytes) {
            best = quality to bytes
            low = quality + 1
        } else {
            high = quality - 1
        }
    }

    val (quality, bytes) = best ?: lowest
    return QualitySearchResult(quality, bytes, encodeCount)
}
