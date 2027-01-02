package com.into.websoso.core.network.common

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.HttpException

@Serializable
internal data class ServerErrorResponseDto(
    @SerialName("code")
    val code: String? = null,
)

private val serverErrorJson = Json { ignoreUnknownKeys = true }

/**
 * 서버 에러 응답 본문 `{"code": "...", "message": "..."}`의 code를 읽습니다.
 * HTTP 에러가 아니거나 본문이 없거나 형식이 다르면 null입니다.
 * 본문을 소비하지 않고 읽으므로 같은 예외에 여러 번 불러도 같은 값을 돌려줍니다.
 */
fun Throwable.serverErrorCode(): String? {
    val errorBody = (this as? HttpException)?.response()?.errorBody() ?: return null
    val body = runCatching { errorBody.source().peek().readUtf8() }.getOrNull()
    return parseServerErrorCode(body)
}

internal fun parseServerErrorCode(body: String?): String? {
    if (body.isNullOrBlank()) return null
    return runCatching { serverErrorJson.decodeFromString<ServerErrorResponseDto>(body).code }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}
