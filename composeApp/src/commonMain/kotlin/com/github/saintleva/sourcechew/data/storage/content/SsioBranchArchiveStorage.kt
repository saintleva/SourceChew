package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.coroutines.ioDispatcher
import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.Result
import dev.karmakrafts.ssio.api.AsyncFileSystem
import dev.karmakrafts.ssio.api.buffered
import dev.karmakrafts.ssio.api.use
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

class SsioBranchArchiveStorage(
    private val branchFileStorage: BranchFileStorage,
    private val fileSystem: AsyncFileSystem,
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
            val zipParent = tempZipPath.parent
            if (zipParent != null && !fileSystem.exists(zipParent)) {
                fileSystem.createDirectories(zipParent)
            }

            fileSystem.deleteIfExists(tempZipPath)

            val downloadResult = fileSystem.sink(tempZipPath, append = false).buffered().use { sink ->
                val result = downloader.download { buffer, bytesRead ->
                    sink.writeByteArray(buffer, 0, bytesRead)
                }
                sink.flush()
                result
            }

            when (downloadResult) {
                is Result.Success -> {
                    val extractedPath = branchFileStorage.extractZipArchive(
                        zipPath = tempZipPath,
                        targetDirPath = targetDirPath,
                        onExtractProgress = onExtractProgress
                    )
                    Result.Success(extractedPath)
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
