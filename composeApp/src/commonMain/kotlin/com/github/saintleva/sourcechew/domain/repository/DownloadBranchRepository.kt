package com.github.saintleva.sourcechew.domain.repository

import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.models.DownloadBranchProgress
import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.Result

interface DownloadBranchRepository {
    /**
     * Downloads and prepares the branch archive while reporting progress via [onProgress].
     * Guarantees atomic, serialized execution per [branchRef] and automatic cleanup of temporary files.
     * Returns the target directory path on success or [DetailsError] on failure.
     */
    suspend fun downloadBranch(
        branchRef: BranchRef,
        onProgress: (DownloadBranchProgress) -> Unit = {}
    ): Result<String, DetailsError>
}
