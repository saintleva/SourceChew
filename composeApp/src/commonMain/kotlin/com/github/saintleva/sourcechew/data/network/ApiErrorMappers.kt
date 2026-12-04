package com.github.saintleva.sourcechew.data.network

import com.github.saintleva.sourcechew.domain.result.CommonApiError
import com.github.saintleva.sourcechew.domain.result.DetailsError
import io.github.aakira.napier.Napier
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

private val errorMapperJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * Parses error message from response body.
 */
suspend fun parseErrorMessage(response: HttpResponse, defaultMessage: String): String {
    val rawBody = response.bodyAsText()
    return try {
        val errorDto = errorMapperJson.decodeFromString<GithubErrorResponseDto>(rawBody)
        val details = errorDto.errors?.joinToString("; ") { detail ->
            detail.message
                ?: "Error in field '${detail.field}' (code: ${detail.code})"
        }
        val message = errorDto.message
        if (!details.isNullOrBlank()) {
            if (message != null) "$message: $details" else details
        } else {
            message ?: defaultMessage
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        rawBody.takeIf { it.isNotBlank() } ?: defaultMessage
    }
}

/**
 * Parses common GitHub API errors from [HttpResponse], checking status codes and
 * rate limiting headers (`x-ratelimit-remaining`, `retry-after`).
 */
suspend fun mapCommonApiError(response: HttpResponse): CommonApiError {
    val status = response.status

    val hasRateLimitExceededHeader = response.headers["x-ratelimit-remaining"]?.trim() == "0" ||
            response.headers.contains("retry-after")

    return when {
        status == HttpStatusCode.Unauthorized -> {
            CommonApiError.Unauthorized
        }
        status == HttpStatusCode.TooManyRequests -> {
            CommonApiError.RateLimitExceeded
        }
        status == HttpStatusCode.Forbidden -> {
            if (hasRateLimitExceededHeader) {
                CommonApiError.RateLimitExceeded
            } else {
                CommonApiError.CommonAccessError
            }
        }
        status == HttpStatusCode.BadRequest -> {
            CommonApiError.BadRequest(parseErrorMessage(response, "Bad Request (400)"))
        }
        status == HttpStatusCode.Conflict -> {
            CommonApiError.Conflict(parseErrorMessage(response, "Conflict (409)"))
        }
        status == HttpStatusCode.UnprocessableEntity -> {
            CommonApiError.UnprocessableEntity(parseErrorMessage(response, "Unprocessable Entity (422)"))
        }
        status.value in 500..599 -> {
            CommonApiError.ServerError
        }
        else -> {
            val message = parseErrorMessage(response, "Unknown error (${status.value})")
            Napier.e(tag = "ApiErrorMappers") {
                "Unknown error: ${status.value}, body: $message"
            }
            CommonApiError.UnknownApiError(status.value, message)
        }
    }
}

/**
 * Maps [HttpResponse] to [DetailsError], mapping 404 to [DetailsError.ResourceNotFound]
 * and delegating standard HTTP error codes to [mapCommonApiError].
 */
suspend fun mapDetailsError(response: HttpResponse): DetailsError {
    return if (response.status == HttpStatusCode.NotFound) {
        DetailsError.ResourceNotFound
    } else {
        mapCommonApiError(response)
    }
}
