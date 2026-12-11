package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.Result

/**
 * Consumer interface for receiving byte chunks from a stream or network response.
 */
fun interface ChunkConsumer {
    suspend fun accept(buffer: ByteArray, bytesRead: Int)
}

/**
 * Producer interface for generating or streaming byte chunks to `writer`.
 */
fun interface ChunkProducer {
    suspend fun produce(writer: ChunkConsumer)
}

/**
 * Downloader interface for downloading a branch archive and streaming byte chunks to `onChunk`.
 */
fun interface BranchDownloader {
    suspend fun download(onChunk: ChunkConsumer): Result<Unit, DetailsError>
}
