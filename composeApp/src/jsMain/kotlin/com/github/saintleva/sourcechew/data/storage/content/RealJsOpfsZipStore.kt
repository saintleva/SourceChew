package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchRef
import kotlinx.coroutines.await
import kotlin.js.Promise

fun isJsOpfsSupported(): Boolean {
    return try {
        js("""
            typeof navigator !== 'undefined' && 
            typeof navigator.storage !== 'undefined' && 
            typeof navigator.storage.getDirectory === 'function'
        """).unsafeCast<Boolean>()
    } catch (_: Throwable) {
        false
    }
}

class RealJsOpfsZipStore : OpfsZipStore {

    private suspend fun getDirectoryHandle(
        parent: dynamic,
        name: String,
        create: Boolean
    ): dynamic {
        val options = if (create) js("({ create: true })") else js("({ create: false })")
        val promise = parent.getDirectoryHandle(name, options).unsafeCast<Promise<dynamic>>()
        return promise.await()
    }

    private suspend fun getRepoDirectoryHandle(
        branchRef: BranchRef,
        create: Boolean
    ): dynamic {
        val rootPromise = js("navigator.storage.getDirectory()").unsafeCast<Promise<dynamic>>()
        val root = rootPromise.await()
        val archivesDir = getDirectoryHandle(root, "sourcechew-archives", create)
        val ownerDir = getDirectoryHandle(archivesDir, branchRef.repoRef.owner, create)
        return getDirectoryHandle(ownerDir, branchRef.repoRef.name, create)
    }

    private suspend fun getFileHandle(
        repoDir: dynamic,
        branchName: String,
        create: Boolean
    ): dynamic {
        val options = if (create) js("({ create: true })") else js("({ create: false })")
        val fileName = "$branchName.zip"
        val promise = repoDir.getFileHandle(fileName, options).unsafeCast<Promise<dynamic>>()
        return promise.await()
    }

    override suspend fun saveZip(
        branchRef: BranchRef,
        producer: ChunkProducer
    ) {
        val repoDir = getRepoDirectoryHandle(branchRef, create = true)
        val fileHandle = getFileHandle(repoDir, branchRef.branch, create = true)
        val writablePromise = fileHandle.createWritable().unsafeCast<Promise<dynamic>>()
        val writable = writablePromise.await()

        try {
            producer.produce { buffer, bytesRead ->
                if (bytesRead > 0) {
                    val slice = if (bytesRead == buffer.size) buffer else buffer.copyOfRange(0, bytesRead)
                    val uint8Array = js("new Uint8Array(slice)")
                    val writePromise = writable.write(uint8Array).unsafeCast<Promise<dynamic>>()
                    writePromise.await()
                }
            }
            val closePromise = writable.close().unsafeCast<Promise<dynamic>>()
            closePromise.await()
        } catch (t: Throwable) {
            try {
                val abortPromise = writable.abort().unsafeCast<Promise<dynamic>>()
                abortPromise.await()
            } catch (_: Throwable) {}
            try {
                deleteZip(branchRef)
            } catch (_: Throwable) {}
            throw t
        }
    }

    override suspend fun readZip(
        branchRef: BranchRef,
        onChunk: ChunkConsumer
    ): Boolean {
        val fileHandle = try {
            val repoDir = getRepoDirectoryHandle(branchRef, create = false)
            getFileHandle(repoDir, branchRef.branch, create = false)
        } catch (_: Throwable) {
            return false
        }

        val filePromise = fileHandle.getFile().unsafeCast<Promise<dynamic>>()
        val file = filePromise.await()
        val fileSizeNumber = file.size.unsafeCast<Number>().toDouble()
        val fileSize = fileSizeNumber.toLong()
        if (fileSize <= 0) return true

        val chunkSize = 64 * 1024
        var offset = 0L

        while (offset < fileSize) {
            val count = minOf(chunkSize.toLong(), fileSize - offset).toInt()
            val slice = file.slice(offset.toDouble(), (offset + count).toDouble())
            val arrayBufferPromise = slice.arrayBuffer().unsafeCast<Promise<dynamic>>()
            val arrayBuffer = arrayBufferPromise.await()

            val int8Array = js("new Int8Array(arrayBuffer)")
            val chunkByteArray = ByteArray(count)
            js("chunkByteArray.set(int8Array)")

            onChunk.accept(chunkByteArray, count)
            offset += count
        }
        return true
    }

    override suspend fun deleteZip(branchRef: BranchRef) {
        try {
            val repoDir = getRepoDirectoryHandle(branchRef, create = false)
            val removePromise = repoDir.removeEntry("${branchRef.branch}.zip").unsafeCast<Promise<dynamic>>()
            removePromise.await()
        } catch (_: Throwable) {
            // Ignored if file or directory doesn't exist
        }
    }
}
