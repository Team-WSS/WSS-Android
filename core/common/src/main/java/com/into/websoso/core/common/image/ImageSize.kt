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

    /**
     * 가로세로 비율을 유지하면서 [maxWidth]×[maxHeight] 상자 안에 들어가도록 줄인 크기를 반환합니다.
     * 이미 상자 안에 들어가면 키우지 않고 그대로 반환합니다.
     */
    fun scaledToFitBox(
        maxWidth: Int,
        maxHeight: Int,
    ): ImageSize {
        if (width <= maxWidth && height <= maxHeight) return this

        // width/height >= maxWidth/maxHeight면 가로가 먼저 상자에 닿는다. Int 곱은 넘칠 수 있어 Long으로 비교한다.
        return if (width.toLong() * maxHeight >= height.toLong() * maxWidth) {
            ImageSize(width = maxWidth, height = scaledSide(height, maxWidth.toDouble() / width))
        } else {
            ImageSize(width = scaledSide(width, maxHeight.toDouble() / height), height = maxHeight)
        }
    }

    /**
     * 긴 변 제한([maxLongSide])과 화면 상자 제한([maxWidth]×[maxHeight])을 각각 적용하고, 픽셀을 더 많이 남기는 크기를 반환합니다.
     * 가로·정사각형 이미지는 긴 변 제한이, 세로로 긴 이미지는 화면 상자 제한이 더 크게 남깁니다. 같으면 긴 변 제한 결과를 씁니다.
     */
    fun scaledForUpload(
        maxLongSide: Int,
        maxWidth: Int,
        maxHeight: Int,
    ): ImageSize {
        val byLongSide = scaledToFit(maxLongSide)
        val byBox = scaledToFitBox(maxWidth, maxHeight)
        return if (byBox.pixelCount > byLongSide.pixelCount) byBox else byLongSide
    }

    private val pixelCount: Long
        get() = width.toLong() * height

    private fun scaledSide(
        side: Int,
        scale: Double,
    ): Int = max(1, (side * scale).roundToInt())
}
