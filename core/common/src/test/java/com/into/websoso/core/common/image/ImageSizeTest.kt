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

    // 아래 기대값은 구현 함수를 부르지 않고 분수로 따로 계산한 값이다.
    @Test
    fun `상자보다 크면 먼저 닿는 변을 상자에 맞추고 비율을 유지한다`() {
        assertEquals(ImageSize(1080, 2340), ImageSize(1440, 3120).scaledToFitBox(1080, 2400))
        assertEquals(ImageSize(360, 2400), ImageSize(1080, 7200).scaledToFitBox(1080, 2400))
        assertEquals(ImageSize(1080, 810), ImageSize(4000, 3000).scaledToFitBox(1080, 2400))
        // 2252 x 1080 / 2252 = 1080, 4000 x 1080 / 2252 = 1918.29
        assertEquals(ImageSize(1080, 1918), ImageSize(2252, 4000).scaledToFitBox(1080, 2400))
    }

    @Test
    fun `상자와 비율이 같으면 두 변이 모두 상자에 맞는다`() {
        assertEquals(ImageSize(1080, 2400), ImageSize(2160, 4800).scaledToFitBox(1080, 2400))
    }

    @Test
    fun `상자 안에 들어가면 키우지 않고 그대로 둔다`() {
        assertEquals(ImageSize(1080, 2400), ImageSize(1080, 2400).scaledToFitBox(1080, 2400))
        assertEquals(ImageSize(720, 960), ImageSize(720, 960).scaledToFitBox(1080, 2400))
    }

    @Test
    fun `상자에 맞출 때도 짧은 변이 1픽셀 아래로 내려가지 않는다`() {
        assertEquals(ImageSize(1, 2400), ImageSize(1, 10000).scaledToFitBox(1080, 2400))
        assertEquals(ImageSize(1080, 1), ImageSize(10000, 1).scaledToFitBox(1080, 2400))
    }

    @Test
    fun `변 길이와 상자 크기의 곱이 Int 범위를 넘어도 맞출 변을 바르게 고른다`() {
        // 1,000,000 x 2400 = 2,400,000,000 > Int.MAX_VALUE. Int로 곱하면 음수가 되어 세로를 맞추고 가로가 2667로 상자를 넘는다.
        assertEquals(ImageSize(1080, 972), ImageSize(1_000_000, 900_000).scaledToFitBox(1080, 2400))
        assertEquals(ImageSize(1080, 1080), ImageSize(Int.MAX_VALUE, Int.MAX_VALUE).scaledToFitBox(1080, 2400))
    }

    @Test
    fun `업로드 크기는 긴 변 1440과 화면 상자 1080x2400 중 픽셀을 더 많이 남기는 쪽이다`() {
        val expectations = listOf(
            ImageSize(3000, 4000) to ImageSize(1080, 1440), // 3:4 사진: 두 제한 결과가 같다
            ImageSize(2252, 4000) to ImageSize(1080, 1918), // 9:16 사진: 화면 상자
            ImageSize(4000, 3000) to ImageSize(1440, 1080), // 가로 사진: 긴 변
            ImageSize(3000, 3000) to ImageSize(1440, 1440), // 정사각형: 긴 변
            ImageSize(2878, 2878) to ImageSize(1440, 1440), // 정사각형 메모리 경계 입력
            ImageSize(1440, 3120) to ImageSize(1080, 2340), // QHD 캡처: 화면 상자
            ImageSize(1080, 2400) to ImageSize(1080, 2400), // FHD 캡처: 그대로
            ImageSize(1080, 7200) to ImageSize(360, 2400), // 긴 캡처: 화면 상자
            ImageSize(2158, 4796) to ImageSize(1080, 2400), // 세로 메모리 경계 입력
            ImageSize(720, 960) to ImageSize(720, 960), // 작은 사진: 그대로
            ImageSize(6000, 8000) to ImageSize(1080, 1440), // 48MP 사진
        )

        expectations.forEach { (source, expected) ->
            assertEquals("source=$source", expected, source.scaledForUpload(1440, 1080, 2400))
        }
    }

    @Test
    fun `3대4보다 조금이라도 길면 화면 상자, 조금이라도 넓으면 긴 변 제한을 쓴다`() {
        // 3000x4004: 긴 변 0.35964 -> 1079x1440, 상자 0.36 -> 1080x1441.44
        assertEquals(ImageSize(1080, 1441), ImageSize(3000, 4004).scaledForUpload(1440, 1080, 2400))
        // 3004x4000: 긴 변 0.36 -> 1081.44x1440, 상자 0.35952 -> 1080x1438.08
        assertEquals(ImageSize(1081, 1440), ImageSize(3004, 4000).scaledForUpload(1440, 1080, 2400))
    }

    @Test
    fun `업로드 크기는 원본보다 커지지 않는다`() {
        // 화면 상자 가로 1080보다 넓은 가로 이미지도 긴 변이 1440 이하면 줄이지 않는다.
        assertEquals(ImageSize(1200, 900), ImageSize(1200, 900).scaledForUpload(1440, 1080, 2400))
        assertEquals(ImageSize(1440, 1440), ImageSize(1440, 1440).scaledForUpload(1440, 1080, 2400))
        assertEquals(ImageSize(1, 1), ImageSize(1, 1).scaledForUpload(1440, 1080, 2400))
    }

    @Test
    fun `업로드 크기는 극단적인 비율에서도 0이 되지 않고 비율 오차가 1픽셀 안이다`() {
        assertEquals(ImageSize(1, 2400), ImageSize(1, 10000).scaledForUpload(1440, 1080, 2400))
        assertEquals(ImageSize(1440, 1), ImageSize(10000, 1).scaledForUpload(1440, 1080, 2400))

        val source = ImageSize(1179, 1747)
        val scaled = source.scaledForUpload(1440, 1080, 2400)
        // 1747 x 1080 / 1179 = 1600.31
        assertEquals(ImageSize(1080, 1600), scaled)
        val idealHeight = source.height * scaled.width.toDouble() / source.width
        assertTrue(abs(scaled.height - idealHeight) <= 0.5)
    }

    @Test
    fun `업로드 크기 계산은 아주 큰 크기에서도 넘치지 않는다`() {
        assertEquals(ImageSize(1440, 1296), ImageSize(1_000_000, 900_000).scaledForUpload(1440, 1080, 2400))
        assertEquals(ImageSize(1440, 1440), ImageSize(Int.MAX_VALUE, Int.MAX_VALUE).scaledForUpload(1440, 1080, 2400))
    }
}
