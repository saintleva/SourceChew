package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.coroutines.ioDispatcher
import com.github.saintleva.sourcechew.domain.models.BranchRef
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

interface BranchStorage {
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

class OkioBranchStorage(
    private val baseDir: Path,
    private val fileSystem: FileSystem,
    private val extractor: BranchExtractor = BranchExtractor(fileSystem),
    private val dispatcher: CoroutineDispatcher = ioDispatcher
) : BranchStorage {

    override fun getTempZipPath(branchRef: BranchRef): Path {
        val sanitizedBranch = sanitizeName(branchRef.branch)
        return branchBaseDir(branchRef) / "$sanitizedBranch.zip.tmp"
    }

    override fun getTargetDirectoryPath(branchRef: BranchRef): Path {
        val sanitizedBranch = sanitizeName(branchRef.branch)
        return branchBaseDir(branchRef) / sanitizedBranch
    }

    override suspend fun isBranchExtracted(branchRef: BranchRef): Boolean = withContext(dispatcher) {
        fileSystem.metadataOrNull(getTargetDirectoryPath(branchRef))?.isDirectory == true
    }

    override suspend fun deleteIfExists(path: Path) {
        withContext(dispatcher) {
            if (fileSystem.exists(path)) {
                fileSystem.deleteRecursively(path)
            }
        }
    }

    override suspend fun deleteBranch(branchRef: BranchRef) {
        withContext(dispatcher) {
            val targetDir = getTargetDirectoryPath(branchRef)
            val parent = targetDir.parent
            val stagingDir = parent?.let { it / "${targetDir.name}.staging.tmp" }
                ?: "${targetDir.name}.staging.tmp".toPath()
            val backupDir = parent?.let { it / "${targetDir.name}.backup.tmp" }
                ?: "${targetDir.name}.backup.tmp".toPath()

            listOf(
                getTempZipPath(branchRef),
                targetDir,
                stagingDir,
                backupDir
            ).forEach { path ->
                if (fileSystem.exists(path)) {
                    fileSystem.deleteRecursively(path)
                }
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
        val owner = sanitizeName(branchRef.repoRef.owner)
        val repo = sanitizeName(branchRef.repoRef.name)
        return baseDir / owner / repo
    }

    private fun sanitizeName(name: String): String {
        val sanitized = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return if (sanitized.isEmpty() || sanitized == "." || sanitized == "..") "_" else sanitized
    }
}
