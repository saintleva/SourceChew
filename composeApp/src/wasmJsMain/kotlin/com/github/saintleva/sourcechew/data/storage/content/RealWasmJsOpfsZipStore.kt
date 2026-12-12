package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchRef
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.js.ExperimentalWasmJsInterop
import kotlinx.coroutines.suspendCancellableCoroutine

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("() => typeof navigator !== 'undefined' && typeof navigator.storage !== 'undefined' && typeof navigator.storage.getDirectory === 'function'")
external fun isWasmJsOpfsSupported(): Boolean

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
(owner, repo, branch, onSuccess, onError) => {
    (async () => {
        try {
            const root = await navigator.storage.getDirectory();
            const archives = await root.getDirectoryHandle('sourcechew-archives', { create: true });
            const ownerDir = await archives.getDirectoryHandle(owner, { create: true });
            const repoDir = await ownerDir.getDirectoryHandle(repo, { create: true });
            const fileHandle = await repoDir.getFileHandle(branch + '.zip', { create: true });
            const writable = await fileHandle.createWritable();
            onSuccess(writable);
        } catch (e) {
            onError(e ? (e.message || String(e)) : 'Error creating OPFS writable stream');
        }
    })();
}
"""
)
private external fun jsCreateWritableStream(
    owner: String,
    repo: String,
    branch: String,
    onSuccess: (JsAny) -> Unit,
    onError: (JsString) -> Unit
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
(str, length) => {
    const uint8 = new Uint8Array(length);
    for (let i = 0; i < length; i++) {
        uint8[i] = str.charCodeAt(i);
    }
    return uint8;
}
"""
)
private external fun jsCreateUint8ArrayFromString(str: String, length: Int): JsAny

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
(writable, uint8Array, onSuccess, onError) => {
    (async () => {
        try {
            await writable.write(uint8Array);
            onSuccess(null);
        } catch (e) {
            onError(e ? (e.message || String(e)) : 'Error writing OPFS chunk');
        }
    })();
}
"""
)
private external fun jsWriteWritableChunk(
    writable: JsAny,
    uint8Array: JsAny,
    onSuccess: (JsAny?) -> Unit,
    onError: (JsString) -> Unit
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
(writable, onSuccess, onError) => {
    (async () => {
        try {
            await writable.close();
            onSuccess(null);
        } catch (e) {
            onError(e ? (e.message || String(e)) : 'Error closing OPFS stream');
        }
    })();
}
"""
)
private external fun jsCloseWritable(
    writable: JsAny,
    onSuccess: (JsAny?) -> Unit,
    onError: (JsString) -> Unit
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
(writable, onSuccess, onError) => {
    (async () => {
        try {
            await writable.abort();
            onSuccess();
        } catch (e) {
            onError(e ? (e.message || String(e)) : 'Error aborting OPFS stream');
        }
    })();
}
"""
)
private external fun jsAbortWritable(
    writable: JsAny,
    onSuccess: () -> Unit,
    onError: (JsString) -> Unit
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
(owner, repo, branch, onSuccess, onError) => {
    (async () => {
        try {
            const root = await navigator.storage.getDirectory();
            const archives = await root.getDirectoryHandle('sourcechew-archives', { create: false });
            const ownerDir = await archives.getDirectoryHandle(owner, { create: false });
            const repoDir = await ownerDir.getDirectoryHandle(repo, { create: false });
            const fileHandle = await repoDir.getFileHandle(branch + '.zip', { create: false });
            const file = await fileHandle.getFile();
            onSuccess(file);
        } catch (e) {
            onError(e ? (e.message || String(e)) : 'File not found');
        }
    })();
}
"""
)
private external fun jsGetFile(
    owner: String,
    repo: String,
    branch: String,
    onSuccess: (JsAny) -> Unit,
    onError: (JsString) -> Unit
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(file) => file.size")
private external fun jsGetFileSize(file: JsAny): Double

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
(file, offset, length, onSuccess, onError) => {
    (async () => {
        try {
            const slice = file.slice(offset, offset + length);
            const arrayBuffer = await slice.arrayBuffer();
            const uint8Array = new Uint8Array(arrayBuffer);
            onSuccess(uint8Array);
        } catch (e) {
            onError(e ? (e.message || String(e)) : 'Error reading OPFS chunk');
        }
    })();
}
"""
)
private external fun jsReadChunkSlice(
    file: JsAny,
    offset: Double,
    length: Double,
    onSuccess: (JsAny) -> Unit,
    onError: (JsString) -> Unit
)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
(uint8Array, length) => {
    let result = '';
    const chunkSize = 8192;
    for (let i = 0; i < length; i += chunkSize) {
        const sub = uint8Array.subarray(i, Math.min(i + chunkSize, length));
        result += String.fromCharCode.apply(null, sub);
    }
    return result;
}
"""
)
private external fun jsUint8ArrayToString(uint8Array: JsAny, length: Int): String

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
(owner, repo, branch, onSuccess, onError) => {
    (async () => {
        try {
            const root = await navigator.storage.getDirectory();
            const archives = await root.getDirectoryHandle('sourcechew-archives', { create: false });
            const ownerDir = await archives.getDirectoryHandle(owner, { create: false });
            const repoDir = await ownerDir.getDirectoryHandle(repo, { create: false });
            await repoDir.removeEntry(branch + '.zip');
            onSuccess();
        } catch (e) {
            onError(e ? (e.message || String(e)) : 'Error deleting file');
        }
    })();
}
"""
)
private external fun jsDeleteFile(
    owner: String,
    repo: String,
    branch: String,
    onSuccess: () -> Unit,
    onError: (JsString) -> Unit
)

@OptIn(ExperimentalWasmJsInterop::class)
class RealWasmJsOpfsZipStore : OpfsZipStore {

    private suspend fun abortWritableSafely(writable: JsAny) {
        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                jsAbortWritable(
                    writable = writable,
                    onSuccess = { continuation.resume(Unit) },
                    onError = { continuation.resume(Unit) }
                )
            }
        } catch (_: Throwable) {}
    }

    override suspend fun saveZip(
        branchRef: BranchRef,
        producer: ChunkProducer
    ) {
        val owner = sanitizeStorageName(branchRef.repoRef.owner)
        val repo = sanitizeStorageName(branchRef.repoRef.name)
        val branch = sanitizeStorageName(branchRef.branch)

        val writable = suspendCancellableCoroutine<JsAny> { continuation ->
            jsCreateWritableStream(
                owner = owner,
                repo = repo,
                branch = branch,
                onSuccess = { res -> continuation.resume(res) },
                onError = { err -> continuation.resumeWithException(IllegalStateException(err.toString())) }
            )
        }

        try {
            producer.produce { buffer, bytesRead ->
                if (bytesRead > 0) {
                    val str = CharArray(bytesRead) { buffer[it].toInt().and(0xFF).toChar() }.concatToString()
                    val uint8Array = jsCreateUint8ArrayFromString(str, bytesRead)
                    suspendCancellableCoroutine<Unit> { continuation ->
                        jsWriteWritableChunk(
                            writable = writable,
                            uint8Array = uint8Array,
                            onSuccess = { continuation.resume(Unit) },
                            onError = { err -> continuation.resumeWithException(IllegalStateException(err.toString())) }
                        )
                    }
                }
            }

            suspendCancellableCoroutine<Unit> { continuation ->
                jsCloseWritable(
                    writable = writable,
                    onSuccess = { continuation.resume(Unit) },
                    onError = { err -> continuation.resumeWithException(IllegalStateException(err.toString())) }
                )
            }
        } catch (t: Throwable) {
            abortWritableSafely(writable)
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
        val owner = sanitizeStorageName(branchRef.repoRef.owner)
        val repo = sanitizeStorageName(branchRef.repoRef.name)
        val branch = sanitizeStorageName(branchRef.branch)

        val file = try {
            suspendCancellableCoroutine<JsAny> { continuation ->
                jsGetFile(
                    owner = owner,
                    repo = repo,
                    branch = branch,
                    onSuccess = { res -> continuation.resume(res) },
                    onError = { err -> continuation.resumeWithException(IllegalStateException(err.toString())) }
                )
            }
        } catch (_: Throwable) {
            return false
        }

        val fileSize = jsGetFileSize(file).toLong()
        if (fileSize <= 0) return true

        val chunkSize = 64 * 1024
        var offset = 0L

        while (offset < fileSize) {
            val count = minOf(chunkSize.toLong(), fileSize - offset).toInt()
            val uint8Array = suspendCancellableCoroutine<JsAny> { continuation ->
                jsReadChunkSlice(
                    file = file,
                    offset = offset.toDouble(),
                    length = count.toDouble(),
                    onSuccess = { res -> continuation.resume(res) },
                    onError = { err -> continuation.resumeWithException(IllegalStateException(err.toString())) }
                )
            }

            val str = jsUint8ArrayToString(uint8Array, count)
            val byteArray = ByteArray(count)
            for (i in 0 until count) {
                byteArray[i] = str[i].code.toByte()
            }

            onChunk.accept(byteArray, count)
            offset += count
        }
        return true
    }

    override suspend fun deleteZip(branchRef: BranchRef) {
        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                jsDeleteFile(
                    owner = sanitizeStorageName(branchRef.repoRef.owner),
                    repo = sanitizeStorageName(branchRef.repoRef.name),
                    branch = sanitizeStorageName(branchRef.branch),
                    onSuccess = { continuation.resume(Unit) },
                    onError = { continuation.resume(Unit) }
                )
            }
        } catch (_: Throwable) {}
    }
}
