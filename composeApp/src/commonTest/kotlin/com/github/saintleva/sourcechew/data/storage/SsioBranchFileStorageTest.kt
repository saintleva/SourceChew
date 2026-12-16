package com.github.saintleva.sourcechew.data.storage

import com.github.saintleva.sourcechew.data.storage.content.SsioBranchFileStorage
import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.models.RepoRef
import dev.karmakrafts.ssio.api.Path
import dev.karmakrafts.ssio.api.buffered
import dev.karmakrafts.ssio.api.div
import dev.karmakrafts.ssio.api.use
import dev.karmakrafts.ssio.api.writeString
import dev.karmakrafts.ssio.vfs.AsyncVirtualFileSystem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldMatch

class SsioBranchFileStorageTest : FunSpec({

    val dummyRepoRef = RepoRef("octocat", "Hello-World")
    val branchRef = BranchRef(dummyRepoRef, "feature/test#1")
    val fileSystem = AsyncVirtualFileSystem()
    val tempBaseDir = Path("/repos")

    val storage = SsioBranchFileStorage(
        baseDir = tempBaseDir,
        fileSystem = fileSystem,
    )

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
        fileSystem.sink(testFile, append = false).buffered().use { sink ->
            sink.writeString("hello")
            sink.flush()
        }

        fileSystem.exists(testFile) shouldBe true

        storage.deleteIfExists(testFile)
        fileSystem.exists(testFile) shouldBe false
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
        fileSystem.sink(tempZip, append = false).buffered().use { sink ->
            sink.writeString("zip data")
            sink.flush()
        }

        fileSystem.exists(targetDir) shouldBe true
        fileSystem.exists(tempZip) shouldBe true

        storage.deleteBranch(branchRef)

        fileSystem.exists(targetDir) shouldBe false
        fileSystem.exists(tempZip) shouldBe false
        storage.isBranchExtracted(branchRef) shouldBe false
    }
})
