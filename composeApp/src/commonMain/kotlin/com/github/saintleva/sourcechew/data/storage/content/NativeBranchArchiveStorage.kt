package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.coroutines.ioDispatcher
import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.Result
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.buffer
import okio.use

class NativeBranchArchiveStorage(
    private val branchFileStorage: BranchFileStorage,
    private val fileSystem: FileSystem,
    private val dispatcher: CoroutineDispatcher = ioDispatcher
) : BranchArchiveStorage {

    override suspend fun downloadAndExtract(
        branchRef: BranchRef,
        downloader: BranchDownloader,
        onExtractProgress: (filesExtracted: Int, totalFiles: Int?) -> Unit
    ): Result<String, DetailsError> = withContext(dispatcher) {
        val tempZipPath = branchFileStorage.getTempZipPath(branchRef)
        val targetDirPath = branchFileStorage.getTargetDirectoryPath(branchRef)

        try {
            tempZipPath.parent?.let { parent ->
                if (!fileSystem.exists(parent)) {
                    fileSystem.createDirectories(parent)
                }
            }
            if (fileSystem.exists(tempZipPath)) {
                fileSystem.deleteRecursively(tempZipPath)
            }

            val downloadResult = fileSystem.sink(tempZipPath).buffer().use { sink ->
                downloader.download { buffer, bytesRead ->
                    sink.write(buffer, 0, bytesRead)
                }
            }

            when (downloadResult) {
                is Result.Success -> {
                    val extractedDir = branchFileStorage.extractZipArchive(
                        zipPath = tempZipPath,
                        targetDirPath = targetDirPath,
                        onExtractProgress = onExtractProgress
                    )
                    Result.Success(extractedDir)
                }
                is Result.Failure -> downloadResult
            }
        } finally {
            withContext(NonCancellable) {
                branchFileStorage.deleteIfExists(tempZipPath)
            }
        }
    }

    override suspend fun deleteBranch(branchRef: BranchRef) {
        branchFileStorage.deleteBranch(branchRef)
    }
}
