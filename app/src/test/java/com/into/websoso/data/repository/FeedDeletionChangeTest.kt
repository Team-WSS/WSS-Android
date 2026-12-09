package com.into.websoso.data.repository

import com.into.websoso.data.library.LibraryChanges
import com.into.websoso.data.remote.api.FeedApi
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit

class FeedDeletionChangeTest {
    @Test
    fun `피드 삭제가 성공하면 서재 변경을 기록하고 거절되면 기록하지 않는다`() =
        runTest {
            val requests = mutableListOf<String>()
            val serverFeeds = mutableSetOf("/feeds/44")
            val client = OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    requests += "${request.method} ${request.url.encodedPath}"
                    val deleted = request.method == "DELETE" && serverFeeds.remove(request.url.encodedPath)
                    Response
                        .Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(if (deleted) 204 else 404)
                        .message(if (deleted) "No Content" else "Not Found")
                        .body("".toResponseBody())
                        .build()
                }.build()
            val api = Retrofit
                .Builder()
                .baseUrl("https://example.invalid/")
                .client(client)
                .build()
                .create(FeedApi::class.java)
            val repository = FeedRepository(api)

            val beforeDelete = LibraryChanges.checkpoint()
            repository.saveRemovedFeed(44L)
            assertEquals(true, LibraryChanges.changedSince(beforeDelete))

            val beforeRetry = LibraryChanges.checkpoint()
            repository.saveRemovedFeed(44L)
            assertEquals(false, LibraryChanges.changedSince(beforeRetry))
            assertEquals(listOf("DELETE /feeds/44", "DELETE /feeds/44"), requests)
        }
}
