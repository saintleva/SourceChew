package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.coroutines.ioDispatcher
import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.result.CommonApiError
import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.Result
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.buffer
import okio.use

private class DownloadException(val error: DetailsError) : Exception()

class WebOpfsBranchArchiveStorage(
    private val opfsZipStore: OpfsZipStore,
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
            var downloadError: DetailsError? = null

            val downloadResult = withContext(dispatcher) {
                try {
                    opfsZipStore.saveZip(branchRef) { writeChunk ->
                        val result = download { buffer, bytesRead ->
                            writeChunk(buffer, bytesRead)
                        }
                        if (result is Result.Failure) {
                            downloadError = result.error
                            throw DownloadException(result.error)
                        }
                    }
                    Result.Success(Unit)
                } catch (e: DownloadException) {
                    Result.Failure(e.error)
                } catch (e: Throwable) {
                    Result.Failure(
                        downloadError ?: CommonApiError.UnknownApiError(
                            statusCode = -1,
                            message = e.message ?: "Failed to save ZIP to web storage"
                        )
                    )
                }
            }

            when (downloadResult) {
                is Result.Success -> {
                    withContext(dispatcher) {
                        tempZipPath.parent?.let { parent ->
                            if (!fileSystem.exists(parent)) {
                                fileSystem.createDirectories(parent)
                            }
                        }
                        if (fileSystem.exists(tempZipPath)) {
                            fileSystem.deleteRecursively(tempZipPath)
                        }

                        fileSystem.sink(tempZipPath).buffer().use { sink ->
                            opfsZipStore.readZip(branchRef) { buffer, bytesRead ->
                                sink.write(buffer, 0, bytesRead)
                            }
                        }
                    }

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
        withContext(dispatcher) {
            branchStorage.deleteBranch(branchRef)
            opfsZipStore.deleteZip(branchRef)
        }
    }
}
