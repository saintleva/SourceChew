package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchRef
import okio.FileSystem
import okio.Path

interface BranchStorage {
    /**
     * Returns a temporary ZIP file path for downloading a branch archive.
     */
    fun getTempZipPath(branchRef: BranchRef): Path

    /**
     * Returns the permanent ZIP file path for a stored branch archive.
     */
    fun getBranchZipPath(branchRef: BranchRef): Path

    /**
     * Returns the target directory path where extracted branch source files are stored.
     */
    fun getTargetDirectoryPath(branchRef: BranchRef): Path

    /**
     * Extracts the specified ZIP archive into the target directory, stripping top-level archive prefix.
     * Cleans up existing files in target directory prior to extraction.
     * Invokes [onExtractProgress] periodically with the number of processed files and total entries.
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
     * Safely deletes all local data associated with [branchRef] (archive and extracted directory).
     */
    suspend fun deleteBranch(branchRef: BranchRef)
}

class OkioBranchStorage(
    private val baseDir: Path,
    private val fileSystem: FileSystem,
    private val extractor: BranchExtractor = BranchExtractor(fileSystem)
) : BranchStorage {

    override fun getTempZipPath(branchRef: BranchRef): Path {
        val sanitizedBranch = sanitizeName(branchRef.branch)
        return baseDir / branchRef.repoRef.owner / branchRef.repoRef.name / "$sanitizedBranch.zip.tmp"
    }

    override fun getBranchZipPath(branchRef: BranchRef): Path {
        val sanitizedBranch = sanitizeName(branchRef.branch)
        return baseDir / branchRef.repoRef.owner / branchRef.repoRef.name / "$sanitizedBranch.zip"
    }

    override fun getTargetDirectoryPath(branchRef: BranchRef): Path {
        val sanitizedBranch = sanitizeName(branchRef.branch)
        return baseDir / branchRef.repoRef.owner / branchRef.repoRef.name / sanitizedBranch
    }

    override suspend fun deleteIfExists(path: Path) {
        if (fileSystem.exists(path)) {
            fileSystem.deleteRecursively(path)
        }
    }

    override suspend fun deleteBranch(branchRef: BranchRef) {
        deleteIfExists(getTempZipPath(branchRef))
        deleteIfExists(getBranchZipPath(branchRef))
        deleteIfExists(getTargetDirectoryPath(branchRef))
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

    private fun sanitizeName(name: String): String {
        return name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }
}
