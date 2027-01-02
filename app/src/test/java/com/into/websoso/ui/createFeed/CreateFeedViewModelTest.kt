package com.into.websoso.ui.createFeed

import android.content.ContextWrapper
import androidx.arch.core.executor.ArchTaskExecutor
import androidx.arch.core.executor.TaskExecutor
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.into.websoso.core.common.image.ImageCompressor
import com.into.websoso.core.network.common.ImageDownloader
import com.into.websoso.core.network.datasource.feed.FeedApi
import com.into.websoso.core.network.datasource.feed.mapper.MultiPartMapper
import com.into.websoso.core.network.datasource.feed.model.response.FeedDetailCollectionResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedDetailResponseDto
import com.into.websoso.data.feed.repository.UpdatedFeedRepository
import com.into.websoso.data.feed.store.PendingFeedLikeStore
import com.into.websoso.data.remote.api.NovelApi
import com.into.websoso.data.repository.NovelRepository
import com.into.websoso.domain.usecase.GetSearchedNovelsUseCase
import com.into.websoso.ui.createFeed.model.ExistingImagesState
import com.into.websoso.ui.createFeed.model.LinkedCollectionModel
import com.into.websoso.ui.feedDetail.model.EditFeedModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

/**
 * 글쓰기 화면이 컬렉션 연결과 저장 결과를 어떻게 다루는지 확인합니다.
 * 저장소는 실제 [UpdatedFeedRepository]를 쓰고, 서버 API만 가짜로 바꿉니다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateFeedViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val owners = mutableListOf<ViewModelStore>()

    /** 작성·수정 요청의 feed 파트(JSON)를 보낸 순서대로 담습니다. */
    private val sentFeedParts = mutableListOf<String>()

    /** 다음 작성·수정 요청에 서버가 돌려줄 에러입니다. null이면 저장에 성공합니다. */
    private var saveError: Throwable? = null

    /** 수정 화면이 기존 글을 조회할 때 서버가 줄 응답입니다. 완료하기 전까지 응답이 늦게 오는 상황입니다. */
    private var feedDetail = CompletableDeferred<FeedDetailResponseDto>()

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
    fun `연결할 수 없는 컬렉션으로 저장하면 연결을 풀고 연결 불가를 안내한다`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            val unlinkableEvents = viewModel.unlinkableCollectionEvent.recordIn(this)
            val saveFailedEvents = viewModel.saveFailedEvent.recordIn(this)
            viewModel.content.value = "글"
            viewModel.updateLinkedCollection(LinkedCollectionModel(id = 3L, name = "비공개로 바뀐 컬렉션"))
            saveError = serverError(status = 400, code = "FEED-006")

            viewModel.createFeed()
            runCurrent()

            assertNull(viewModel.linkedCollection.value)
            assertEquals(1, unlinkableEvents.size)
            assertEquals(0, saveFailedEvents.size)

            // 글은 저장되지 않았으므로, 다시 저장하면 컬렉션 없이 보낸다.
            saveError = null
            viewModel.createFeed()
            runCurrent()

            assertTrue(sentFeedParts[0].contains(""""collectionId":3"""))
            assertTrue(sentFeedParts[1].contains(""""collectionId":null"""))
        }

    @Test
    fun `컬렉션과 상관없는 이유로 저장에 실패하면 연결은 두고 다시 시도를 안내한다`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            val unlinkableEvents = viewModel.unlinkableCollectionEvent.recordIn(this)
            val saveFailedEvents = viewModel.saveFailedEvent.recordIn(this)
            val collection = LinkedCollectionModel(id = 3L, name = "공개 컬렉션")
            viewModel.content.value = "글"
            viewModel.updateLinkedCollection(collection)
            saveError = serverError(status = 500)

            viewModel.createFeed()
            runCurrent()

            assertEquals(collection, viewModel.linkedCollection.value)
            assertEquals(1, saveFailedEvents.size)
            assertEquals(0, unlinkableEvents.size)
        }

    @Test
    fun `화면이 안내를 받지 못하는 동안 저장에 실패해도 다시 받기 시작하면 안내한다`() =
        runTest(dispatcher) {
            val viewModel = createViewModel()
            viewModel.content.value = "글"
            viewModel.updateLinkedCollection(LinkedCollectionModel(id = 3L, name = "비공개로 바뀐 컬렉션"))

            // 앱이 백그라운드라 화면이 안내를 받지 않는 동안 연결 불가와 다른 이유로 한 번씩 실패한다.
            saveError = serverError(status = 400, code = "FEED-006")
            viewModel.createFeed()
            runCurrent()
            saveError = serverError(status = 500)
            viewModel.createFeed()
            runCurrent()

            // 화면으로 돌아와 다시 받기 시작하면 두 안내가 한 번씩 온다.
            val unlinkableEvents = viewModel.unlinkableCollectionEvent.recordIn(this)
            val saveFailedEvents = viewModel.saveFailedEvent.recordIn(this)
            runCurrent()

            assertEquals(1, unlinkableEvents.size)
            assertEquals(1, saveFailedEvents.size)
        }

    @Test
    fun `수정 화면의 기존 연결 정보가 늦게 와도 사용자가 바꾼 연결을 덮어쓰지 않는다`() =
        runTest(dispatcher) {
            val picked = LinkedCollectionModel(id = 5L, name = "새로 고른 컬렉션")

            // 사용자가 아무것도 안 바꿨으면 기존 연결을 채운다.
            assertEquals(LinkedCollectionModel(id = 3L, name = "기존 컬렉션"), linkedCollectionAfterLateDetail { })
            // 응답 전에 다른 컬렉션을 골랐거나 연결을 풀었으면 그대로 둔다.
            assertEquals(picked, linkedCollectionAfterLateDetail { it.updateLinkedCollection(picked) })
            assertNull(linkedCollectionAfterLateDetail { it.clearLinkedCollection() })
        }

    @Test
    fun `볼 수 없는 컬렉션이 연결된 글을 수정하면 연결을 비워 두고 저장할 때 연결을 해제한다`() =
        runTest(dispatcher) {
            feedDetail = CompletableDeferred(feedDetailResponse(collection = FeedDetailCollectionResponseDto(isAvailable = false)))
            val viewModel = createViewModel(EDITING_FEED)
            viewModel.awaitExistingImages()

            assertNull(viewModel.linkedCollection.value)

            viewModel.editFeed(EDITING_FEED.feedId)
            runCurrent()

            assertTrue(sentFeedParts.single().contains(""""collectionId":null"""))
        }

    /**
     * 수정 화면을 열고 기존 글 조회 응답이 오기 전에 [changeByUser]를 한 뒤,
     * 「기존 컬렉션」이 연결된 응답이 도착했을 때 화면에 남은 연결을 돌려줍니다.
     */
    private suspend fun TestScope.linkedCollectionAfterLateDetail(changeByUser: (CreateFeedViewModel) -> Unit): LinkedCollectionModel? {
        feedDetail = CompletableDeferred()
        val viewModel = createViewModel(EDITING_FEED)
        runCurrent()

        changeByUser(viewModel)
        feedDetail.complete(
            feedDetailResponse(
                collection = FeedDetailCollectionResponseDto(isAvailable = true, collectionId = 3L, collectionName = "기존 컬렉션"),
            ),
        )
        viewModel.awaitExistingImages()

        return viewModel.linkedCollection.value
    }

    private fun createViewModel(feed: EditFeedModel? = null): CreateFeedViewModel {
        val repository = UpdatedFeedRepository(
            feedApi = fakeFeedApi(),
            pendingFeedLikeStore = unusedApi<PendingFeedLikeStore>(),
            multiPartMapper = MultiPartMapper(ContextWrapper(null)),
            imageDownloader = ImageDownloader(ContextWrapper(null)),
            imageCompressor = ImageCompressor(ContextWrapper(null)),
            dispatcher = dispatcher,
        )
        return CreateFeedViewModel(
            SavedStateHandle(feed?.let { mapOf(FEED_KEY to it) }.orEmpty()),
            GetSearchedNovelsUseCase(NovelRepository(unusedApi<NovelApi>())),
            repository,
        ).also { viewModel -> owners.add(ViewModelStore().apply { put("createFeed", viewModel) }) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun fakeFeedApi(): FeedApi =
        Proxy.newProxyInstance(
            FeedApi::class.java.classLoader,
            arrayOf(FeedApi::class.java),
        ) { _, method, args ->
            val call: suspend () -> Any = {
                when (method.name) {
                    "postFeed" -> {
                        sentFeedParts += (args[0] as MultipartBody.Part).readBody()
                        saveError?.let { throw it }
                        Unit
                    }

                    "putFeed" -> {
                        sentFeedParts += (args[1] as MultipartBody.Part).readBody()
                        saveError?.let { throw it }
                        Unit
                    }

                    "getFeed" -> {
                        feedDetail.await()
                    }

                    else -> {
                        error("Unexpected API call: ${method.name}")
                    }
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

    private fun MultipartBody.Part.readBody(): String = Buffer().also { body.writeTo(it) }.readUtf8()

    private fun serverError(
        status: Int,
        code: String? = null,
    ): HttpException {
        val body = code?.let { """{"code":"$it","message":"m"}""" }.orEmpty()
        return HttpException(Response.error<Unit>(status, body.toResponseBody("application/json".toMediaType())))
    }

    /** 화면이 받는 일회성 이벤트를 테스트가 끝날 때까지 모읍니다. */
    private fun Flow<Unit>.recordIn(scope: TestScope): List<Unit> {
        val events = mutableListOf<Unit>()
        scope.backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) {
            collect { events += it }
        }
        return events
    }

    /**
     * 수정 화면이 기존 사진을 다 불러올 때까지 기다립니다.
     * 사진 압축은 IO 스레드를 거쳐 돌아오므로 runCurrent만으로는 끝을 기다릴 수 없습니다.
     */
    private suspend fun CreateFeedViewModel.awaitExistingImages() {
        val state = existingImagesState.first { it != ExistingImagesState.Loading }
        assertEquals(ExistingImagesState.Loaded(emptyList()), state)
    }

    private fun feedDetailResponse(collection: FeedDetailCollectionResponseDto?): FeedDetailResponseDto =
        FeedDetailResponseDto(
            userId = 1L,
            feedId = EDITING_FEED.feedId,
            nickname = "작성자",
            avatarImage = "",
            createdDate = "",
            feedContent = EDITING_FEED.feedContent,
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
        // CreateFeedViewModel이 수정할 글을 꺼내는 키입니다.
        private const val FEED_KEY = "FEED"

        private val EDITING_FEED = EditFeedModel(feedId = 7L, novelId = null, novelTitle = null, feedContent = "기존 글")
    }
}
