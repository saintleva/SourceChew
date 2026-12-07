package com.github.saintleva.sourcechew.data.storage.content

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import no.synth.kmpzip.okio.asSeekableSource
import no.synth.kmpzip.okio.asSource
import no.synth.kmpzip.zip.ZipFile
import no.synth.kmpzip.zip.safeEntrySegments
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

class BranchExtractor(
    private val fileSystem: FileSystem
) {
    /**
     * Extracts [zipPath] into [targetDirPath], stripping any single top-level directory prefix
     * (such as GitHub's `owner-repo-sha/`).
     * Reports progress via [onExtractProgress].
     * Cleans up [targetDirPath] if an error or cancellation occurs.
     */
    suspend fun extract(
        zipPath: Path,
        targetDirPath: Path,
        onExtractProgress: ((filesExtracted: Int, totalFiles: Int?) -> Unit)? = null
    ): String {
        val parentDir = targetDirPath.parent
        if (parentDir != null && !fileSystem.exists(parentDir)) {
            fileSystem.createDirectories(parentDir)
        }

        if (fileSystem.exists(targetDirPath)) {
            fileSystem.deleteRecursively(targetDirPath)
        }
        fileSystem.createDirectories(targetDirPath)

        val zipFile = try {
            val handle = fileSystem.openReadOnly(zipPath)
            ZipFile(handle.asSeekableSource())
        } catch (t: Throwable) {
            if (fileSystem.exists(targetDirPath)) {
                fileSystem.deleteRecursively(targetDirPath)
            }
            throw t
        }

        try {
            val entries = zipFile.entries
            val totalFiles = entries.size
            var extractedCount = 0

            onExtractProgress?.invoke(0, totalFiles)

            // Detect GitHub zipball top-level directory prefix (e.g., owner-repo-sha/)
            val firstDir = entries.firstOrNull()?.name?.takeIf { it.endsWith("/") }
            val topPrefix = if (firstDir != null && entries.all { it.name == firstDir || it.name.startsWith(firstDir) }) {
                firstDir
            } else {
                null
            }

            try {
                for (entry in entries) {
                    currentCoroutineContext().ensureActive()

                    extractedCount++
                    if (topPrefix != null && entry.name == topPrefix) {
                        onExtractProgress?.invoke(extractedCount, totalFiles)
                        continue
                    }

                    val relativeName = if (topPrefix != null && entry.name.startsWith(topPrefix)) {
                        entry.name.removePrefix(topPrefix)
                    } else {
                        entry.name
                    }

                    // Secure path segments (prevents Zip Slip)
                    val safeSegments = safeEntrySegments(relativeName)
                    if (safeSegments.isEmpty()) {
                        onExtractProgress?.invoke(extractedCount, totalFiles)
                        continue
                    }

                    val destinationPath = safeSegments.fold(targetDirPath) { acc, seg -> acc / seg }
                    val isDirectory = entry.isDirectory || entry.name.endsWith("/")

                    if (isDirectory) {
                        fileSystem.createDirectories(destinationPath)
                    } else {
                        val destParent = destinationPath.parent
                        if (destParent != null && !fileSystem.exists(destParent)) {
                            fileSystem.createDirectories(destParent)
                        }

                        zipFile.getInputStream(entry).asSource().buffer().use { source ->
                            fileSystem.sink(destinationPath).buffer().use { sink ->
                                sink.writeAll(source)
                            }
                        }
                    }

                    onExtractProgress?.invoke(extractedCount, totalFiles)
                }
            } catch (t: Throwable) {
                if (fileSystem.exists(targetDirPath)) {
                    fileSystem.deleteRecursively(targetDirPath)
                }
                throw t
            }
        } finally {
            zipFile.close()
        }

        return targetDirPath.toString()
    }
}
