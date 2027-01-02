package com.into.websoso.core.network.common

import android.content.Context
import android.net.Uri
import com.into.websoso.core.network.di.NetworkModule.CONNECT_TIME_LIMIT
import com.into.websoso.core.network.di.NetworkModule.READ_TIME_LIMIT
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImageDownloader
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        suspend fun formatImageToUri(url: String): Result<Uri> =
            withContext(Dispatchers.IO) {
                val connection = (URL(url).openConnection() as? HttpURLConnection)
                    ?: return@withContext Result.failure(IllegalStateException("Invalid HTTP connection"))
                // 사진 서버가 응답을 멈춰도 무한히 기다리지 않도록 API 클라이언트와 같은 시간 제한을 둔다.
                connection.connectTimeout = TimeUnit.SECONDS.toMillis(CONNECT_TIME_LIMIT).toInt()
                connection.readTimeout = TimeUnit.SECONDS.toMillis(READ_TIME_LIMIT).toInt()

                runCatching {
                    connection.connect()
                    connection.inputStream.use { inputStream ->
                        val file = File.createTempFile("image_", ".jpg", context.cacheDir)
                        FileOutputStream(file).use { output ->
                            inputStream.copyTo(output)
                        }
                        Uri.fromFile(file)
                    }
                }.also {
                    connection.disconnect()
                }
            }
    }
