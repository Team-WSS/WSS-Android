package com.into.websoso.ui.feedDetail

import android.content.ContextWrapper
import androidx.arch.core.executor.ArchTaskExecutor
import androidx.arch.core.executor.TaskExecutor
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModelStore
import com.into.websoso.core.common.image.ImageCompressor
import com.into.websoso.core.common.ui.model.ResultFrom
import com.into.websoso.core.network.common.ImageDownloader
import com.into.websoso.core.network.datasource.feed.FeedApi
import com.into.websoso.core.network.datasource.feed.mapper.MultiPartMapper
import com.into.websoso.core.network.datasource.feed.model.response.FeedDetailCollectionResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedDetailResponseDto
import com.into.websoso.data.feed.repository.UpdatedFeedRepository
import com.into.websoso.data.feed.store.PendingFeedLikeStore
import com.into.websoso.data.remote.api.NotificationApi
import com.into.websoso.data.remote.api.UserApi
import com.into.websoso.data.repository.NotificationRepository
import com.into.websoso.data.repository.UserRepository
import com.into.websoso.ui.feedDetail.model.FeedDetailCollectionModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

@OptIn(ExperimentalCoroutinesApi::class)
class UpdatedFeedDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val owners = mutableListOf<ViewModelStore>()

    /** 상세 조회 요청을 보낸 순서대로 담습니다. 테스트가 응답을 줄 때까지 응답이 오지 않습니다. */
    private val feedRequests = mutableListOf<CompletableDeferred<FeedDetailResponseDto>>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        ArchTaskExecutor.getInstance().setDelegate(
            object : TaskExecutor() {
                override fun executeOnDiskIO(runnable: Runnable) = runnable.run()

                override fun postToMainThread(runnable: Runnable) = runnable.run()

                override fun isMainThread(): Boolean = true
            },
        )
    }

    @After
    fun tearDown() {
        owners.forEach(ViewModelStore::clear)
        Dispatchers.resetMain()
        ArchTaskExecutor.getInstance().setDelegate(null)
    }

    @Test
    fun `먼저 보낸 상세 조회가 늦게 도착해도 나중 조회 결과를 덮지 않는다`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            viewModel.updateFeedDetail(FEED_ID, ResultFrom.Feed)
            runCurrent()
            feedRequests[0].complete(feedDetailResponse(AVAILABLE_COLLECTION))
            runCurrent()

            // 글 저장 뒤 다시 받기(먼저)가 늦어지는 동안, 컬렉션을 지우고 돌아와 다시 받기(나중)가 먼저 도착한다.
            viewModel.refetchFeed()
            runCurrent()
            viewModel.refetchFeed()
            runCurrent()
            feedRequests[2].complete(feedDetailResponse(UNAVAILABLE_COLLECTION))
            runCurrent()
            feedRequests[1].complete(feedDetailResponse(AVAILABLE_COLLECTION))
            runCurrent()

            val state = viewModel.feedDetailUiState.value!!
            assertEquals("늦게 온 이전 조회가 지운 컬렉션을 되살렸다", FeedDetailCollectionModel.Unavailable, state.feedDetail.collection)
            assertFalse("취소된 이전 조회 때문에 에러 화면이 떴다", state.error)
        }

    private fun createViewModel(): UpdatedFeedDetailViewModel {
        val feedRepository = UpdatedFeedRepository(
            feedApi = fakeFeedApi(),
            pendingFeedLikeStore = unusedApi<PendingFeedLikeStore>(),
            multiPartMapper = MultiPartMapper(ContextWrapper(null)),
            imageDownloader = ImageDownloader(ContextWrapper(null)),
            imageCompressor = ImageCompressor(ContextWrapper(null)),
            dispatcher = dispatcher,
        )
        return UpdatedFeedDetailViewModel(
            feedRepository,
            UserRepository(unusedApi<UserApi>(), EmptyDataStore),
            NotificationRepository(unusedApi<NotificationApi>()),
        ).also { viewModel -> owners.add(ViewModelStore().apply { put("feedDetail", viewModel) }) }
    }

    /** 상세 조회만 답합니다. 프로필·댓글 조회는 실패하지만 상세 화면이 무시하는 값이라 이 테스트와 상관없습니다. */
    @Suppress("UNCHECKED_CAST")
    private fun fakeFeedApi(): FeedApi =
        Proxy.newProxyInstance(
            FeedApi::class.java.classLoader,
            arrayOf(FeedApi::class.java),
        ) { _, method, args ->
            val call: suspend () -> Any = {
                when (method.name) {
                    "getFeed" -> CompletableDeferred<FeedDetailResponseDto>().also { feedRequests += it }.await()
                    else -> error("Unexpected API call: ${method.name}")
                }
            }
            call.startCoroutineUninterceptedOrReturn(args.last() as Continuation<Any>)
        } as FeedApi

    /** 이 테스트에서 부르지 않는 API입니다. 부르면 바로 실패합니다. */
    private inline fun <reified T> unusedApi(): T =
        Proxy.newProxyInstance(
            T::class.java.classLoader,
            arrayOf(T::class.java),
        ) { _, method, _ ->
            error("Unexpected API call: ${T::class.java.simpleName}.${method.name}")
        } as T

    /** 사용자 저장소가 만들어질 때 data만 읽습니다. */
    private object EmptyDataStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = emptyFlow()

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            error("Unexpected DataStore update")
    }

    private fun feedDetailResponse(collection: FeedDetailCollectionResponseDto): FeedDetailResponseDto =
        FeedDetailResponseDto(
            userId = 1L,
            feedId = FEED_ID,
            nickname = "작성자",
            avatarImage = "",
            createdDate = "",
            feedContent = "글",
            likeCount = 0,
            isLiked = false,
            commentCount = 0,
            novelId = null,
            title = null,
            novelRating = null,
            novelRatingCount = null,
            isSpoiler = false,
            isModified = false,
            isMyFeed = true,
            isPublic = true,
            images = emptyList(),
            novelThumbnailImage = null,
            novelGenre = null,
            novelAuthor = null,
            feedWriterNovelRating = null,
            novelDescription = null,
            collection = collection,
        )

    companion object {
        private const val FEED_ID = 7L

        private val AVAILABLE_COLLECTION =
            FeedDetailCollectionResponseDto(isAvailable = true, collectionId = 3L, collectionName = "지우기 전 컬렉션")
        private val UNAVAILABLE_COLLECTION = FeedDetailCollectionResponseDto(isAvailable = false)
    }
}
