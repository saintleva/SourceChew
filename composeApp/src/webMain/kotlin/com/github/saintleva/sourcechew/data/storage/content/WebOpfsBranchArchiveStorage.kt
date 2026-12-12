package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.coroutines.ioDispatcher
import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.result.CommonApiError
import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.Result
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.buffer
import okio.use

private class DownloadException(val error: DetailsError) : Exception()

class WebOpfsBranchArchiveStorage(
    private val opfsZipStore: OpfsZipStore,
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
            var downloadError: DetailsError? = null

            val downloadResult = try {
                opfsZipStore.saveZip(branchRef) { writeChunk ->
                    val result = downloader.download(writeChunk)
                    if (result is Result.Failure) {
                        downloadError = result.error
                        throw DownloadException(result.error)
                    }
                }
                Result.Success(Unit)
            } catch (e: DownloadException) {
                Result.Failure(e.error)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.Failure(
                    downloadError ?: CommonApiError.UnknownApiError(
                        statusCode = -1,
                        message = e.message ?: "Failed to save ZIP to web storage"
                    )
                )
            }

            when (downloadResult) {
                is Result.Success -> {
                    tempZipPath.parent?.let { parent ->
                        if (!fileSystem.exists(parent)) {
                            fileSystem.createDirectories(parent)
                        }
                    }
                    if (fileSystem.exists(tempZipPath)) {
                        fileSystem.deleteRecursively(tempZipPath)
                    }

                    val readSuccess = fileSystem.sink(tempZipPath).buffer().use { sink ->
                        opfsZipStore.readZip(branchRef) { buffer, bytesRead ->
                            sink.write(buffer, 0, bytesRead)
                        }
                    }

                    if (!readSuccess) {
                        Result.Failure(
                            CommonApiError.UnknownApiError(
                                statusCode = -1,
                                message = "Archive not found in OPFS"
                            )
                        )
                    } else {
                        val extractedDir = branchFileStorage.extractZipArchive(
                            zipPath = tempZipPath,
                            targetDirPath = targetDirPath,
                            onExtractProgress = onExtractProgress
                        )
                        Result.Success(extractedDir)
                    }
                }
                is Result.Failure -> {
                    Result.Failure(downloadResult.error)
                }
            }
        } finally {
            withContext(NonCancellable) {
                branchFileStorage.deleteIfExists(tempZipPath)
            }
        }
    }

    override suspend fun deleteBranch(branchRef: BranchRef) {
        withContext(dispatcher) {
            branchFileStorage.deleteBranch(branchRef)
            opfsZipStore.deleteZip(branchRef)
        }
    }
}
