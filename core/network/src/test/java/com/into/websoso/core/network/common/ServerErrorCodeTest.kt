package com.into.websoso.core.network.common

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class ServerErrorCodeTest {
    @Test
    fun `에러 본문의 code를 읽는다`() {
        val error = httpException(400, """{"code":"FEED-006","message":"비공개 컬렉션"}""")

        assertEquals("FEED-006", error.serverErrorCode())
    }

    @Test
    fun `상태 코드와 상관없이 본문의 code를 읽는다`() {
        assertEquals("BLOCK-007", httpException(403, """{"code":"BLOCK-007","message":"차단"}""").serverErrorCode())
        assertEquals("COLLECTION-001", httpException(404, """{"code":"COLLECTION-001","message":"없음"}""").serverErrorCode())
    }

    @Test
    fun `같은 예외에서 여러 번 읽어도 같은 code를 돌려준다`() {
        val error = httpException(404, """{"code":"COLLECTION-001","message":"없음"}""")

        assertEquals("COLLECTION-001", error.serverErrorCode())
        assertEquals("COLLECTION-001", error.serverErrorCode())
    }

    @Test
    fun `모르는 필드가 있어도 code를 읽는다`() {
        val error = httpException(400, """{"code":"FEED-006","message":"m","timestamp":"2026-12-18"}""")

        assertEquals("FEED-006", error.serverErrorCode())
    }

    @Test
    fun `본문이 JSON이 아니거나 code가 없으면 null이다`() {
        assertNull(httpException(500, "Internal Server Error").serverErrorCode())
        assertNull(httpException(400, """{"message":"code 없음"}""").serverErrorCode())
        assertNull(httpException(400, """{"code":null}""").serverErrorCode())
        assertNull(httpException(400, """{"code":""}""").serverErrorCode())
        assertNull(httpException(400, "").serverErrorCode())
    }

    @Test
    fun `HTTP 에러가 아니면 null이다`() {
        assertNull(IOException("network").serverErrorCode())
        assertNull(IllegalStateException("state").serverErrorCode())
    }

    private fun httpException(
        code: Int,
        body: String,
    ): HttpException = HttpException(Response.error<Unit>(code, body.toResponseBody("application/json".toMediaType())))
}
