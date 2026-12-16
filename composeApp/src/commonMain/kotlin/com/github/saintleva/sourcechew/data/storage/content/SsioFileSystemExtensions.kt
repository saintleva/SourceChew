package com.github.saintleva.sourcechew.data.storage.content

import dev.karmakrafts.ssio.api.AsyncFileSystem
import dev.karmakrafts.ssio.api.Path
import dev.karmakrafts.ssio.api.div
import dev.karmakrafts.ssio.api.use
import kotlinx.io.Buffer

private const val EXTENSION_COPY_BUFFER_SIZE = 8192L

/**
 * Returns true if a path exists and is a directory.
 */
suspend fun AsyncFileSystem.isDirectory(path: Path): Boolean {
    return metadataOrNull(path)?.isDirectory == true
}

/**
 * Returns true if a path exists and is a regular file.
 */
suspend fun AsyncFileSystem.isRegularFile(path: Path): Boolean {
    return metadataOrNull(path)?.isRegularFile == true
}

/**
 * Safely deletes a file or directory recursively if it exists.
 */
suspend fun AsyncFileSystem.deleteRecursively(path: Path) {
    if (!exists(path)) return
    val metadata = metadataOrNull(path) ?: return
    if (metadata.isDirectory) {
        val children = list(path)
        for (child in children) {
            deleteRecursively(child)
        }
    }
    delete(path, mustExist = false)
}

/**
 * Safely deletes [path] if it exists.
 */
suspend fun AsyncFileSystem.deleteIfExists(path: Path) {
    if (exists(path)) {
        deleteRecursively(path)
    }
}

/**
 * Recursively copies [sourceDir] to [targetDir].
 */
suspend fun AsyncFileSystem.copyDirectoryRecursively(sourceDir: Path, targetDir: Path) {
    if (!exists(targetDir)) {
        createDirectories(targetDir)
    }
    val children = list(sourceDir)
    for (child in children) {
        val dest = targetDir / child.name
        val meta = metadataOrNull(child)
        if (meta?.isDirectory == true) {
            copyDirectoryRecursively(child, dest)
        } else {
            deleteIfExists(dest)
            val destParent = dest.parent
            if (destParent != null && !exists(destParent)) {
                createDirectories(destParent)
            }
            source(child).use { inSource ->
                sink(dest, append = false).use { outSink ->
                    val buffer = Buffer()
                    while (true) {
                        val bytesRead = inSource.readAtMostTo(buffer, EXTENSION_COPY_BUFFER_SIZE)
                        if (bytesRead == -1L) break
                        outSink.write(buffer, bytesRead)
                    }
                    outSink.flush()
                }
            }
        }
    }
}

/**
 * Atomically moves or replaces [sourceDir] with [targetDir].
 * Falls back to recursive copy and deletion on filesystems where directory move is unsupported (such as OPFS in ssio 1.4.0).
 */
suspend fun AsyncFileSystem.moveDirectoryOrReplace(sourceDir: Path, targetDir: Path) {
    try {
        move(sourceDir, targetDir)
        if (exists(targetDir) && !exists(sourceDir)) {
            return
        }
    } catch (_: Throwable) {
        // Fallback when move fails for directories
    }

    copyDirectoryRecursively(sourceDir, targetDir)
    deleteRecursively(sourceDir)
}
