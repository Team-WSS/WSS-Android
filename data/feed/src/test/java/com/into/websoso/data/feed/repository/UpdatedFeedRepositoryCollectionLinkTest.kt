package com.into.websoso.data.feed.repository

import com.into.websoso.core.network.datasource.feed.FeedApi
import com.into.websoso.data.feed.repository.model.UnlinkableCollectionException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class UpdatedFeedRepositoryCollectionLinkTest {
    private val api = CollectionLinkFeedApi()

    @Test
    fun `작성 요청의 feed 파트에 연결한 컬렉션 ID를 담는다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())

            repository.saveFeed("글", novelId = null, collectionId = 3L, isSpoiler = false, isPublic = true, images = emptyList())
            repository.saveFeed("글", novelId = null, collectionId = null, isSpoiler = false, isPublic = true, images = emptyList())

            assertTrue(api.feedParts[0].contains(""""collectionId":3"""))
            assertTrue(api.feedParts[1].contains(""""collectionId":null"""))
        }

    @Test
    fun `수정 요청은 연결을 풀면 collectionId를 null로 보낸다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())

            repository.saveEditedFeed(7L, "글", novelId = null, collectionId = 3L, isSpoiler = false, isPublic = true, images = emptyList())
            repository.saveEditedFeed(
                7L,
                "글",
                novelId = null,
                collectionId = null,
                isSpoiler = false,
                isPublic = true,
                images = emptyList(),
            )

            assertTrue(api.feedParts[0].contains(""""collectionId":3"""))
            assertTrue(api.feedParts[1].contains(""""collectionId":null"""))
        }

    @Test
    fun `작성 중 연결 불가 코드 3종은 연결 불가 예외로 바꾼다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())

            listOf(400 to "FEED-006", 403 to "BLOCK-007", 404 to "COLLECTION-001").forEach { (status, code) ->
                val serverError = httpException(status, code)
                api.error = serverError

                val result = runCatching {
                    repository.saveFeed("글", novelId = null, collectionId = 3L, isSpoiler = false, isPublic = true, images = emptyList())
                }

                val error = result.exceptionOrNull()
                assertTrue("$code → $error", error is UnlinkableCollectionException)
                // 저장은 저장소의 작업 공간에서 돌고 결과는 await로 받는다. 테스트(코루틴 디버그 모드)에서는 이때
                // 스택 추적을 붙이려고 예외를 한 겹 복사해 감싸므로, 감쌌는지와 상관없이 원래 서버 에러가 원인으로 남는지 본다.
                assertTrue("$code → $error", generateSequence(error) { it.cause }.any { it === serverError })
            }
        }

    @Test
    fun `수정 중 연결 불가 코드는 연결 불가 예외로 바꾸고 로컬 캐시와 목록을 그대로 둔다`() =
        runTest {
            api.feeds.feedsResponse = feedsResponseOf(feedResponse(feedId = 7L, isLiked = false, likeCount = 0))
            val repository = createRepository(api, FakePendingFeedLikeStore())
            repository.fetchFeeds(lastFeedId = 0L, size = 10, feedsOption = "ALL")
            val refreshes = mutableListOf<Unit>()
            backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                repository.feedRefreshEvent.collect { refreshes += it }
            }
            api.error = httpException(404, "COLLECTION-001")

            val result = runCatching {
                repository.saveEditedFeed(
                    7L,
                    "수정",
                    novelId = null,
                    collectionId = 3L,
                    isSpoiler = false,
                    isPublic = true,
                    images = emptyList(),
                )
            }

            runCurrent()
            assertTrue(result.exceptionOrNull() is UnlinkableCollectionException)
            assertEquals(0, refreshes.size)
            assertEquals(
                "content-7",
                repository.sosoAllFeeds.value
                    .feed(7L)
                    .content,
            )
        }

    @Test
    fun `다른 에러 코드는 그대로 던진다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())
            val serverError = httpException(400, "FEED-001")
            api.error = serverError

            val result = runCatching {
                repository.saveFeed("글", novelId = null, collectionId = 3L, isSpoiler = false, isPublic = true, images = emptyList())
            }

            assertSame(serverError, result.exceptionOrNull())
        }

    @Test
    fun `컬렉션을 연결하지 않은 저장은 같은 코드여도 그대로 던진다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())
            val serverError = httpException(403, "BLOCK-007")
            api.error = serverError

            val result = runCatching {
                repository.saveEditedFeed(
                    7L,
                    "글",
                    novelId = null,
                    collectionId = null,
                    isSpoiler = false,
                    isPublic = true,
                    images = emptyList(),
                )
            }

            assertSame(serverError, result.exceptionOrNull())
        }

    private fun httpException(
        status: Int,
        code: String,
    ): HttpException =
        HttpException(
            Response.error<Unit>(status, """{"code":"$code","message":"m"}""".toResponseBody("application/json".toMediaType())),
        )

    private class CollectionLinkFeedApi(
        val feeds: FakeFeedApi = FakeFeedApi(),
    ) : FeedApi by feeds {
        var error: Throwable? = null
        val feedParts = mutableListOf<String>()

        override suspend fun postFeed(
            feedRequestDto: MultipartBody.Part,
            images: List<MultipartBody.Part>?,
        ) {
            feedParts += feedRequestDto.readBody()
            error?.let { throw it }
        }

        override suspend fun putFeed(
            feedId: Long,
            feedRequestDto: MultipartBody.Part,
            images: List<MultipartBody.Part>?,
        ) {
            feedParts += feedRequestDto.readBody()
            error?.let { throw it }
        }

        private fun MultipartBody.Part.readBody(): String = Buffer().also { body.writeTo(it) }.readUtf8()
    }
}
