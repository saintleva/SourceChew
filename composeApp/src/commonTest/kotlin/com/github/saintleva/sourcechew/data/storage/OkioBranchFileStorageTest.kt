package com.github.saintleva.sourcechew.data.storage

import com.github.saintleva.sourcechew.data.storage.content.OkioBranchFileStorage
import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.models.RepoRef
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

class OkioBranchFileStorageTest : FunSpec({

    val dummyRepoRef = RepoRef("octocat", "Hello-World")
    val branchRef = BranchRef(dummyRepoRef, "feature/test#1")
    val fileSystem = FileSystem.SYSTEM
    val tempBaseDir = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "sourcechew_test_${kotlin.random.Random.nextInt(100000)}"

    val storage = OkioBranchFileStorage(
        baseDir = tempBaseDir,
        fileSystem = fileSystem,
    )

    afterSpec {
        if (fileSystem.exists(tempBaseDir)) {
            fileSystem.deleteRecursively(tempBaseDir)
        }
    }

    test("getTempZipPath sanitizes branch name correctly") {
        val zipPath = storage.getTempZipPath(branchRef)
        zipPath.toString().shouldMatch(".*feature_test_1-[a-f0-9]{8}\\.zip\\.tmp$".toRegex())
    }

    test("getTargetDirectoryPath sanitizes branch name correctly") {
        val targetDir = storage.getTargetDirectoryPath(branchRef)
        targetDir.toString().shouldMatch(".*feature_test_1-[a-f0-9]{8}$".toRegex())
    }

    test("deleteIfExists deletes file and directory") {
        val testFile = tempBaseDir / "test_delete.txt"
        fileSystem.createDirectories(tempBaseDir)
        fileSystem.sink(testFile).buffer().use { sink ->
            sink.writeUtf8("hello")
        }

        fileSystem.exists(testFile) shouldBe true

        storage.deleteIfExists(testFile)
        fileSystem.exists(testFile) shouldBe false
    }

    test("extractZipArchive preserves target directory when cancelled or error occurs") {
        val dummyZipPath = tempBaseDir / "dummy.zip"
        val targetDir = tempBaseDir / "target_dir"

        fileSystem.createDirectories(targetDir)
        val sampleFile = targetDir / "sample.txt"
        fileSystem.sink(sampleFile).buffer().use { sink ->
            sink.writeUtf8("dirty data")
        }

        var caughtException = false
        val job = launch {
            try {
                storage.extractZipArchive(
                    zipPath = dummyZipPath,
                    targetDirPath = targetDir,
                    onExtractProgress = { _, _ ->
                        cancel(CancellationException("Simulated cancellation"))
                    },
                )
            } catch (_: Throwable) {
                caughtException = true
            }
        }
        job.join()

        caughtException shouldBe true
        // Verify pre-existing target directory was preserved on error/cancellation
        fileSystem.exists(sampleFile) shouldBe true
    }

    test("isBranchExtracted returns true only when target directory exists") {
        storage.isBranchExtracted(branchRef) shouldBe false

        val targetDir = storage.getTargetDirectoryPath(branchRef)
        fileSystem.createDirectories(targetDir)

        storage.isBranchExtracted(branchRef) shouldBe true
    }

    test("deleteBranch cleans up all local data associated with branchRef") {
        val targetDir = storage.getTargetDirectoryPath(branchRef)
        val tempZip = storage.getTempZipPath(branchRef)

        fileSystem.createDirectories(targetDir)
        val zipParent = tempZip.parent
        if (zipParent != null) {
            fileSystem.createDirectories(zipParent)
        }
        fileSystem.sink(tempZip).buffer().use { it.writeUtf8("zip data") }

        fileSystem.exists(targetDir) shouldBe true
        fileSystem.exists(tempZip) shouldBe true

        storage.deleteBranch(branchRef)

        fileSystem.exists(targetDir) shouldBe false
        fileSystem.exists(tempZip) shouldBe false
        storage.isBranchExtracted(branchRef) shouldBe false
    }
})
