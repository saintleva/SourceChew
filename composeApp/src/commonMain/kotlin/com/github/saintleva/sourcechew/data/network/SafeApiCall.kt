package com.github.saintleva.sourcechew.data.network

import com.github.saintleva.sourcechew.data.network.utils.isNetworkException
import com.github.saintleva.sourcechew.domain.result.AppException
import com.github.saintleva.sourcechew.domain.result.NetworkException
import com.github.saintleva.sourcechew.domain.result.UnknownInfrastructureException
import io.github.aakira.napier.Napier
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.RedirectResponseException
import io.ktor.client.plugins.ServerResponseException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Executes a network call and translates low-level network/infrastructure exceptions into domain exceptions
 * ([NetworkException], [UnknownInfrastructureException]), while preserving coroutine cancellation
 * and domain [AppException]s.
 */
suspend inline fun <T> executeSafeApiCall(
    logTag: String,
    crossinline block: suspend () -> T
): T {
    try {
        return block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: AppException) {
        throw e
    } catch (e: Exception) {
        // This block catches exceptions that occur *before* we can inspect the HTTP response.
        // This includes network issues (no internet), DNS problems, timeouts, etc.
        val domainException = when {
            isNetworkException(e) -> NetworkException(e)
            e is ServerResponseException || e is RedirectResponseException ||
                    e is ClientRequestException -> UnknownInfrastructureException(e)
            else -> {
                Napier.d(tag = logTag) {
                    "Caught unknown exception class: ${e::class.simpleName}, message: ${e.message}"
                }
                UnknownInfrastructureException(e)
            }
        }

        Napier.d(tag = logTag, throwable = domainException) {
            "before 'throw domainException'"
        }
        throw domainException
    }
}
