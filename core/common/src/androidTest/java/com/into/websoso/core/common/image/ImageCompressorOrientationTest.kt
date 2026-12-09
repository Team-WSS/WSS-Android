package com.into.websoso.core.common.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File
import kotlin.math.abs

@RunWith(Parameterized::class)
class ImageCompressorOrientationTest(
    private val orientation: Int,
) {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun compressUris_returnsUprightImage_scaledByRotatedSize() {
        val expected = decodeAsset(EXPECTED_ASSET)
        val upright = ImageSize(expected.width, expected.height)
        val source = copyAssetToCache(SOURCE_ASSET.format(orientation))

        // 테스트 사진 자체가 의도한 조건인지 먼저 확인한다. 5~8은 가로세로가 바뀐 채 저장돼 있다.
        assertEquals(orientation, readExifOrientation(source))
        val expectedStored = if (orientation >= FIRST_TRANSPOSED) ImageSize(upright.height, upright.width) else upright
        assertEquals(expectedStored, storedSize(source))

        val output = runBlocking { ImageCompressor(context).compressUris(listOf(Uri.fromFile(source))) }.single()
        val result = requireNotNull(BitmapFactory.decodeFile(output.path))

        // 크기: 회전 후 크기 기준으로 긴 변을 맞춘다. 저장 크기로 계산하면 5~8에서 가로세로가 어긋난다.
        assertEquals(upright.scaledToFit(MAX_LONG_SIDE), ImageSize(result.width, result.height))

        // 방향: 크기가 같으면서 틀린 방향은 좌우 반전, 상하 반전, 180도 회전 셋뿐이다.
        val reference = Bitmap.createScaledBitmap(expected, result.width, result.height, true)
        val distances = Variant.entries.associateWith { meanAbsoluteDifference(result, reference.transformed(it)) }
        val correct = distances.getValue(Variant.IDENTITY)
        val nearestWrong = distances.filterKeys { it != Variant.IDENTITY }.values.min()
        assertTrue("orientation=$orientation distances=$distances", correct * MARGIN < nearestWrong)
    }

    private fun decodeAsset(name: String): Bitmap =
        instrumentation.context.assets
            .open(name)
            .use { requireNotNull(BitmapFactory.decodeStream(it)) }

    private fun copyAssetToCache(name: String): File =
        File(context.cacheDir, name.substringAfterLast('/')).also { file ->
            instrumentation.context.assets.open(name).use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
        }

    private fun readExifOrientation(file: File): Int =
        ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)

    private fun storedSize(file: File): ImageSize {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        return ImageSize(options.outWidth, options.outHeight)
    }

    private fun Bitmap.transformed(variant: Variant): Bitmap {
        val matrix = Matrix().apply {
            when (variant) {
                Variant.IDENTITY -> Unit
                Variant.FLIP_HORIZONTAL -> preScale(-1f, 1f)
                Variant.FLIP_VERTICAL -> preScale(1f, -1f)
                Variant.ROTATE_180 -> postRotate(180f)
            }
        }
        return Bitmap.createBitmap(this, 0, 0, width, height, matrix, false)
    }

    // RGB 채널별 절대 차이의 평균(0~255).
    private fun meanAbsoluteDifference(
        a: Bitmap,
        b: Bitmap,
    ): Double {
        val width = a.width
        val rowA = IntArray(width)
        val rowB = IntArray(width)
        var sum = 0L
        for (y in 0 until a.height) {
            a.getPixels(rowA, 0, width, 0, y, width, 1)
            b.getPixels(rowB, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                sum += abs((rowA[x] shr 16 and 0xFF) - (rowB[x] shr 16 and 0xFF)) +
                    abs((rowA[x] shr 8 and 0xFF) - (rowB[x] shr 8 and 0xFF)) +
                    abs((rowA[x] and 0xFF) - (rowB[x] and 0xFF))
            }
        }
        return sum.toDouble() / (width.toLong() * a.height * 3)
    }

    private enum class Variant { IDENTITY, FLIP_HORIZONTAL, FLIP_VERTICAL, ROTATE_180 }

    companion object {
        private const val SOURCE_ASSET = "exif_orientation/orientation_%d.jpg"
        private const val EXPECTED_ASSET = "exif_orientation/expected_upright.png"
        private const val FIRST_TRANSPOSED = 5
        private const val MAX_LONG_SIDE = 1440
        private const val MARGIN = 3

        @JvmStatic
        @Parameterized.Parameters(name = "orientation={0}")
        fun orientations(): List<Int> = (1..8).toList()
    }
}
