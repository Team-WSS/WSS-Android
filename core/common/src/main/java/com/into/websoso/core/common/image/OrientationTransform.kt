package com.into.websoso.core.common.image

/**
 * EXIF orientation 값(1~8)을 사진이 바르게 보이도록 만드는 변환으로 나타냅니다.
 *
 * 시계 방향 회전([rotationDegrees])을 먼저 적용하고, 그다음 좌우 반전([isFlippedHorizontally])을 적용합니다.
 */
internal data class OrientationTransform(
    val rotationDegrees: Int,
    val isFlippedHorizontally: Boolean,
) {
    val isIdentity: Boolean
        get() = rotationDegrees == 0 && !isFlippedHorizontally

    companion object {
        private const val FLIP_HORIZONTAL: Int = 2
        private const val ROTATE_180: Int = 3
        private const val FLIP_VERTICAL: Int = 4
        private const val TRANSPOSE: Int = 5
        private const val ROTATE_90: Int = 6
        private const val TRANSVERSE: Int = 7
        private const val ROTATE_270: Int = 8

        /**
         * EXIF orientation 값을 변환으로 바꿉니다. 값이 없거나(0) 범위를 벗어나면 변환하지 않습니다.
         */
        fun from(exifOrientation: Int): OrientationTransform =
            when (exifOrientation) {
                FLIP_HORIZONTAL -> OrientationTransform(rotationDegrees = 0, isFlippedHorizontally = true)
                ROTATE_180 -> OrientationTransform(rotationDegrees = 180, isFlippedHorizontally = false)
                FLIP_VERTICAL -> OrientationTransform(rotationDegrees = 180, isFlippedHorizontally = true)
                TRANSPOSE -> OrientationTransform(rotationDegrees = 90, isFlippedHorizontally = true)
                ROTATE_90 -> OrientationTransform(rotationDegrees = 90, isFlippedHorizontally = false)
                TRANSVERSE -> OrientationTransform(rotationDegrees = 270, isFlippedHorizontally = true)
                ROTATE_270 -> OrientationTransform(rotationDegrees = 270, isFlippedHorizontally = false)
                else -> OrientationTransform(rotationDegrees = 0, isFlippedHorizontally = false)
            }
    }
}
