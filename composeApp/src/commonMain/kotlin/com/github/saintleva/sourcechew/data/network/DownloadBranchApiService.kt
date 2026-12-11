package com.github.saintleva.sourcechew.data.network

import com.github.saintleva.sourcechew.data.storage.content.ChunkConsumer
import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.Result

interface DownloadBranchApiService {
    /**
     * Downloads the ZIP archive for [branchRef] and streams chunks to [onChunk].
     * Invokes [onProgress] with (bytesDownloaded, totalBytesOrNull).
     */
    suspend fun downloadBranchZip(
        branchRef: BranchRef,
        onChunk: ChunkConsumer,
        onProgress: (bytesDownloaded: Long, totalBytes: Long?) -> Unit
    ): Result<Unit, DetailsError>
}
