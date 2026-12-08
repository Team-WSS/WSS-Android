package com.into.websoso.core.common.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrientationTransformTest {
    // 가로세로가 다르고 모든 칸이 다른 값이라 회전 방향과 반전 여부가 섞이지 않는다.
    private val visual: Grid = listOf(
        listOf(1, 2, 3),
        listOf(4, 5, 6),
    )

    @Test
    fun `EXIF 정의대로 저장된 사진에 변환을 적용하면 1부터 8까지 모두 원래 모습으로 돌아온다`() {
        (1..8).forEach { orientation ->
            val stored = storeAsExif(visual, orientation)

            val restored = OrientationTransform.from(orientation).applyTo(stored)

            assertEquals("orientation=$orientation", visual, restored)
        }
    }

    @Test
    fun `orientation 6은 시계 방향 90도 회전이다`() {
        assertEquals(
            OrientationTransform(rotationDegrees = 90, isFlippedHorizontally = false),
            OrientationTransform.from(6),
        )
    }

    @Test
    fun `orientation 값이 없거나 범위를 벗어나면 변환하지 않는다`() {
        listOf(0, 1, 9, -1).forEach { orientation ->
            assertTrue("orientation=$orientation", OrientationTransform.from(orientation).isIdentity)
        }
    }

    /**
     * EXIF 2.3 정의(0번째 행과 0번째 열이 화면의 어느 변인지)대로, 바르게 보이는 사진이 파일에 어떻게 저장되는지 만든다.
     */
    private fun storeAsExif(
        visual: Grid,
        orientation: Int,
    ): Grid {
        val height = visual.size
        val width = visual[0].size
        return when (orientation) {
            1 -> visual
            2 -> grid(height, width) { r, c -> visual[r][width - 1 - c] }
            3 -> grid(height, width) { r, c -> visual[height - 1 - r][width - 1 - c] }
            4 -> grid(height, width) { r, c -> visual[height - 1 - r][c] }
            5 -> grid(width, height) { r, c -> visual[c][r] }
            6 -> grid(width, height) { r, c -> visual[c][width - 1 - r] }
            7 -> grid(width, height) { r, c -> visual[height - 1 - c][width - 1 - r] }
            8 -> grid(width, height) { r, c -> visual[height - 1 - c][r] }
            else -> error("orientation=$orientation")
        }
    }

    /**
     * Android Matrix의 postRotate 뒤 postScale(-1, 1)과 같은 순서로 적용한다.
     */
    private fun OrientationTransform.applyTo(stored: Grid): Grid {
        var result = stored
        repeat(rotationDegrees / 90) { result = rotateClockwise(result) }
        if (isFlippedHorizontally) result = result.map { it.reversed() }
        return result
    }

    private fun rotateClockwise(source: Grid): Grid = grid(source[0].size, source.size) { r, c -> source[source.size - 1 - c][r] }

    private fun grid(
        rows: Int,
        columns: Int,
        valueAt: (row: Int, column: Int) -> Int,
    ): Grid = List(rows) { r -> List(columns) { c -> valueAt(r, c) } }
}

private typealias Grid = List<List<Int>>
