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
import no.synth.kmpzip.zip.ZipEntry
import no.synth.kmpzip.zip.ZipFile
import no.synth.kmpzip.zip.safeEntrySegments

private const val EXTRACT_BUFFER_SIZE = 8192L

data class ZipSecurityConfig(
    val maxZipSizeBytes: Long = 300L * 1024 * 1024,
    val maxTotalUncompressedBytes: Long = 500L * 1024 * 1024,
    val maxSingleFileBytes: Long = 100L * 1024 * 1024,
    val maxTotalEntries: Int = 10_000,
    val maxPathDepth: Int = 30
)

private data class StagingPaths(
    val targetDirPath: Path,
    val stagingDirPath: Path,
    val backupDirPath: Path,
    val normalizedStaging: Path
)

class HenrikBranchExtractor(
    private val fileSystem: AsyncFileSystem,
    private val securityConfig: ZipSecurityConfig = ZipSecurityConfig(),
    private val dispatcher: CoroutineDispatcher = ioDispatcher
) : BranchExtractor {

    override suspend fun extract(
        zipPath: Path,
        targetDirPath: Path,
        onExtractProgress: ((filesExtracted: Int, totalFiles: Int?) -> Unit)?
    ): String = withContext(dispatcher) {
        val stagingPaths = prepareStagingDirectories(targetDirPath)

        try {
            validateZipSize(zipPath)

            val zipBytes = fileSystem.source(zipPath).buffered().use { it.readByteArray() }
            val zipFile = ZipFile(zipBytes)
            try {
                extractZipEntries(zipFile, stagingPaths.normalizedStaging, onExtractProgress)
            } finally {
                zipFile.close()
            }

            swapStagingToTarget(stagingPaths)
        } finally {
            fileSystem.deleteIfExists(stagingPaths.stagingDirPath)
        }

        targetDirPath.toString()
    }

    private suspend fun prepareStagingDirectories(targetDirPath: Path): StagingPaths {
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

        return StagingPaths(
            targetDirPath = targetDirPath,
            stagingDirPath = stagingDirPath,
            backupDirPath = backupDirPath,
            normalizedStaging = stagingDirPath.normalize()
        )
    }

    private suspend fun validateZipSize(zipPath: Path) {
        val zipFileSize = fileSystem.metadataOrNull(zipPath)?.size ?: 0L
        if (zipFileSize > securityConfig.maxZipSizeBytes) {
            throw IllegalStateException(
                "ZIP archive size ($zipFileSize bytes) exceeds maximum allowed size (${securityConfig.maxZipSizeBytes} bytes)"
            )
        }
    }

    private fun detectTopPrefix(entries: List<ZipEntry>): String? {
        val firstDir = entries.firstOrNull()?.name?.takeIf { it.endsWith("/") }
        return if (
            firstDir != null &&
            entries.all { it.name == firstDir || it.name.startsWith(firstDir) }
        ) {
            firstDir
        } else {
            null
        }
    }

    private suspend fun extractZipEntries(
        zipFile: ZipFile,
        normalizedStaging: Path,
        onExtractProgress: ((filesExtracted: Int, totalFiles: Int?) -> Unit)?
    ) {
        val entries = zipFile.entries
        val totalFiles = entries.size
        if (totalFiles > securityConfig.maxTotalEntries) {
            throw IllegalStateException(
                "ZIP archive contains $totalFiles entries, exceeding maximum allowed limit of ${securityConfig.maxTotalEntries}"
            )
        }

        var extractedCount = 0
        var totalExtractedBytes = 0L

        onExtractProgress?.invoke(0, totalFiles)

        val topPrefix = detectTopPrefix(entries)

        for (entry in entries) {
            currentCoroutineContext().ensureActive()

            // Validate raw entry name before stripping prefix to prevent masked traversal
            safeEntrySegments(entry.name)

            extractedCount++
            if (topPrefix != null && entry.name == topPrefix) {
                onExtractProgress?.invoke(extractedCount, totalFiles)
                continue
            }

            val destinationPath = resolveDestinationPath(entry, topPrefix, normalizedStaging)
            if (destinationPath == null) {
                onExtractProgress?.invoke(extractedCount, totalFiles)
                continue
            }

            val isDirectory = entry.isDirectory || entry.name.endsWith("/")
            if (isDirectory) {
                fileSystem.createDirectories(destinationPath)
            } else {
                totalExtractedBytes += extractEntryFile(zipFile, entry, destinationPath, totalExtractedBytes)
            }

            onExtractProgress?.invoke(extractedCount, totalFiles)
        }
    }

    private fun resolveDestinationPath(
        entry: ZipEntry,
        topPrefix: String?,
        normalizedStaging: Path
    ): Path? {
        val relativeName = if (topPrefix != null && entry.name.startsWith(topPrefix)) {
            entry.name.removePrefix(topPrefix)
        } else {
            entry.name
        }

        // Secure path segments (prevents Zip Slip)
        val safeSegments = safeEntrySegments(relativeName)
        if (safeSegments.isEmpty()) return null

        if (safeSegments.size > securityConfig.maxPathDepth) {
            throw IllegalStateException(
                "ZIP entry path depth (${safeSegments.size}) exceeds limit of ${securityConfig.maxPathDepth}: ${entry.name}"
            )
        }

        val destinationPath = safeSegments.fold(normalizedStaging) { acc, seg -> acc / seg }.normalize()
        require(isDescendantPath(destinationPath, normalizedStaging)) {
            "Zip entry escapes target directory: ${entry.name}"
        }

        return destinationPath
    }

    private suspend fun extractEntryFile(
        zipFile: ZipFile,
        entry: ZipEntry,
        destinationPath: Path,
        currentTotalExtractedBytes: Long
    ): Long {
        val destParent = destinationPath.parent
        if (destParent != null && !fileSystem.exists(destParent)) {
            fileSystem.createDirectories(destParent)
        }

        fileSystem.deleteIfExists(destinationPath)

        var entryBytes = 0L
        var bytesWritten = 0L

        val rawSource = zipFile.getInputStream(entry).asSource()
        try {
            fileSystem.sink(destinationPath, append = false).use { sink ->
                val buffer = Buffer()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val bytesRead = rawSource.readAtMostTo(buffer, EXTRACT_BUFFER_SIZE)
                    if (bytesRead == -1L) break

                    entryBytes += bytesRead
                    bytesWritten += bytesRead

                    if (entryBytes > securityConfig.maxSingleFileBytes) {
                        throw IllegalStateException(
                            "ZIP entry '${entry.name}' uncompressed size exceeds limit of ${securityConfig.maxSingleFileBytes} bytes"
                        )
                    }
                    if (currentTotalExtractedBytes + bytesWritten > securityConfig.maxTotalUncompressedBytes) {
                        throw IllegalStateException(
                            "Total uncompressed size exceeds limit of ${securityConfig.maxTotalUncompressedBytes} bytes"
                        )
                    }

                    sink.write(buffer, bytesRead)
                }
                sink.flush()
            }
        } finally {
            rawSource.close()
        }

        return bytesWritten
    }

    private suspend fun swapStagingToTarget(stagingPaths: StagingPaths) {
        fileSystem.deleteIfExists(stagingPaths.backupDirPath)

        if (fileSystem.exists(stagingPaths.targetDirPath)) {
            fileSystem.moveDirectoryOrReplace(stagingPaths.targetDirPath, stagingPaths.backupDirPath)
            try {
                fileSystem.moveDirectoryOrReplace(stagingPaths.stagingDirPath, stagingPaths.targetDirPath)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (!fileSystem.exists(stagingPaths.targetDirPath) && fileSystem.exists(stagingPaths.backupDirPath)) {
                    try {
                        fileSystem.moveDirectoryOrReplace(stagingPaths.backupDirPath, stagingPaths.targetDirPath)
                    } catch (_: Throwable) {
                        // Best-effort rollback
                    }
                }
                throw t
            }
            fileSystem.deleteIfExists(stagingPaths.backupDirPath)
        } else {
            fileSystem.moveDirectoryOrReplace(stagingPaths.stagingDirPath, stagingPaths.targetDirPath)
        }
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
