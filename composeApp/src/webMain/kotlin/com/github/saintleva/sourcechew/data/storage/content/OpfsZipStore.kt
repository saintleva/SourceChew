package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchRef

interface OpfsZipStore {
    /**
     * Streams incoming chunks into OPFS at `sourcechew-archives/<owner>/<repo>/<branch>.zip`.
     * Atomically commits on success, or aborts/deletes on failure or cancellation.
     */
    suspend fun saveZip(
        branchRef: BranchRef,
        writeChunks: suspend (writeChunk: suspend (buffer: ByteArray, bytesRead: Int) -> Unit) -> Unit
    )

    /**
     * Reads the zip archive from OPFS for [branchRef] and streams it into [onChunk].
     * Returns true if file was found and read, false otherwise.
     */
    suspend fun readZip(
        branchRef: BranchRef,
        onChunk: suspend (buffer: ByteArray, bytesRead: Int) -> Unit
    ): Boolean

    /**
     * Deletes the zip archive from OPFS for [branchRef] if it exists.
     */
    suspend fun deleteZip(branchRef: BranchRef)
}

expect fun createPlatformOpfsZipStore(): OpfsZipStore

class InMemoryOpfsZipStore : OpfsZipStore {
    private val zipStorage = mutableMapOf<String, ByteArray>()

    override suspend fun saveZip(
        branchRef: BranchRef,
        writeChunks: suspend (writeChunk: suspend (buffer: ByteArray, bytesRead: Int) -> Unit) -> Unit
    ) {
        val key = keyFor(branchRef)
        val tempBuffer = mutableListOf<Byte>()
        try {
            writeChunks { buffer, bytesRead ->
                for (i in 0 until bytesRead) {
                    tempBuffer.add(buffer[i])
                }
            }
            zipStorage[key] = tempBuffer.toByteArray()
        } catch (t: Throwable) {
            zipStorage.remove(key)
            throw t
        }
    }

    override suspend fun readZip(
        branchRef: BranchRef,
        onChunk: suspend (buffer: ByteArray, bytesRead: Int) -> Unit
    ): Boolean {
        val bytes = zipStorage[keyFor(branchRef)] ?: return false
        val chunkSize = 8192
        var offset = 0
        while (offset < bytes.size) {
            val count = minOf(chunkSize, bytes.size - offset)
            val chunk = bytes.copyOfRange(offset, offset + count)
            onChunk(chunk, count)
            offset += count
        }
        return true
    }

    override suspend fun deleteZip(branchRef: BranchRef) {
        zipStorage.remove(keyFor(branchRef))
    }

    private fun keyFor(branchRef: BranchRef): String {
        return "${branchRef.repoRef.owner}/${branchRef.repoRef.name}/${branchRef.branch}"
    }
}
