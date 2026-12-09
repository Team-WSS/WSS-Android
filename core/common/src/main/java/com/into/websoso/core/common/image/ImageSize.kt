package com.into.websoso.core.common.image

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 이미지의 가로×세로 픽셀 크기입니다.
 */
internal data class ImageSize(
    val width: Int,
    val height: Int,
) {
    /**
     * 가로세로 비율을 유지하면서 긴 변이 [maxLongSide]가 되도록 줄인 크기를 반환합니다.
     * 긴 변이 이미 [maxLongSide] 이하면 키우지 않고 그대로 반환합니다.
     */
    fun scaledToFit(maxLongSide: Int): ImageSize {
        val longSide = max(width, height)
        if (longSide <= maxLongSide) return this

        val scale = maxLongSide.toDouble() / longSide
        return if (width >= height) {
            ImageSize(width = maxLongSide, height = scaledSide(height, scale))
        } else {
            ImageSize(width = scaledSide(width, scale), height = maxLongSide)
        }
    }

    private fun scaledSide(
        side: Int,
        scale: Double,
    ): Int = max(1, (side * scale).roundToInt())
}
