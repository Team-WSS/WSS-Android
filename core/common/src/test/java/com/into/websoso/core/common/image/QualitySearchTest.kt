package com.into.websoso.core.common.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class QualitySearchTest {
    @Test
    fun `용량이 품질에 따라 단조롭게 늘면 목표 이하가 되는 가장 높은 품질을 찾는다`() {
        val encoder = FakeEncoder { quality -> quality * 1_000 }

        val result = search(maxBytes = 50_500, encoder = encoder)

        assertEquals(50, result.quality)
        assertEquals(50_000, result.bytes.size)
    }

    @Test
    fun `찾은 품질의 바이트는 다시 인코딩하지 않고 인코더가 만든 결과를 그대로 쓴다`() {
        val encoder = FakeEncoder { quality -> quality * 1_000 }

        val result = search(maxBytes = 50_500, encoder = encoder)

        assertEquals(encoder.calls.size, result.encodeCount)
        assertSame(encoder.lastResultOf(result.quality), result.bytes)
    }

    @Test
    fun `품질 100에서 이미 목표 이하면 한 번만 인코딩하고 100을 쓴다`() {
        val encoder = FakeEncoder { quality -> quality * 100 }

        val result = search(maxBytes = 262_144, encoder = encoder)

        assertEquals(100, result.quality)
        assertEquals(1, result.encodeCount)
        assertEquals(listOf(100), encoder.calls)
    }

    @Test
    fun `최저 품질로도 목표를 넘으면 최저 품질의 결과를 그대로 쓴다`() {
        val encoder = FakeEncoder { quality -> 300_000 + quality }

        val result = search(maxBytes = 262_144, encoder = encoder)

        assertEquals(MIN_QUALITY, result.quality)
        assertEquals(300_000 + MIN_QUALITY, result.bytes.size)
        assertTrue(MIN_QUALITY in encoder.calls)
    }

    @Test
    fun `용량이 단조롭지 않아도 목표를 넘는 결과는 고르지 않고 확인한 후보 중 가장 높은 품질을 쓴다`() {
        // 60~65에서만 용량이 튄다. 실제 최적은 70이지만 이진 탐색은 튀는 구간에 막혀 70을 확인하지 못한다.
        val encoder = FakeEncoder { quality -> if (quality in 60..65) 1_000_000 else quality * 1_000 }
        val maxBytes = 70_500L

        val result = search(maxBytes = maxBytes, encoder = encoder)

        assertTrue(result.bytes.size <= maxBytes)
        val bestTried = encoder.calls.filter { encoder.sizeOf(it) <= maxBytes }.max()
        assertEquals(bestTried, result.quality)
    }

    @Test
    fun `인코딩 횟수는 목표 용량과 관계없이 8번을 넘지 않는다`() {
        val encoder = FakeEncoder { quality -> quality * 1_000 }

        (0L..110_000L step 500).forEach { maxBytes ->
            encoder.calls.clear()

            val result = search(maxBytes = maxBytes, encoder = encoder)

            assertTrue("maxBytes=$maxBytes encodes=${result.encodeCount}", result.encodeCount <= 8)
        }
    }

    private fun search(
        maxBytes: Long,
        encoder: FakeEncoder,
    ): QualitySearchResult =
        searchHighestQuality(
            maxBytes = maxBytes,
            minQuality = MIN_QUALITY,
            maxQuality = MAX_QUALITY,
            encode = encoder::encode,
        )

    private class FakeEncoder(
        val sizeOf: (quality: Int) -> Int,
    ) {
        val calls = mutableListOf<Int>()
        private val results = mutableMapOf<Int, ByteArray>()

        fun encode(quality: Int): ByteArray {
            calls += quality
            return ByteArray(sizeOf(quality)).also { results[quality] = it }
        }

        fun lastResultOf(quality: Int): ByteArray = results.getValue(quality)
    }

    private companion object {
        const val MIN_QUALITY = 5
        const val MAX_QUALITY = 100
    }
}
