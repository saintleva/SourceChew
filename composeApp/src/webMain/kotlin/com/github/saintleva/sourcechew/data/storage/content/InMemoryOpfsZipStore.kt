package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchRef

/**
 * In-memory implementation of [OpfsZipStore] used as a fallback when OPFS is not supported.
 */
class InMemoryOpfsZipStore : OpfsZipStore {
    private val zipStorage = mutableMapOf<String, ByteArray>()

    override suspend fun saveZip(
        branchRef: BranchRef,
        producer: ChunkProducer
    ) {
        val key = keyFor(branchRef)
        val tempBuffer = mutableListOf<Byte>()
        try {
            producer.produce { buffer, bytesRead ->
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
        onChunk: ChunkConsumer
    ): Boolean {
        val bytes = zipStorage[keyFor(branchRef)] ?: return false
        val chunkSize = 8192
        var offset = 0
        while (offset < bytes.size) {
            val count = minOf(chunkSize, bytes.size - offset)
            val chunk = bytes.copyOfRange(offset, offset + count)
            onChunk.accept(chunk, count)
            offset += count
        }
        return true
    }

    override suspend fun deleteZip(branchRef: BranchRef) {
        zipStorage.remove(keyFor(branchRef))
    }

    private fun keyFor(branchRef: BranchRef): String {
        val owner = sanitizeStorageName(branchRef.repoRef.owner)
        val repo = sanitizeStorageName(branchRef.repoRef.name)
        val branch = sanitizeStorageName(branchRef.branch)
        return "$owner/$repo/$branch"
    }
}
