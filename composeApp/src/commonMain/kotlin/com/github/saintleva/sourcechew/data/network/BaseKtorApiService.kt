package com.github.saintleva.sourcechew.data.network

import com.github.saintleva.sourcechew.domain.result.AppError
import com.github.saintleva.sourcechew.domain.result.AppException
import com.github.saintleva.sourcechew.domain.result.DeserializationException
import com.github.saintleva.sourcechew.domain.result.Result
import io.ktor.client.statement.HttpResponse
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException

interface BaseKtorApiService<Request, out Answer, out Error : AppError> {

    // Performs the actual HTTP request
    suspend fun getHttpResponse(request: Request): HttpResponse

    // Delegated parsing of successful response to the specific subclass
    suspend fun deserializeSuccess(response: HttpResponse): Answer

    // Delegated mapping of non-successful response to the specific error type
    suspend fun mapErrorResponse(response: HttpResponse): Error

    suspend fun getAnswer(request: Request): Result<Answer, Error> {
        val logTag = this::class.simpleName ?: "BaseKtorApiService"
        return executeSafeApiCall(logTag) {
            val response = getHttpResponse(request)

            when {
                // Handle successful responses
                response.status.isSuccess() -> {
                    try {
                        Result.Success(deserializeSuccess(response))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: AppException) {
                        throw e
                    } catch (e: Exception) {
                        throw DeserializationException(e)
                    }
                }

                // Handle expected API errors and map them to DomainError
                else -> {
                    Result.Failure(mapErrorResponse(response))
                }
            }
        }
    }
}
