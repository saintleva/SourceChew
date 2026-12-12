package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchRef

interface OpfsZipStore {
    /**
     * Streams incoming chunks from [producer] into OPFS at `sourcechew-archives/<owner>/<repo>/<branch>.zip`.
     * Atomically commits on success, or aborts/deletes on failure or cancellation.
     */
    suspend fun saveZip(
        branchRef: BranchRef,
        producer: ChunkProducer
    )

    /**
     * Reads the zip archive from OPFS for [branchRef] and streams it into [onChunk].
     * Returns true if file was found and read, false otherwise.
     */
    suspend fun readZip(
        branchRef: BranchRef,
        onChunk: ChunkConsumer
    ): Boolean

    /**
     * Deletes the zip archive from OPFS for [branchRef] if it exists.
     */
    suspend fun deleteZip(branchRef: BranchRef)
}

expect fun createPlatformOpfsZipStore(): OpfsZipStore
