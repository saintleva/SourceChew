package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchRef
import kotlinx.coroutines.await
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.Uint8Array
import kotlin.js.Promise

fun isJsOpfsSupported(): Boolean {
    return try {
        js(
            """
            typeof navigator !== 'undefined' && 
            typeof navigator.storage !== 'undefined' && 
            typeof navigator.storage.getDirectory === 'function'
        """,
        ).unsafeCast<Boolean>()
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
        val ownerDir = getDirectoryHandle(archivesDir, sanitizeStorageName(branchRef.repoRef.owner), create)
        return getDirectoryHandle(ownerDir, sanitizeStorageName(branchRef.repoRef.name), create)
    }

    private suspend fun getFileHandle(
        repoDir: dynamic,
        branchName: String,
        create: Boolean
    ): dynamic {
        val options = if (create) js("({ create: true })") else js("({ create: false })")
        val fileName = "${sanitizeStorageName(branchName)}.zip"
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
                    val int8Array = buffer.unsafeCast<Int8Array>()
                    val uint8Array = Uint8Array(int8Array.buffer, int8Array.byteOffset, bytesRead)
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
            val arrayBuffer = arrayBufferPromise.await().unsafeCast<ArrayBuffer>()

            val int8Array = Int8Array(arrayBuffer)
            val chunkByteArray = ByteArray(count)
            chunkByteArray.unsafeCast<Int8Array>().set(int8Array)

            onChunk.accept(chunkByteArray, count)
            offset += count
        }
        return true
    }

    override suspend fun deleteZip(branchRef: BranchRef) {
        try {
            val repoDir = getRepoDirectoryHandle(branchRef, create = false)
            val fileName = "${sanitizeStorageName(branchRef.branch)}.zip"
            val removePromise = repoDir.removeEntry(fileName).unsafeCast<Promise<dynamic>>()
            removePromise.await()
        } catch (_: Throwable) {
            // Ignored if file or directory doesn't exist
        }
    }
}
