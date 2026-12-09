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
    private val branchStorage: BranchStorage,
    private val fileSystem: FileSystem,
    private val dispatcher: CoroutineDispatcher = ioDispatcher
) : BranchArchiveStorage {

    override suspend fun downloadAndExtract(
        branchRef: BranchRef,
        download: suspend (
            onChunk: suspend (buffer: ByteArray, bytesRead: Int) -> Unit
        ) -> Result<Unit, DetailsError>,
        onExtractProgress: (filesExtracted: Int, totalFiles: Int?) -> Unit
    ): Result<String, DetailsError> {
        val tempZipPath = branchStorage.getTempZipPath(branchRef)
        val targetDirPath = branchStorage.getTargetDirectoryPath(branchRef)

        return try {
            val downloadResult = withContext(dispatcher) {
                tempZipPath.parent?.let { parent ->
                    if (!fileSystem.exists(parent)) {
                        fileSystem.createDirectories(parent)
                    }
                }
                if (fileSystem.exists(tempZipPath)) {
                    fileSystem.deleteRecursively(tempZipPath)
                }

                fileSystem.sink(tempZipPath).buffer().use { sink ->
                    download { buffer, bytesRead ->
                        sink.write(buffer, 0, bytesRead)
                    }
                }
            }

            when (downloadResult) {
                is Result.Success -> {
                    val extractedDir = branchStorage.extractZipArchive(
                        zipPath = tempZipPath,
                        targetDirPath = targetDirPath,
                        onExtractProgress = onExtractProgress
                    )
                    Result.Success(extractedDir)
                }
                is Result.Failure -> {
                    Result.Failure(downloadResult.error)
                }
            }
        } finally {
            withContext(NonCancellable + dispatcher) {
                branchStorage.deleteIfExists(tempZipPath)
            }
        }
    }

    override suspend fun deleteBranch(branchRef: BranchRef) {
        branchStorage.deleteBranch(branchRef)
    }
}
