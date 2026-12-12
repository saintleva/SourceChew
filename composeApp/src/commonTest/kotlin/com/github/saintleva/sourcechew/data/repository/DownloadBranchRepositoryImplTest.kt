package com.github.saintleva.sourcechew.data.repository

import com.github.saintleva.sourcechew.data.network.DownloadBranchApiService
import com.github.saintleva.sourcechew.data.storage.content.BranchArchiveStorage
import com.github.saintleva.sourcechew.data.storage.content.BranchDownloader
import com.github.saintleva.sourcechew.data.storage.content.ChunkConsumer
import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.models.DownloadBranchProgress
import com.github.saintleva.sourcechew.domain.models.DownloadBranchStatus
import com.github.saintleva.sourcechew.domain.models.RepoRef
import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.Result
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class DownloadBranchRepositoryImplTest : FunSpec({

    val dummyRepoRef = RepoRef("octocat", "Hello-World")
    val branchRef = BranchRef(dummyRepoRef, "main")

    test("downloadBranch delegates to apiService and archiveStorage correctly on success") {
        val fakeApiService = object : DownloadBranchApiService {
            override suspend fun downloadBranchZip(
                branchRef: BranchRef,
                onChunk: ChunkConsumer,
                onProgress: (bytesDownloaded: Long, totalBytes: Long?) -> Unit
            ): Result<Unit, DetailsError> {
                onProgress(512L, 1024L)
                val chunk = "chunk-1".encodeToByteArray()
                onChunk.accept(chunk, chunk.size)
                onProgress(1024L, 1024L)
                return Result.Success(Unit)
            }
        }

        val fakeArchiveStorage = object : BranchArchiveStorage {
            override suspend fun downloadAndExtract(
                branchRef: BranchRef,
                downloader: BranchDownloader,
                onExtractProgress: (filesExtracted: Int, totalFiles: Int?) -> Unit
            ): Result<String, DetailsError> {
                val dlResult = downloader.download { _, _ -> }
                if (dlResult is Result.Failure) return dlResult
                onExtractProgress(1, 2)
                onExtractProgress(2, 2)
                return Result.Success("/extracted/path/main")
            }

            override suspend fun deleteBranch(branchRef: BranchRef) {}
        }

        val repository = DownloadBranchRepositoryImpl(
            apiService = fakeApiService,
            archiveStorage = fakeArchiveStorage
        )

        val statuses = mutableListOf<DownloadBranchProgress>()
        val result = repository.downloadBranch(branchRef) { status ->
            statuses.add(status)
        }

        result.shouldBeInstanceOf<Result.Success<String>>()
        (result as Result.Success).value shouldBe "/extracted/path/main"
        statuses.any { it is DownloadBranchStatus.Downloading && it.bytesDownloaded == 512L } shouldBe true
        statuses.any { it is DownloadBranchStatus.Extracting && it.filesExtracted == 2 } shouldBe true
    }

    test("downloadBranch returns Failure when apiService fails") {
        val fakeApiService = object : DownloadBranchApiService {
            override suspend fun downloadBranchZip(
                branchRef: BranchRef,
                onChunk: ChunkConsumer,
                onProgress: (bytesDownloaded: Long, totalBytes: Long?) -> Unit
            ): Result<Unit, DetailsError> {
                return Result.Failure(DetailsError.ResourceNotFound)
            }
        }

        val fakeArchiveStorage = object : BranchArchiveStorage {
            override suspend fun downloadAndExtract(
                branchRef: BranchRef,
                downloader: BranchDownloader,
                onExtractProgress: (filesExtracted: Int, totalFiles: Int?) -> Unit
            ): Result<String, DetailsError> {
                val dlResult = downloader.download { _, _ -> }
                if (dlResult is Result.Failure) return dlResult
                return Result.Success("/extracted/path/main")
            }

            override suspend fun deleteBranch(branchRef: BranchRef) {}
        }

        val repository = DownloadBranchRepositoryImpl(
            apiService = fakeApiService,
            archiveStorage = fakeArchiveStorage
        )

        val result = repository.downloadBranch(branchRef) {}
        result.shouldBeInstanceOf<Result.Failure<DetailsError>>()
        (result as Result.Failure).error shouldBe DetailsError.ResourceNotFound
    }
})
