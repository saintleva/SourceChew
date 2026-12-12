package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.coroutines.ioDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import no.synth.kmpzip.okio.asSeekableSource
import no.synth.kmpzip.okio.asSource
import no.synth.kmpzip.zip.ZipFile
import no.synth.kmpzip.zip.safeEntrySegments
import okio.Buffer
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

private const val COPY_BUFFER_SIZE = 8192L

class BranchExtractor(
    private val fileSystem: FileSystem,
    private val dispatcher: CoroutineDispatcher = ioDispatcher
) {
    /**
     * Atomically extracts [zipPath] into [targetDirPath], stripping any single top-level directory
     * prefix (such as GitHub's `owner-repo-sha/`).
     *
     * Extraction happens into a staging directory first, with Zip Slip validation on every entry.
     * Only after all entries are extracted and the archive is closed does an atomic directory swap
     * replace [targetDirPath]. If an error or cancellation occurs, [targetDirPath] remains intact
     * and temporary staging/backup directories are cleaned up.
     */
    suspend fun extract(
        zipPath: Path,
        targetDirPath: Path,
        onExtractProgress: ((filesExtracted: Int, totalFiles: Int?) -> Unit)? = null
    ): String = withContext(dispatcher) {
        val parentDir = targetDirPath.parent
        if (parentDir != null && !fileSystem.exists(parentDir)) {
            fileSystem.createDirectories(parentDir)
        }

        val stagingDirPath = parentDir?.let { it / "${targetDirPath.name}.staging.tmp" }
            ?: "${targetDirPath.name}.staging.tmp".toPath()
        val backupDirPath = parentDir?.let { it / "${targetDirPath.name}.backup.tmp" }
            ?: "${targetDirPath.name}.backup.tmp".toPath()

        if (fileSystem.exists(stagingDirPath)) {
            fileSystem.deleteRecursively(stagingDirPath)
        }
        fileSystem.createDirectories(stagingDirPath)

        val normalizedStaging = stagingDirPath.normalized()

        try {
            fileSystem.openReadOnly(zipPath).use { handle ->
                val zipFile = ZipFile(handle.asSeekableSource())
                try {
                    val entries = zipFile.entries
                    val totalFiles = entries.size
                    var extractedCount = 0

                    onExtractProgress?.invoke(0, totalFiles)

                    // Detect GitHub zipball top-level directory prefix (e.g., owner-repo-sha/)
                    val firstDir = entries.firstOrNull()?.name?.takeIf { it.endsWith("/") }
                    val topPrefix = if (
                        firstDir != null &&
                        entries.all { it.name == firstDir || it.name.startsWith(firstDir) }
                    ) {
                        firstDir
                    } else {
                        null
                    }

                    for (entry in entries) {
                        currentCoroutineContext().ensureActive()

                        // Validate raw entry name before stripping prefix to prevent masked traversal
                        safeEntrySegments(entry.name)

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

                        val destinationPath = safeSegments.fold(normalizedStaging) { acc, seg -> acc / seg }.normalized()
                        require(isDescendantPath(destinationPath, normalizedStaging)) {
                            "Zip entry escapes target directory: ${entry.name}"
                        }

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
                                    val buffer = Buffer()
                                    while (true) {
                                        currentCoroutineContext().ensureActive()
                                        val bytesRead = source.read(buffer, COPY_BUFFER_SIZE)
                                        if (bytesRead == -1L) break
                                        sink.write(buffer, bytesRead)
                                    }
                                }
                            }
                        }

                        onExtractProgress?.invoke(extractedCount, totalFiles)
                    }
                } finally {
                    zipFile.close()
                }
            }

            // ZipFile and all streams are closed; perform atomic directory swap
            if (fileSystem.exists(backupDirPath)) {
                fileSystem.deleteRecursively(backupDirPath)
            }

            if (fileSystem.exists(targetDirPath)) {
                fileSystem.atomicMove(targetDirPath, backupDirPath)
                try {
                    fileSystem.atomicMove(stagingDirPath, targetDirPath)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    if (!fileSystem.exists(targetDirPath) && fileSystem.exists(backupDirPath)) {
                        try {
                            fileSystem.atomicMove(backupDirPath, targetDirPath)
                        } catch (_: Throwable) {
                            // Best-effort rollback
                        }
                    }
                    throw t
                }
                if (fileSystem.exists(backupDirPath)) {
                    fileSystem.deleteRecursively(backupDirPath)
                }
            } else {
                fileSystem.atomicMove(stagingDirPath, targetDirPath)
            }
        } finally {
            if (fileSystem.exists(stagingDirPath)) {
                fileSystem.deleteRecursively(stagingDirPath)
            }
        }

        targetDirPath.toString()
    }

    private fun isDescendantPath(path: Path, parent: Path): Boolean {
        if (path.root != parent.root) return false
        val pathSegments = path.segments
        val parentSegments = parent.segments
        if (pathSegments.size <= parentSegments.size) return false
        return pathSegments.subList(0, parentSegments.size) == parentSegments
    }
}
