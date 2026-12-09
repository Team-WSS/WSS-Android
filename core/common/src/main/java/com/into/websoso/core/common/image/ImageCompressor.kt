package com.into.websoso.core.common.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImageCompressor
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        suspend fun compressUris(
            uris: List<Uri>,
            size: Double = DEFAULT_MAX_IMAGE_SIZE,
        ): List<Uri> =
            withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        val bitmap = decodeScaledBitmap(uri)
                        val result = searchHighestQuality(
                            maxBytes = (size * MB).toLong(),
                            minQuality = MIN_QUALITY,
                            maxQuality = MAX_QUALITY,
                        ) { quality -> bitmap.encodeJpeg(quality) }
                        bitmap.recycle()

                        val compressedFile = File.createTempFile("compressed_", ".jpg", context.cacheDir)
                        FileOutputStream(compressedFile).use {
                            it.write(result.bytes)
                        }

                        Uri.fromFile(compressedFile)
                    }.onFailure {
                        it.printStackTrace()
                    }.getOrNull()
                }
            }

        /**
         * 긴 변 [MAX_LONG_SIDE] 제한과 화면 상자 [MAX_SCREEN_WIDTH]×[MAX_SCREEN_HEIGHT] 제한 중 픽셀을 더 많이 남기는 크기로 디코딩 단계에서 줄입니다.
         * 세로로 긴 화면 캡처가 화면보다 작게 줄어 글자가 흐려지지 않도록 화면 상자 제한을 함께 봅니다.
         * ImageDecoder는 EXIF 회전을 적용한 방향으로 크기를 알려 주고 디코딩하므로 따로 회전하지 않습니다.
         */
        private fun decodeScaledBitmap(uri: Uri): Bitmap =
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val target = ImageSize(info.size.width, info.size.height)
                    .scaledForUpload(MAX_LONG_SIDE, MAX_SCREEN_WIDTH, MAX_SCREEN_HEIGHT)
                decoder.setTargetSize(target.width, target.height)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }

        private fun Bitmap.encodeJpeg(quality: Int): ByteArray =
            ByteArrayOutputStream().use { outputStream ->
                compress(Bitmap.CompressFormat.JPEG, quality, outputStream)
                outputStream.toByteArray()
            }

        companion object {
            private const val MAX_QUALITY: Int = 100
            private const val MIN_QUALITY: Int = 5
            private const val MAX_LONG_SIDE: Int = 1440

            // 서비스 기준 화면(FHD 1080×2400). 실제 기기 분포를 확인한 값이 아니라 정한 가정이며, 기준이 바뀌면 이 두 값만 고친다.
            private const val MAX_SCREEN_WIDTH: Int = 1080
            private const val MAX_SCREEN_HEIGHT: Int = 2400
            private const val DEFAULT_MAX_IMAGE_SIZE: Double = 0.25
            private const val MB: Double = (1024 * 1024).toDouble()
        }
    }
