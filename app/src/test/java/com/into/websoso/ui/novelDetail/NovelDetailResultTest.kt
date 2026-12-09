package com.into.websoso.ui.novelDetail

import androidx.arch.core.executor.ArchTaskExecutor
import androidx.arch.core.executor.TaskExecutor
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import com.into.websoso.data.library.LibraryChanges
import com.into.websoso.data.repository.NotificationRepository
import com.into.websoso.data.repository.NovelNotificationRepository
import com.into.websoso.data.repository.NovelRepository
import com.into.websoso.data.repository.UserNovelRepository
import com.into.websoso.data.repository.UserRepository
import com.into.websoso.domain.usecase.GetNovelNotificationSettingUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class NovelDetailResultTest {
    private val dispatcher = StandardTestDispatcher()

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
        Dispatchers.resetMain()
        ArchTaskExecutor.getInstance().setDelegate(null)
    }

    @Test
    fun `reading unrelated writes and failed writes return unchanged`() =
        runTest(dispatcher) {
            val detail = detail()
            assertEquals(42, LibraryChanges.write(affectsLibrary = false) { 42 })
            val rejection = HttpException(Response.error<Unit>(403, "".toResponseBody()))
            assertTrue(runCatching { LibraryChanges.write { throw rejection } }.isFailure)
            detail.returnToCaller()
            runCurrent()
            assertEquals(false, detail.backResult.value)
        }

    @Test
    fun `lost response returns unknown until a write is confirmed`() =
        runTest(dispatcher) {
            val detail = detail()
            assertTrue(runCatching { LibraryChanges.write { throw IOException() } }.isFailure)
            detail.returnToCaller()
            runCurrent()
            assertTrue(detail.backResult.isInitialized)
            assertNull(detail.backResult.value)

            LibraryChanges.write { Unit }
            detail.returnToCaller()
            runCurrent()
            assertEquals(true, detail.backResult.value)
        }

    @Test
    fun `back waits for a second write started while the first is pending`() =
        runTest(dispatcher) {
            val detail = detail()
            val first = LibraryChanges.asyncWrite(this) { awaitCancellation() }
            detail.returnToCaller()
            runCurrent()
            assertFalse(detail.backResult.isInitialized)

            val response = CompletableDeferred<Unit>()
            LibraryChanges.asyncWrite(this) { response.await() }
            first.cancelAndJoin()
            runCurrent()
            assertFalse(detail.backResult.isInitialized)

            response.complete(Unit)
            runCurrent()
            assertEquals(true, detail.backResult.value)
        }

    @Test
    fun `cancelling an in-flight write while waiting for back returns unknown`() =
        runTest(dispatcher) {
            val detail = detail()
            val write = LibraryChanges.asyncWrite(this) { awaitCancellation() }
            detail.returnToCaller()
            runCurrent()
            write.cancelAndJoin()
            runCurrent()
            assertTrue(detail.backResult.isInitialized)
            assertNull(detail.backResult.value)
        }

    @Test
    fun `back does not wait for a write that started before opening the detail`() =
        runTest(dispatcher) {
            val response = CompletableDeferred<Unit>()
            val previousWrite = LibraryChanges.asyncWrite(this) { response.await() }
            val detail = detail()
            detail.returnToCaller()
            runCurrent()
            assertEquals(false, detail.backResult.value)
            previousWrite.cancel()
        }

    @Test
    fun `failed background edit leaves the feed repository scope available for the next edit`() =
        runTest(dispatcher) {
            val scope = CoroutineScope(dispatcher + SupervisorJob())
            try {
                val detail = detail()
                val failure = LibraryChanges.asyncWrite(scope) { throw IOException() }
                assertTrue(runCatching { failure.await() }.isFailure)
                LibraryChanges.asyncWrite(scope) { Unit }.await()
                detail.returnToCaller()
                runCurrent()
                assertEquals(true, detail.backResult.value)
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun `restored detail with no known write returns unknown`() =
        runTest(dispatcher) {
            val state = SavedStateHandle()
            detail(state)
            val restored = detail(state)
            restored.returnToCaller()
            runCurrent()
            assertTrue(restored.backResult.isInitialized)
            assertNull(restored.backResult.value)
        }

    private fun detail(state: SavedStateHandle = SavedStateHandle()) =
        NovelDetailViewModel(
            state,
            NotificationRepository(unused()),
            NovelRepository(unused()),
            UserNovelRepository(unused()),
            UserRepository(
                unused(),
                object : DataStore<Preferences> {
                    override val data = emptyFlow<Preferences>()

                    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = error("Unused")
                },
            ),
            GetNovelNotificationSettingUseCase(NovelNotificationRepository(unused())),
        )

    private inline fun <reified T> unused(): T =
        Proxy.newProxyInstance(
            T::class.java.classLoader,
            arrayOf(T::class.java),
        ) { _, method, _ -> error("Unexpected call: ${method.name}") } as T
}
