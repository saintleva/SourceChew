package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.coroutines.ioDispatcher
import dev.karmakrafts.ssio.api.AsyncFileSystem
import dev.karmakrafts.ssio.api.Path
import dev.karmakrafts.ssio.api.buffered
import dev.karmakrafts.ssio.api.div
import dev.karmakrafts.ssio.api.getDriveLetter
import dev.karmakrafts.ssio.api.getSegments
import dev.karmakrafts.ssio.api.normalize
import dev.karmakrafts.ssio.api.use
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.io.Buffer
import no.synth.kmpzip.kotlinx.asSource
import no.synth.kmpzip.zip.ZipFile
import no.synth.kmpzip.zip.safeEntrySegments

private const val EXTRACT_BUFFER_SIZE = 8192L

class BranchExtractor(
    private val fileSystem: AsyncFileSystem,
    private val dispatcher: CoroutineDispatcher = ioDispatcher
) {
    /**
     * Atomically extracts [zipPath] into [targetDirPath], stripping any single top-level directory
     * prefix (such as GitHub's `owner-repo-sha/`).
     *
     * Extraction happens into a staging directory first, with Zip Slip validation on every entry.
     * Only after all entries are extracted and the archive is closed does directory swap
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
            ?: Path("${targetDirPath.name}.staging.tmp")
        val backupDirPath = parentDir?.let { it / "${targetDirPath.name}.backup.tmp" }
            ?: Path("${targetDirPath.name}.backup.tmp")

        fileSystem.deleteIfExists(stagingDirPath)
        fileSystem.createDirectories(stagingDirPath)

        val normalizedStaging = stagingDirPath.normalize()

        try {
            val zipBytes = fileSystem.source(zipPath).buffered().use { it.readByteArray() }
            val zipFile = ZipFile(zipBytes)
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

                    val destinationPath = safeSegments.fold(normalizedStaging) { acc, seg -> acc / seg }.normalize()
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

                        fileSystem.deleteIfExists(destinationPath)

                        val rawSource = zipFile.getInputStream(entry).asSource()
                        try {
                            fileSystem.sink(destinationPath, append = false).use { sink ->
                                val buffer = Buffer()
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val bytesRead = rawSource.readAtMostTo(buffer, EXTRACT_BUFFER_SIZE)
                                    if (bytesRead == -1L) break
                                    sink.write(buffer, bytesRead)
                                }
                                sink.flush()
                            }
                        } finally {
                            rawSource.close()
                        }
                    }

                    onExtractProgress?.invoke(extractedCount, totalFiles)
                }
            } finally {
                zipFile.close()
            }

            // ZipFile and all streams are closed; perform directory swap
            fileSystem.deleteIfExists(backupDirPath)

            if (fileSystem.exists(targetDirPath)) {
                fileSystem.moveDirectoryOrReplace(targetDirPath, backupDirPath)
                try {
                    fileSystem.moveDirectoryOrReplace(stagingDirPath, targetDirPath)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    if (!fileSystem.exists(targetDirPath) && fileSystem.exists(backupDirPath)) {
                        try {
                            fileSystem.moveDirectoryOrReplace(backupDirPath, targetDirPath)
                        } catch (_: Throwable) {
                            // Best-effort rollback
                        }
                    }
                    throw t
                }
                fileSystem.deleteIfExists(backupDirPath)
            } else {
                fileSystem.moveDirectoryOrReplace(stagingDirPath, targetDirPath)
            }
        } finally {
            fileSystem.deleteIfExists(stagingDirPath)
        }

        targetDirPath.toString()
    }

    private fun isDescendantPath(path: Path, parent: Path): Boolean {
        if (path.getDriveLetter() != parent.getDriveLetter()) return false
        if (path.isAbsolute != parent.isAbsolute) return false
        val pathSegments = path.getSegments()
        val parentSegments = parent.getSegments()
        if (pathSegments.size <= parentSegments.size) return false
        return pathSegments.subList(0, parentSegments.size) == parentSegments
    }
}
