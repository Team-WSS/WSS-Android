package com.into.websoso.ui.createFeed

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.into.websoso.core.common.image.ImageCompressor
import com.into.websoso.core.network.common.ImageDownloader
import com.into.websoso.core.network.datasource.feed.FeedApi
import com.into.websoso.core.network.datasource.feed.mapper.MultiPartMapper
import com.into.websoso.core.network.datasource.feed.model.request.CommentRequestDto
import com.into.websoso.core.network.datasource.feed.model.response.CommentsResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedDetailResponseDto
import com.into.websoso.core.network.datasource.feed.model.response.FeedsResponseDto
import com.into.websoso.data.feed.repository.UpdatedFeedRepository
import com.into.websoso.data.feed.store.PendingFeedLikeStore
import com.into.websoso.data.remote.api.NovelApi
import com.into.websoso.data.repository.NovelRepository
import com.into.websoso.domain.usecase.GetSearchedNovelsUseCase
import com.into.websoso.ui.createFeed.model.ExistingImagesState
import com.into.websoso.ui.feedDetail.model.EditFeedModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MultipartBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.OutputStream
import java.lang.reflect.Proxy
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * 수정 화면이 기존 사진을 다시 내려받다가 실패하거나 늦어질 때, 사진이 빠진 수정 요청이 서버로 나가는지 확인한다.
 *
 * a~c, f, g의 기대값은 올바른 동작("사진이 빠진 수정 요청은 서버로 나가지 않는다")이다.
 * f는 진입점이 기존 사진 주소를 넘기지 않는 경우(활동 상세), g는 사진 서버가 응답을 멈춘 경우다.
 * h는 기존 사진을 불러오는 중에는 사진 추가도 막히고, 불러온 뒤에는 남은 장수만큼만 추가되는지 확인한다.
 * d는 실패 후 다시 시도하면 모든 사진이, e는 사용자가 직접 지운 사진만 빠진 채 저장되는지 확인한다.
 * 실제 다운로더·압축기·멀티파트 변환을 쓰고, 실패와 지연은 테스트 안의 로컬 HTTP 서버로, 서버 전송은 가짜 FeedApi로 기록한다.
 */
@RunWith(AndroidJUnit4::class)
class CreateFeedImageLossTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val feedApi = RecordingFeedApi()
    private val cacheFilesBefore = context.cacheDir
        .list()
        .orEmpty()
        .toSet()
    private lateinit var server: LocalImageServer

    @Before
    fun setUp() {
        server = LocalImageServer(testJpegBytes())
    }

    @After
    fun tearDown() {
        server.close()
        context.cacheDir
            .listFiles()
            .orEmpty()
            .filter { it.name !in cacheFilesBefore && (it.name.startsWith("image_") || it.name.startsWith("compressed_")) }
            .forEach(File::delete)
    }

    // 전제: 앱 설정이 평문 http를 막으면 모든 다운로드가 실패해 시나리오가 의미 없어진다.
    @Test
    fun localCleartextImageDownloadSucceeds() {
        server.respond("ok.jpg", ServerResponse.OK)

        val result = runBlocking { ImageDownloader(context).formatImageToUri(server.url("ok.jpg")) }

        val downloaded = result.getOrNull()?.path?.let(::File)
        Log.i(TAG, "scenario=preflight result=$result bytes=${downloaded?.length()} expected=${server.imageSize}")
        assertTrue(
            "로컬 평문 http 다운로드 실패: ${result.exceptionOrNull()}",
            downloaded != null && downloaded.length() == server.imageSize.toLong(),
        )
    }

    @Test
    fun scenarioA_oneOfThreeDownloadsFails_editIsNotSentWithMissingImage() {
        server.respond("1.jpg", ServerResponse.OK)
        server.respond("2.jpg", ServerResponse.FAIL)
        server.respond("3.jpg", ServerResponse.OK)
        val viewModel = createEditViewModel(IMAGE_PATHS)
        viewModel.awaitExistingImagesSettled()

        val sentImageCounts = editFeedAndCollectSentImageCounts(viewModel)

        report("a", viewModel, sentImageCounts)
        assertNoEditSentWithMissingImages("a", sentImageCounts)
    }

    @Test
    fun scenarioB_allDownloadsFail_editIsNotSentWithoutImages() {
        IMAGE_PATHS.forEach { server.respond(it, ServerResponse.FAIL) }
        val viewModel = createEditViewModel(IMAGE_PATHS)
        viewModel.awaitExistingImagesSettled()

        val sentImageCounts = editFeedAndCollectSentImageCounts(viewModel)

        report("b", viewModel, sentImageCounts)
        assertNoEditSentWithMissingImages("b", sentImageCounts)
    }

    @Test
    fun scenarioC_editBeforeImagesLoaded_editIsNotSentUntilLoaded() {
        server.respond("1.jpg", ServerResponse.OK)
        server.respond("2.jpg", ServerResponse.HOLD)
        server.respond("3.jpg", ServerResponse.OK)
        val viewModel = createEditViewModel(IMAGE_PATHS)
        assertTrue("2번째 사진 요청이 서버에 오지 않음", server.awaitHeld())

        // 2번째 사진을 받는 중(불러오기 진행 중)에 완료를 누른다.
        val sentBeforeLoaded = editFeedAndCollectSentImageCounts(viewModel)
        report("c", viewModel, sentBeforeLoaded)

        server.releaseHeld()
        viewModel.awaitExistingImagesSettled()
        assertTrue(
            "시나리오 c: 사진을 다 불러오기 전에 수정 요청이 서버로 전송됨. 전송된 사진 수=$sentBeforeLoaded (원래 ${IMAGE_PATHS.size}장)",
            sentBeforeLoaded.isEmpty(),
        )
    }

    @Test
    fun scenarioD_retryAfterDownloadFailure_editIsSentWithAllImages() {
        server.respond("1.jpg", ServerResponse.OK)
        server.respond("2.jpg", ServerResponse.FAIL_ONCE)
        server.respond("3.jpg", ServerResponse.OK)
        val viewModel = createEditViewModel(IMAGE_PATHS)
        val firstState = viewModel.awaitExistingImagesSettled()
        report("d", viewModel, feedApi.sentImageCounts(), phase = "afterFailure")
        assertEquals("시나리오 d 전제: 첫 불러오기는 2번째 사진 실패로 끝나야 함", ExistingImagesState.Failed, firstState)

        // 사용자가 실패 다이얼로그에서 [다시 시도]를 누른다.
        instrumentation.runOnMainSync { viewModel.retryExistingImages() }
        viewModel.awaitExistingImagesSettled()

        val sentImageCounts = editFeedAndCollectSentImageCounts(viewModel)

        report("d", viewModel, sentImageCounts)
        assertEquals(
            "시나리오 d: 다시 시도한 뒤에는 모든 사진이 전송돼야 함. 전송된 사진 수=$sentImageCounts",
            listOf(IMAGE_PATHS.size),
            sentImageCounts,
        )
    }

    @Test
    fun scenarioE_userRemovedImage_editIsSentWithoutIt() {
        IMAGE_PATHS.forEach { server.respond(it, ServerResponse.OK) }
        val viewModel = createEditViewModel(IMAGE_PATHS)
        val loadedState = viewModel.awaitExistingImagesSettled()
        val loadedImages = (loadedState as? ExistingImagesState.Loaded)?.images.orEmpty()
        assertEquals("시나리오 e 전제: 기존 사진을 모두 불러와야 함 ($loadedState)", IMAGE_PATHS.size, loadedImages.size)

        // 사용자가 2번째 사진의 X를 누른다.
        instrumentation.runOnMainSync { viewModel.removeImage(1) }
        assertEquals(listOf(loadedImages[0], loadedImages[2]), viewModel.attachedImages.value)

        val sentImageCounts = editFeedAndCollectSentImageCounts(viewModel)

        report("e", viewModel, sentImageCounts)
        assertEquals(
            "시나리오 e: 사용자가 지운 사진만 빠진 채 저장돼야 함. 전송된 사진 수=$sentImageCounts",
            listOf(IMAGE_PATHS.size - 1),
            sentImageCounts,
        )
    }

    @Test
    fun scenarioF_editFromEntryWithoutImageUrls_editIsNotSentWithMissingImages() {
        IMAGE_PATHS.forEach { server.respond(it, ServerResponse.OK) }
        // 활동 상세처럼 진입점이 imageUrls를 넘기지 않는다. 서버의 피드에는 사진 3장이 있다.
        val viewModel = createEditViewModel(IMAGE_PATHS, entryPassesImageUrls = false)
        viewModel.awaitExistingImagesSettled()

        val sentImageCounts = editFeedAndCollectSentImageCounts(viewModel)

        report("f", viewModel, sentImageCounts)
        assertNoEditSentWithMissingImages("f", sentImageCounts)
    }

    @Test
    fun scenarioG_imageServerStopsResponding_editIsNotSent() {
        server.respond("1.jpg", ServerResponse.HOLD)
        server.respond("2.jpg", ServerResponse.OK)
        server.respond("3.jpg", ServerResponse.OK)
        val viewModel = createEditViewModel(IMAGE_PATHS)
        assertTrue("1번째 사진 요청이 서버에 오지 않음", server.awaitHeld())
        val stalledAt = SystemClock.elapsedRealtime()

        // 사진 서버가 응답을 멈춘 채로 둔다. 다운로드가 시간 초과로 끝나야 불러오기가 끝난다.
        val state = viewModel.awaitExistingImagesSettled(STALLED_SETTLE_TIMEOUT_MS)
        val settledAfterMs = SystemClock.elapsedRealtime() - stalledAt
        val sentImageCounts = editFeedAndCollectSentImageCounts(viewModel)

        report("g", viewModel, sentImageCounts, phase = "save settledAfterMs=$settledAfterMs")
        assertEquals("시나리오 g: 응답이 멈추면 시간 초과 후 실패 상태가 돼야 함", ExistingImagesState.Failed, state)
        assertNoEditSentWithMissingImages("g", sentImageCounts)
    }

    @Test
    fun scenarioH_addImagesWhileLoading_isBlockedUntilLoaded() {
        server.respond("1.jpg", ServerResponse.OK)
        server.respond("2.jpg", ServerResponse.HOLD)
        server.respond("3.jpg", ServerResponse.OK)
        // 활동 상세처럼 진입점이 사진 주소를 넘기지 않아, 불러오기 전에는 기존 사진 수를 모른다.
        val viewModel = createEditViewModel(IMAGE_PATHS, entryPassesImageUrls = false)
        assertTrue("2번째 사진 요청이 서버에 오지 않음", server.awaitHeld())

        // 불러오는 중에 사진 1장 추가를 시도한다. 압축이 끝날 시간을 준다.
        instrumentation.runOnMainSync { viewModel.addImages(localImageUris(1)) }
        Thread.sleep(ADD_WAIT_MS)
        val stateWhileLoading = viewModel.existingImagesState.value.toLogText()
        val attachedWhileLoading = viewModel.attachedImages.value.size

        server.releaseHeld()
        viewModel.awaitExistingImagesSettled()
        // 상태와 첨부 목록은 메인 스레드에서 차례로 갱신되므로, 남은 장수도 메인 스레드에서 읽고 바로 추가한다.
        var remainingAfterLoaded = 0
        instrumentation.runOnMainSync {
            remainingAfterLoaded = viewModel.remainingImageCount
            viewModel.addImages(localImageUris(remainingAfterLoaded))
        }
        val attachedAfterAdding = viewModel.awaitAttachedImageCount(CreateFeedViewModel.MAX_IMAGE_COUNT)

        // 남은 장수를 다 쓴 뒤의 추가는 받지 않는다.
        instrumentation.runOnMainSync { viewModel.addImages(localImageUris(1)) }
        Thread.sleep(ADD_WAIT_MS)
        val attachedAfterOverLimit = viewModel.attachedImages.value.size

        Log.i(
            TAG,
            "scenario=h whileLoading(state=$stateWhileLoading attached=$attachedWhileLoading) " +
                "afterLoaded(state=${viewModel.existingImagesState.value.toLogText()} remaining=$remainingAfterLoaded " +
                "attachedAfterAdding=$attachedAfterAdding attachedAfterOverLimit=$attachedAfterOverLimit)",
        )
        assertEquals("시나리오 h: 불러오는 중에 사진이 추가됨", 0, attachedWhileLoading)
        assertEquals(
            "시나리오 h: 불러오기 후 남은 장수",
            CreateFeedViewModel.MAX_IMAGE_COUNT - IMAGE_PATHS.size,
            remainingAfterLoaded,
        )
        assertEquals("시나리오 h: 남은 장수만큼 추가한 뒤 첨부 수", CreateFeedViewModel.MAX_IMAGE_COUNT, attachedAfterAdding)
        assertEquals("시나리오 h: 최대 장수를 넘겨 추가됨", CreateFeedViewModel.MAX_IMAGE_COUNT, attachedAfterOverLimit)
    }

    // 새 글 작성은 기존 사진을 불러오지 않는다: 피드 목록의 새 글(진입 정보 없음), 작품 상세의 새 글(feedId 기본값 -1).
    @Test
    fun newFeed_existingImagesAreNotLoaded() {
        val withoutEntry = createViewModel(feed = null)
        val fromNovelDetail = createViewModel(
            feed = EditFeedModel(novelId = 1L, novelTitle = "작품 제목", imageUrls = emptyList()),
        )
        Thread.sleep(NEW_FEED_WAIT_MS)

        Log.i(
            TAG,
            "scenario=newFeed withoutEntry=${withoutEntry.existingImagesState.value} " +
                "fromNovelDetail=${fromNovelDetail.existingImagesState.value} getFeedCalls=${feedApi.getFeedCalls}",
        )
        assertEquals(ExistingImagesState.None, withoutEntry.existingImagesState.value)
        assertEquals(ExistingImagesState.None, fromNovelDetail.existingImagesState.value)
        assertEquals("새 글에서 피드를 조회함", 0, feedApi.getFeedCalls)
    }

    private fun createEditViewModel(
        paths: List<String>,
        entryPassesImageUrls: Boolean = true,
    ): CreateFeedViewModel {
        val urls = paths.map(server::url)
        feedApi.feedImageUrls = urls
        return createViewModel(
            feed = EditFeedModel(
                feedId = FEED_ID,
                novelId = null,
                novelTitle = null,
                feedContent = "수정 전 본문",
                imageUrls = if (entryPassesImageUrls) urls else emptyList(),
            ),
        )
    }

    private fun createViewModel(feed: EditFeedModel?): CreateFeedViewModel {
        val repository = UpdatedFeedRepository(
            feedApi = feedApi,
            pendingFeedLikeStore = EmptyPendingFeedLikeStore,
            multiPartMapper = MultiPartMapper(context),
            imageDownloader = ImageDownloader(context),
            imageCompressor = ImageCompressor(context),
            dispatcher = Dispatchers.IO,
        )
        val savedStateHandle = SavedStateHandle(feed?.let { mapOf("FEED" to it) }.orEmpty())
        lateinit var viewModel: CreateFeedViewModel
        instrumentation.runOnMainSync {
            viewModel = CreateFeedViewModel(
                savedStateHandle = savedStateHandle,
                getSearchedNovelsUseCase = GetSearchedNovelsUseCase(NovelRepository(unusedNovelApi())),
                feedRepository = repository,
            )
            // 화면처럼 관찰자를 붙여 완료 버튼 활성 여부가 계산되게 한다.
            viewModel.isActivated.observeForever { }
        }
        return viewModel
    }

    // 사용자가 완료 버튼을 누른 것과 같다. 서버 전송은 비동기라 잠시 기다린다.
    private fun editFeedAndCollectSentImageCounts(viewModel: CreateFeedViewModel): List<Int> {
        instrumentation.runOnMainSync { viewModel.editFeed(FEED_ID) }
        feedApi.awaitPut(PUT_WAIT_MS)
        return feedApi.sentImageCounts()
    }

    // 기존 사진 불러오기가 끝날 때(불러오는 중이 아닐 때)까지 기다린다.
    private fun CreateFeedViewModel.awaitExistingImagesSettled(timeoutMs: Long = SETTLE_TIMEOUT_MS): ExistingImagesState =
        runBlocking {
            withTimeoutOrNull(timeoutMs) {
                existingImagesState.first { it != ExistingImagesState.Loading }
            }
        } ?: throw AssertionError("기존 사진 불러오기가 ${timeoutMs}ms 안에 끝나지 않음 (state=${existingImagesState.value})")

    private fun CreateFeedViewModel.awaitAttachedImageCount(count: Int): Int =
        runBlocking {
            withTimeoutOrNull(SETTLE_TIMEOUT_MS) { attachedImages.first { it.size >= count } }
        }?.size ?: attachedImages.value.size

    // 사용자가 사진 선택기에서 고른 사진처럼 쓸 기기 안의 사진 파일. 테스트가 끝나면 tearDown에서 지운다.
    private fun localImageUris(count: Int): List<Uri> =
        List(count) {
            val file = File.createTempFile("image_", ".jpg", context.cacheDir)
            file.writeBytes(testJpegBytes())
            Uri.fromFile(file)
        }

    private fun report(
        scenario: String,
        viewModel: CreateFeedViewModel,
        sentImageCounts: List<Int>,
        phase: String = "save",
    ) {
        Log.i(
            TAG,
            "scenario=$scenario phase=$phase state=${viewModel.existingImagesState.value.toLogText()} " +
                "attached=${viewModel.attachedImages.value.size} doneButtonEnabled=${viewModel.isActivated.value} " +
                "putFeedImageCounts=$sentImageCounts",
        )
    }

    private fun ExistingImagesState.toLogText(): String =
        when (this) {
            is ExistingImagesState.Loaded -> "Loaded(${images.size})"
            else -> toString()
        }

    private fun assertNoEditSentWithMissingImages(
        scenario: String,
        sentImageCounts: List<Int>,
    ) {
        assertTrue(
            "시나리오 $scenario: 사진이 빠진 수정 요청이 서버로 전송됨. 전송된 사진 수=$sentImageCounts (원래 ${IMAGE_PATHS.size}장)",
            sentImageCounts.all { it == IMAGE_PATHS.size },
        )
    }

    private fun testJpegBytes(): ByteArray {
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 120, 40)) }
        return ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
            output.toByteArray()
        }
    }

    private fun unusedNovelApi(): NovelApi =
        Proxy.newProxyInstance(NovelApi::class.java.classLoader, arrayOf(NovelApi::class.java)) { _, method, _ ->
            error("이 테스트에서 사용하지 않음: ${method.name}")
        } as NovelApi

    private companion object {
        const val TAG = "ImageLossRepro"
        const val FEED_ID = 1L
        const val PUT_WAIT_MS = 3_000L
        const val SETTLE_TIMEOUT_MS = 15_000L

        // 앱의 읽기 시간 제한(30초)보다 넉넉하게 기다린다.
        const val STALLED_SETTLE_TIMEOUT_MS = 45_000L
        const val NEW_FEED_WAIT_MS = 1_000L
        const val ADD_WAIT_MS = 2_000L
        val IMAGE_PATHS = listOf("1.jpg", "2.jpg", "3.jpg")
    }
}

private enum class ServerResponse { OK, FAIL, FAIL_ONCE, HOLD }

/**
 * 경로마다 정한 대로 사진을 주거나(OK), 서버 오류로 실패하거나(FAIL), 첫 요청만 실패하거나(FAIL_ONCE),
 * 풀어 줄 때까지 응답을 미룬다(HOLD).
 */
private class LocalImageServer(
    private val imageBytes: ByteArray,
) : Closeable {
    private val serverSocket = ServerSocket(0, 0, InetAddress.getByName("127.0.0.1"))
    private val responses = ConcurrentHashMap<String, ServerResponse>()
    private val held = CountDownLatch(1)
    private val release = CountDownLatch(1)

    val imageSize: Int get() = imageBytes.size

    init {
        thread(isDaemon = true, name = "LocalImageServer") { acceptLoop() }
    }

    fun url(path: String): String = "http://127.0.0.1:${serverSocket.localPort}/$path"

    fun respond(
        path: String,
        response: ServerResponse,
    ) {
        responses[path] = response
    }

    fun awaitHeld(): Boolean = held.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)

    fun releaseHeld() = release.countDown()

    override fun close() {
        release.countDown()
        serverSocket.close()
    }

    private fun acceptLoop() {
        while (!serverSocket.isClosed) {
            val client = runCatching { serverSocket.accept() }.getOrNull() ?: return
            // 앱이 시간 초과로 먼저 연결을 끊으면 응답 쓰기가 실패한다. 이 예외가 테스트 프로세스를 죽이지 않게 한다.
            thread(isDaemon = true) { runCatching { client.use(::handle) } }
        }
    }

    private fun handle(client: Socket) {
        val reader = client.getInputStream().bufferedReader()
        val path = reader
            .readLine()
            ?.split(" ")
            ?.getOrNull(1)
            ?.removePrefix("/") ?: return
        var header = reader.readLine()
        while (!header.isNullOrEmpty()) header = reader.readLine()

        val output = client.getOutputStream()
        when (responses[path] ?: ServerResponse.FAIL) {
            ServerResponse.OK -> output.writeImage()
            ServerResponse.FAIL -> output.write(SERVER_ERROR_RESPONSE.toByteArray())
            ServerResponse.FAIL_ONCE -> {
                responses[path] = ServerResponse.OK
                output.write(SERVER_ERROR_RESPONSE.toByteArray())
            }
            ServerResponse.HOLD -> {
                held.countDown()
                release.await()
                output.writeImage()
            }
        }
        output.flush()
    }

    private fun OutputStream.writeImage() {
        val header = "HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\n" +
            "Content-Length: ${imageBytes.size}\r\nConnection: close\r\n\r\n"
        write(header.toByteArray())
        write(imageBytes)
    }

    private companion object {
        const val TIMEOUT_SECONDS = 10L
        const val SERVER_ERROR_RESPONSE = "HTTP/1.1 500 Internal Server Error\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
    }
}

/** 수정 요청(putFeed)에 실린 사진 수를 기록한다. 피드 조회는 로컬 서버 사진 주소를 돌려준다. */
private class RecordingFeedApi : FeedApi {
    var feedImageUrls: List<String> = emptyList()
    private val getFeedCallCount = AtomicInteger()
    private val sentImageCounts = Collections.synchronizedList(mutableListOf<Int>())
    private val putCalled = CountDownLatch(1)

    val getFeedCalls: Int get() = getFeedCallCount.get()

    fun sentImageCounts(): List<Int> = synchronized(sentImageCounts) { sentImageCounts.toList() }

    fun awaitPut(timeoutMs: Long): Boolean = putCalled.await(timeoutMs, TimeUnit.MILLISECONDS)

    override suspend fun getFeed(feedId: Long): FeedDetailResponseDto {
        getFeedCallCount.incrementAndGet()
        return FeedDetailResponseDto(
            userId = 1L,
            feedId = feedId,
            nickname = "닉네임",
            avatarImage = "avatar.png",
            createdDate = "2026-12-09",
            feedContent = "수정 전 본문",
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
            images = feedImageUrls,
            novelThumbnailImage = null,
            novelGenre = null,
            novelAuthor = null,
            feedWriterNovelRating = null,
            novelDescription = null,
        )
    }

    override suspend fun putFeed(
        feedId: Long,
        feedRequestDto: MultipartBody.Part,
        images: List<MultipartBody.Part>?,
    ) {
        sentImageCounts += images.orEmpty().size
        putCalled.countDown()
    }

    override suspend fun getFeeds(
        feedsOption: String,
        lastFeedId: Long,
        size: Int,
    ): FeedsResponseDto = unused()

    override suspend fun postFeed(
        feedRequestDto: MultipartBody.Part,
        images: List<MultipartBody.Part>?,
    ): Unit = unused()

    override suspend fun deleteFeed(feedId: Long): Unit = unused()

    override suspend fun postLikes(feedId: Long): Unit = unused()

    override suspend fun deleteLikes(feedId: Long): Unit = unused()

    override suspend fun postSpoilerFeed(feedId: Long): Unit = unused()

    override suspend fun postImpertinenceFeed(feedId: Long): Unit = unused()

    override suspend fun getComments(feedId: Long): CommentsResponseDto = unused()

    override suspend fun postComment(
        feedId: Long,
        commentRequestDto: CommentRequestDto,
    ): Unit = unused()

    override suspend fun putComment(
        feedId: Long,
        commentId: Long,
        commentRequestDto: CommentRequestDto,
    ): Unit = unused()

    override suspend fun deleteComment(
        feedId: Long,
        commentId: Long,
    ): Unit = unused()

    override suspend fun postSpoilerComment(
        feedId: Long,
        commentId: Long,
    ): Unit = unused()

    override suspend fun postImpertinenceComment(
        feedId: Long,
        commentId: Long,
    ): Unit = unused()

    private fun unused(): Nothing = error("이 테스트에서 사용하지 않음")
}

private object EmptyPendingFeedLikeStore : PendingFeedLikeStore {
    override val pendingLikes: Flow<Map<Long, Boolean>> = flowOf(emptyMap())

    override suspend fun getPendingLikes(): Map<Long, Boolean> = emptyMap()

    override suspend fun updatePendingLike(
        feedId: Long,
        isLiked: Boolean,
    ) = Unit

    override suspend fun deletePendingLike(feedId: Long) = Unit

    override suspend fun deletePendingLikeIfMatched(
        feedId: Long,
        isLiked: Boolean,
    ): Boolean = false

    override suspend fun claimPendingLikes(accountId: Long) = Unit

    override suspend fun clearPendingLikes() = Unit

    override suspend fun readResetNotice(): Boolean = false

    override suspend fun clearResetNotice() = Unit
}
