package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.coroutines.ioDispatcher
import com.github.saintleva.sourcechew.domain.models.BranchRef
import dev.karmakrafts.ssio.api.AsyncFileSystem
import dev.karmakrafts.ssio.api.Path
import dev.karmakrafts.ssio.api.div
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

interface BranchFileStorage {
    /**
     * Returns a temporary ZIP file path for downloading or staging a branch archive.
     */
    fun getTempZipPath(branchRef: BranchRef): Path

    /**
     * Returns the target directory path where extracted branch source files are stored.
     */
    fun getTargetDirectoryPath(branchRef: BranchRef): Path

    /**
     * Returns true if the extracted target directory for [branchRef] exists.
     */
    suspend fun isBranchExtracted(branchRef: BranchRef): Boolean

    /**
     * Atomically extracts [zipPath] into [targetDirPath], stripping top-level archive prefix.
     * Invokes [onExtractProgress] periodically with the number of processed entries and total entries.
     */
    suspend fun extractZipArchive(
        zipPath: Path,
        targetDirPath: Path,
        onExtractProgress: ((filesExtracted: Int, totalFiles: Int?) -> Unit)? = null
    ): String

    /**
     * Safely deletes a file or directory if it exists.
     */
    suspend fun deleteIfExists(path: Path)

    /**
     * Safely deletes all local data associated with [branchRef] (temp archives, staging, backup, extracted directory).
     */
    suspend fun deleteBranch(branchRef: BranchRef)
}

class SsioBranchFileStorage(
    private val baseDir: Path,
    private val fileSystem: AsyncFileSystem,
    private val extractor: BranchExtractor = HenrikBranchExtractor(fileSystem),
    private val dispatcher: CoroutineDispatcher = ioDispatcher
) : BranchFileStorage {

    override fun getTempZipPath(branchRef: BranchRef): Path {
        val sanitizedBranch = sanitizeStorageName(branchRef.branch)
        return branchBaseDir(branchRef) / "$sanitizedBranch.zip.tmp"
    }

    override fun getTargetDirectoryPath(branchRef: BranchRef): Path {
        val sanitizedBranch = sanitizeStorageName(branchRef.branch)
        return branchBaseDir(branchRef) / sanitizedBranch
    }

    override suspend fun isBranchExtracted(branchRef: BranchRef): Boolean = withContext(dispatcher) {
        fileSystem.isDirectory(getTargetDirectoryPath(branchRef))
    }

    override suspend fun deleteIfExists(path: Path) {
        withContext(dispatcher) {
            fileSystem.deleteIfExists(path)
        }
    }

    override suspend fun deleteBranch(branchRef: BranchRef) {
        withContext(dispatcher) {
            val targetDir = getTargetDirectoryPath(branchRef)
            val parent = targetDir.parent
            val stagingDir = parent?.let { it / "${targetDir.name}.staging.tmp" }
                ?: Path("${targetDir.name}.staging.tmp")
            val backupDir = parent?.let { it / "${targetDir.name}.backup.tmp" }
                ?: Path("${targetDir.name}.backup.tmp")

            listOf(
                getTempZipPath(branchRef),
                targetDir,
                stagingDir,
                backupDir
            ).forEach { path ->
                fileSystem.deleteIfExists(path)
            }
        }
    }

    override suspend fun extractZipArchive(
        zipPath: Path,
        targetDirPath: Path,
        onExtractProgress: ((filesExtracted: Int, totalFiles: Int?) -> Unit)?
    ): String {
        return extractor.extract(
            zipPath = zipPath,
            targetDirPath = targetDirPath,
            onExtractProgress = onExtractProgress
        )
    }

    private fun branchBaseDir(branchRef: BranchRef): Path {
        val owner = sanitizeStorageName(branchRef.repoRef.owner)
        val repo = sanitizeStorageName(branchRef.repoRef.name)
        return baseDir / owner / repo
    }
}
