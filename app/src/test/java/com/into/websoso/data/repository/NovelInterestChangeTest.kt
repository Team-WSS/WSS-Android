package com.into.websoso.data.repository

import com.into.websoso.data.library.LibraryChanges
import com.into.websoso.data.remote.api.NovelApi
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import java.io.IOException

class NovelInterestChangeTest {
    @Test
    fun `관심 등록과 해제가 각각 성공하면 서재 변경을 기록한다`() =
        runTest {
            val repository = repository { 204 }

            val beforeAdd = LibraryChanges.checkpoint()
            repository.saveUserInterest(44, true)
            assertEquals(true, LibraryChanges.changedSince(beforeAdd))

            val beforeRemove = LibraryChanges.checkpoint()
            repository.saveUserInterest(44, false)
            assertEquals(true, LibraryChanges.changedSince(beforeRemove))
        }

    @Test
    fun `관심 저장이 서버에서 거절되면 변경을 기록하지 않는다`() =
        runTest {
            val repository = repository { 403 }
            val checkpoint = LibraryChanges.checkpoint()

            val error = runCatching { repository.saveUserInterest(44, true) }.exceptionOrNull()

            assertEquals(403, (error as HttpException).code())
            assertEquals(false, LibraryChanges.changedSince(checkpoint))
        }

    @Test
    fun `관심 저장 응답을 받지 못하면 변경 여부는 미확정이다`() =
        runTest {
            val repository = repository { throw IOException("Connection lost") }
            val checkpoint = LibraryChanges.checkpoint()

            val error = runCatching { repository.saveUserInterest(44, false) }.exceptionOrNull()

            assertTrue(error is IOException)
            assertNull(LibraryChanges.changedSince(checkpoint))
        }

    private fun repository(statusCode: () -> Int): NovelRepository {
        val client = OkHttpClient
            .Builder()
            .addInterceptor { chain ->
                Response
                    .Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(statusCode())
                    .message("Test response")
                    .body("".toResponseBody())
                    .build()
            }.build()
        val api = Retrofit
            .Builder()
            .baseUrl("https://example.invalid/")
            .client(client)
            .build()
            .create(NovelApi::class.java)
        return NovelRepository(api)
    }
}
