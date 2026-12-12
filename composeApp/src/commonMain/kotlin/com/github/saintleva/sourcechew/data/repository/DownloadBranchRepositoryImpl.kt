package com.github.saintleva.sourcechew.data.repository

import com.github.saintleva.sourcechew.data.network.DownloadBranchApiService
import com.github.saintleva.sourcechew.data.storage.content.BranchArchiveStorage
import com.github.saintleva.sourcechew.domain.coroutines.KeyedMutex
import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.models.DownloadBranchProgress
import com.github.saintleva.sourcechew.domain.models.DownloadBranchStatus
import com.github.saintleva.sourcechew.domain.repository.DownloadBranchRepository
import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.Result

class DownloadBranchRepositoryImpl(
    private val apiService: DownloadBranchApiService,
    private val archiveStorage: BranchArchiveStorage,
    private val keyedMutex: KeyedMutex<BranchRef> = KeyedMutex()
) : DownloadBranchRepository {

    override suspend fun downloadBranch(
        branchRef: BranchRef,
        onProgress: (DownloadBranchProgress) -> Unit
    ): Result<String, DetailsError> {
        return keyedMutex.withLock(branchRef) {
            archiveStorage.downloadAndExtract(
                branchRef = branchRef,
                downloader = { onChunk ->
                    apiService.downloadBranchZip(
                        branchRef = branchRef,
                        onChunk = onChunk,
                        onProgress = { bytesDownloaded, totalBytes ->
                            onProgress(DownloadBranchStatus.Downloading(bytesDownloaded, totalBytes))
                        }
                    )
                },
                onExtractProgress = { filesExtracted, totalFiles ->
                    onProgress(DownloadBranchStatus.Extracting(filesExtracted, totalFiles))
                }
            )
        }
    }
}
