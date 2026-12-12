package com.github.saintleva.sourcechew.domain.usecase

import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.models.DownloadBranchStatus
import com.github.saintleva.sourcechew.domain.repository.DownloadBranchRepository
import com.github.saintleva.sourcechew.domain.result.AppException
import com.github.saintleva.sourcechew.domain.result.DownloadBranchError
import com.github.saintleva.sourcechew.domain.result.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow

interface DownloadBranchUseCase {
    operator fun invoke(branchRef: BranchRef): Flow<DownloadBranchStatus>
}

class DownloadBranchUseCaseImpl(
    private val downloadBranchRepository: DownloadBranchRepository
) : DownloadBranchUseCase {

    override fun invoke(branchRef: BranchRef): Flow<DownloadBranchStatus> = channelFlow<DownloadBranchStatus> {
        send(DownloadBranchStatus.Downloading(bytesDownloaded = 0L, totalBytes = null))

        try {
            val result = downloadBranchRepository.downloadBranch(
                branchRef = branchRef,
                onProgress = { progress ->
                    // trySend emits progress non-blockingly; if channel is closed or full, result is safely dropped
                    trySend(progress as DownloadBranchStatus)
                }
            )

            when (result) {
                is Result.Success -> {
                    send(DownloadBranchStatus.Success(result.value))
                }
                is Result.Failure -> {
                    send(DownloadBranchStatus.Failed(DownloadBranchError.Details(result.error)))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AppException) {
            send(DownloadBranchStatus.Failed(DownloadBranchError.Infrastructure(e)))
        } catch (e: Exception) {
            send(DownloadBranchStatus.Failed(DownloadBranchError.Unknown(e)))
        }
    }.buffer(capacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
}
