package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.Result

interface BranchArchiveStorage {
    /**
     * Atomically downloads the branch archive via [download] and extracts it into the target filesystem.
     * Guarantees no partial archives or partially extracted directories remain on failure or cancellation.
     *
     * @return Target extracted directory path on success, or [DetailsError] on failure.
     */
    suspend fun downloadAndExtract(
        branchRef: BranchRef,
        download: suspend (
            onChunk: suspend (buffer: ByteArray, bytesRead: Int) -> Unit
        ) -> Result<Unit, DetailsError>,
        onExtractProgress: (filesExtracted: Int, totalFiles: Int?) -> Unit
    ): Result<String, DetailsError>

    /**
     * Deletes any cached archive and extracted files associated with [branchRef].
     */
    suspend fun deleteBranch(branchRef: BranchRef)
}
