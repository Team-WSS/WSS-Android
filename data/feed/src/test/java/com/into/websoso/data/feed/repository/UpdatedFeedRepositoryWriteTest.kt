package com.into.websoso.data.feed.repository

import com.into.websoso.core.network.datasource.feed.FeedApi
import com.into.websoso.data.library.LibraryChanges
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.MultipartBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdatedFeedRepositoryWriteTest {
    private val api = WriteFeedApi()

    @Test
    fun `새 글이 저장되면 작품을 연결한 경우에만 서재 변경을 기록한다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())
            api.response.complete(Unit)

            val beforeUnlinked = LibraryChanges.checkpoint()
            repository.saveFeed("일상 글", novelId = null, collectionId = null, isSpoiler = false, isPublic = true, images = emptyList())
            assertEquals(1, api.postCalls)
            assertEquals(false, LibraryChanges.changedSince(beforeUnlinked))

            val beforeLinked = LibraryChanges.checkpoint()
            repository.saveFeed("작품 감상", novelId = 44L, collectionId = null, isSpoiler = false, isPublic = true, images = emptyList())
            assertEquals(2, api.postCalls)
            assertEquals(true, LibraryChanges.changedSince(beforeLinked))
        }

    @Test
    fun `작품을 연결해도 새 글 저장이 거절되면 서재 변경을 기록하지 않는다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())
            val rejection = IllegalStateException("Post rejected")
            api.response.completeExceptionally(rejection)
            val before = LibraryChanges.checkpoint()

            val result = runCatching {
                repository.saveFeed("작품 감상", novelId = 44L, collectionId = null, isSpoiler = false, isPublic = true, images = emptyList())
            }

            assertEquals(rejection.message, (result.exceptionOrNull() as? IllegalStateException)?.message)
            assertEquals(1, api.postCalls)
            assertEquals(false, LibraryChanges.changedSince(before))
        }

    @Test
    fun `기존 글의 작품 연결을 해제하면 서버 저장이 성공한 뒤에 로컬 캐시를 고치고 서재 변경을 확정한다`() =
        runTest {
            api.feeds.feedsResponse = feedsResponseOf(feedResponse(feedId = 7L, isLiked = false, likeCount = 0))
            val repository = createRepository(api, FakePendingFeedLikeStore())
            repository.fetchFeeds(lastFeedId = 0L, size = 10, feedsOption = "ALL")
            assertEquals(
                100L,
                repository.sosoAllFeeds.value
                    .feed(7L)
                    .novel.id,
            )
            val before = LibraryChanges.checkpoint()

            val save = async {
                repository.saveEditedFeed(
                    7L,
                    "수정한 글",
                    novelId = null,
                    collectionId = null,
                    isSpoiler = false,
                    isPublic = true,
                    images = emptyList(),
                )
            }
            runCurrent()
            val changed = async(start = CoroutineStart.UNDISPATCHED) { LibraryChanges.changedSince(before) }
            assertEquals(listOf(7L), api.putIds)
            assertFalse(save.isCompleted)
            assertFalse(changed.isCompleted)
            assertEquals(
                "content-7",
                repository.sosoAllFeeds.value
                    .feed(7L)
                    .content,
            )

            api.response.complete(Unit)
            save.await()
            assertEquals(true, changed.await())
            assertEquals(
                "수정한 글",
                repository.sosoAllFeeds.value
                    .feed(7L)
                    .content,
            )
        }

    @Test
    fun `작품이 연결된 기존 글의 본문을 저장하면 서재 변경을 기록한다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())
            api.response.complete(Unit)
            val before = LibraryChanges.checkpoint()

            repository.saveEditedFeed(
                7L,
                "수정한 감상",
                novelId = 44L,
                collectionId = null,
                isSpoiler = false,
                isPublic = true,
                images = emptyList(),
            )

            assertEquals(true, LibraryChanges.changedSince(before))
            assertEquals(listOf(7L), api.putIds)
        }

    @Test
    fun `기존 글의 서버 수정이 거절되면 예외를 전달하고 로컬 캐시와 서재 변경을 그대로 둔다`() =
        runTest {
            api.feeds.feedsResponse = feedsResponseOf(feedResponse(feedId = 7L, isLiked = false, likeCount = 0))
            val repository = createRepository(api, FakePendingFeedLikeStore())
            repository.fetchFeeds(lastFeedId = 0L, size = 10, feedsOption = "ALL")
            val rejection = IllegalStateException("Edit rejected")
            api.response.completeExceptionally(rejection)
            val before = LibraryChanges.checkpoint()

            val result = runCatching {
                repository.saveEditedFeed(
                    7L,
                    "수정한 감상",
                    novelId = 44L,
                    collectionId = 3L,
                    isSpoiler = false,
                    isPublic = true,
                    images = emptyList(),
                )
            }

            assertEquals(rejection.message, (result.exceptionOrNull() as? IllegalStateException)?.message)
            assertEquals(listOf(7L), api.putIds)
            assertEquals(false, LibraryChanges.changedSince(before))
            assertEquals(
                "content-7",
                repository.sosoAllFeeds.value
                    .feed(7L)
                    .content,
            )
        }

    @Test
    fun `기존 글 수정이 성공하면 목록 새로고침을 한 번 요청한다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())
            val refreshes = mutableListOf<Unit>()
            backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                repository.feedRefreshEvent.collect { refreshes += it }
            }
            api.response.complete(Unit)

            repository.saveEditedFeed(
                7L,
                "컬렉션을 바꾼 글",
                novelId = null,
                collectionId = 5L,
                isSpoiler = false,
                isPublic = true,
                images = emptyList(),
            )
            runCurrent()

            assertEquals(1, refreshes.size)
        }

    @Test
    fun `기존 글 수정이 실패하면 목록 새로고침을 요청하지 않는다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())
            val refreshes = mutableListOf<Unit>()
            backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                repository.feedRefreshEvent.collect { refreshes += it }
            }
            api.response.completeExceptionally(IllegalStateException("Edit rejected"))

            runCatching {
                repository.saveEditedFeed(
                    7L,
                    "컬렉션을 바꾼 글",
                    novelId = null,
                    collectionId = 5L,
                    isSpoiler = false,
                    isPublic = true,
                    images = emptyList(),
                )
            }
            runCurrent()

            assertEquals(0, refreshes.size)
        }

    @Test
    fun `수정 결과를 기다리던 화면이 닫혀도 서버 저장은 끝까지 가고 목록을 고친다`() =
        runTest {
            api.feeds.feedsResponse = feedsResponseOf(feedResponse(feedId = 7L, isLiked = false, likeCount = 0))
            val repository = createRepository(api, FakePendingFeedLikeStore())
            repository.fetchFeeds(lastFeedId = 0L, size = 10, feedsOption = "ALL")
            val refreshes = mutableListOf<Unit>()
            backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                repository.feedRefreshEvent.collect { refreshes += it }
            }

            val screen = launch {
                repository.saveEditedFeed(
                    7L,
                    "수정한 글",
                    novelId = null,
                    collectionId = 5L,
                    isSpoiler = false,
                    isPublic = true,
                    images = emptyList(),
                )
            }
            runCurrent()
            assertEquals(listOf(7L), api.putIds)

            screen.cancel()
            api.response.complete(Unit)
            runCurrent()

            assertTrue(screen.isCancelled)
            assertEquals(
                "수정한 글",
                repository.sosoAllFeeds.value
                    .feed(7L)
                    .content,
            )
            assertEquals(1, refreshes.size)
        }

    @Test
    fun `새 글 저장 결과를 기다리던 화면이 닫혀도 서버 저장은 끝까지 가고 목록 새로고침을 요청한다`() =
        runTest {
            val repository = createRepository(api, FakePendingFeedLikeStore())
            val refreshes = mutableListOf<Unit>()
            backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
                repository.feedRefreshEvent.collect { refreshes += it }
            }

            val screen = launch {
                repository.saveFeed(
                    "새 글",
                    novelId = null,
                    collectionId = 5L,
                    isSpoiler = false,
                    isPublic = true,
                    images = emptyList(),
                )
            }
            runCurrent()
            assertEquals(1, api.postCalls)

            screen.cancel()
            api.response.complete(Unit)
            runCurrent()

            assertTrue(screen.isCancelled)
            assertEquals(1, refreshes.size)
        }

    private class WriteFeedApi(
        val feeds: FakeFeedApi = FakeFeedApi(),
    ) : FeedApi by feeds {
        val response = CompletableDeferred<Unit>()
        var postCalls = 0
            private set
        val putIds = mutableListOf<Long>()

        override suspend fun postFeed(
            feedRequestDto: MultipartBody.Part,
            images: List<MultipartBody.Part>?,
        ) {
            postCalls++
            response.await()
        }

        override suspend fun putFeed(
            feedId: Long,
            feedRequestDto: MultipartBody.Part,
            images: List<MultipartBody.Part>?,
        ) {
            putIds += feedId
            response.await()
        }
    }
}
