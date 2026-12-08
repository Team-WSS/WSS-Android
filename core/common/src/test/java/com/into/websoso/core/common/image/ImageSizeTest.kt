package com.into.websoso.core.common.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ImageSizeTest {
    @Test
    fun `가로 사진은 가로를 목표 긴 변에 맞추고 비율을 유지한다`() {
        assertEquals(ImageSize(1440, 1080), ImageSize(4000, 3000).scaledToFit(1440))
    }

    @Test
    fun `세로 사진은 세로를 목표 긴 변에 맞추고 비율을 유지한다`() {
        // ImageDecoder는 EXIF 회전을 적용한 방향으로 크기를 알려 주므로, 회전값 6인 4000x3000 사진은 3000x4000으로 들어온다.
        assertEquals(ImageSize(1080, 1440), ImageSize(3000, 4000).scaledToFit(1440))
    }

    @Test
    fun `나누어떨어지지 않으면 짧은 변을 반올림해 비율 오차를 1픽셀 안으로 둔다`() {
        val source = ImageSize(2252, 4000)

        val scaled = source.scaledToFit(1440)

        // 2252 x 0.36 = 810.72
        assertEquals(ImageSize(811, 1440), scaled)
        val idealWidth = source.width * scaled.height.toDouble() / source.height
        assertTrue(abs(scaled.width - idealWidth) <= 0.5)
    }

    @Test
    fun `긴 변이 목표 이하면 키우지 않고 그대로 둔다`() {
        assertEquals(ImageSize(1179, 1747), ImageSize(1179, 1747).scaledToFit(1920))
        assertEquals(ImageSize(1440, 1080), ImageSize(1440, 1080).scaledToFit(1440))
    }

    @Test
    fun `정사각형은 두 변 모두 목표에 맞춘다`() {
        assertEquals(ImageSize(1440, 1440), ImageSize(2000, 2000).scaledToFit(1440))
    }

    @Test
    fun `아주 길쭉한 이미지도 짧은 변이 1픽셀 아래로 내려가지 않는다`() {
        assertEquals(ImageSize(1, 1440), ImageSize(1, 10000).scaledToFit(1440))
    }
}
