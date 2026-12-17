package com.github.saintleva.sourcechew.data.storage

import com.github.saintleva.sourcechew.data.storage.content.BranchExtractor
import com.github.saintleva.sourcechew.data.storage.content.HenrikBranchExtractor
import com.github.saintleva.sourcechew.data.storage.content.ZipSecurityConfig
import dev.karmakrafts.ssio.api.Path
import dev.karmakrafts.ssio.api.buffered
import dev.karmakrafts.ssio.api.div
import dev.karmakrafts.ssio.api.use
import dev.karmakrafts.ssio.api.writeString
import dev.karmakrafts.ssio.vfs.AsyncVirtualFileSystem
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import no.synth.kmpzip.io.ByteArrayOutputStream
import no.synth.kmpzip.zip.ZipEntry
import no.synth.kmpzip.zip.ZipOutputStream

class BranchExtractorTest : FunSpec({

    val fileSystem = AsyncVirtualFileSystem()
    val tempBaseDir = Path("/test_extractor")
    val extractor: BranchExtractor = HenrikBranchExtractor(fileSystem = fileSystem)

    fun createSampleZip(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        val zos = ZipOutputStream(baos)
        for ((name, content) in entries) {
            val entry = ZipEntry(name)
            zos.putNextEntry(entry)
            if (!name.endsWith("/")) {
                zos.write(content.encodeToByteArray())
            }
            zos.closeEntry()
        }
        zos.close()
        return baos.toByteArray()
    }

    test("extracts zip archive and strips top-level directory prefix") {
        val zipData = createSampleZip(
            mapOf(
                "octocat-Hello-World-sha1234/" to "",
                "octocat-Hello-World-sha1234/README.md" to "# Hello World",
                "octocat-Hello-World-sha1234/src/Main.kt" to "fun main() {}"
            )
        )

        val zipPath = tempBaseDir / "sample.zip"
        val targetDir = tempBaseDir / "target"

        fileSystem.createDirectories(tempBaseDir)
        fileSystem.sink(zipPath, append = false).buffered().use { sink ->
            sink.writeByteArray(zipData)
            sink.flush()
        }

        var progressReported = false
        val extractedPath = extractor.extract(
            zipPath = zipPath,
            targetDirPath = targetDir,
            onExtractProgress = { _, _ ->
                progressReported = true
            }
        )

        extractedPath shouldBe targetDir.toString()
        progressReported shouldBe true

        val readmePath = targetDir / "README.md"
        val mainPath = targetDir / "src" / "Main.kt"

        fileSystem.exists(readmePath) shouldBe true
        fileSystem.exists(mainPath) shouldBe true

        val readmeContent = fileSystem.source(readmePath).buffered().use { it.readByteArray().decodeToString() }
        readmeContent shouldBe "# Hello World"
    }

    test("preserves existing target directory on extraction error or cancellation") {
        val dummyZipPath = tempBaseDir / "corrupted.zip"
        val targetDir = tempBaseDir / "target_preserve"

        fileSystem.createDirectories(targetDir)
        val sampleFile = targetDir / "existing.txt"
        fileSystem.sink(sampleFile, append = false).buffered().use { sink ->
            sink.writeString("important existing data")
            sink.flush()
        }

        val validZipData = createSampleZip(
            mapOf(
                "repo-sha/" to "",
                "repo-sha/file1.txt" to "data1"
            )
        )

        fileSystem.sink(dummyZipPath, append = false).buffered().use { sink ->
            sink.writeByteArray(validZipData)
            sink.flush()
        }

        var caughtException = false
        val job = launch {
            try {
                extractor.extract(
                    zipPath = dummyZipPath,
                    targetDirPath = targetDir,
                    onExtractProgress = { _, _ ->
                        cancel(CancellationException("Simulated cancellation"))
                    }
                )
            } catch (_: Throwable) {
                caughtException = true
            }
        }
        job.join()

        caughtException shouldBe true
        fileSystem.exists(sampleFile) shouldBe true
        val existingContent = fileSystem.source(sampleFile).buffered().use { it.readByteArray().decodeToString() }
        existingContent shouldBe "important existing data"
    }

    test("rejects archive when zip file size exceeds maxZipSizeBytes") {
        val zipData = createSampleZip(
            mapOf("repo-sha/file.txt" to "data")
        )
        val zipPath = tempBaseDir / "large_archive.zip"
        val targetDir = tempBaseDir / "target_large_archive"

        fileSystem.sink(zipPath, append = false).buffered().use {
            it.writeByteArray(zipData)
            it.flush()
        }

        val customExtractor = HenrikBranchExtractor(
            fileSystem = fileSystem,
            securityConfig = ZipSecurityConfig(maxZipSizeBytes = 10L)
        )

        val result = runCatching {
            customExtractor.extract(zipPath, targetDir)
        }
        result.isFailure shouldBe true
        result.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
    }

    test("rejects archive when total entries count exceeds maxTotalEntries") {
        val zipData = createSampleZip(
            mapOf(
                "repo-sha/file1.txt" to "1",
                "repo-sha/file2.txt" to "2",
                "repo-sha/file3.txt" to "3"
            )
        )
        val zipPath = tempBaseDir / "many_entries.zip"
        val targetDir = tempBaseDir / "target_many_entries"

        fileSystem.sink(zipPath, append = false).buffered().use {
            it.writeByteArray(zipData)
            it.flush()
        }

        val customExtractor = HenrikBranchExtractor(
            fileSystem = fileSystem,
            securityConfig = ZipSecurityConfig(maxTotalEntries = 2)
        )

        val result = runCatching {
            customExtractor.extract(zipPath, targetDir)
        }
        result.isFailure shouldBe true
        result.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
    }

    test("rejects archive when path depth exceeds maxPathDepth") {
        val zipData = createSampleZip(
            mapOf("repo-sha/a/b/c/d/e.txt" to "nested")
        )
        val zipPath = tempBaseDir / "deep_path.zip"
        val targetDir = tempBaseDir / "target_deep_path"

        fileSystem.sink(zipPath, append = false).buffered().use {
            it.writeByteArray(zipData)
            it.flush()
        }

        val customExtractor = HenrikBranchExtractor(
            fileSystem = fileSystem,
            securityConfig = ZipSecurityConfig(maxPathDepth = 3)
        )

        val result = runCatching {
            customExtractor.extract(zipPath, targetDir)
        }
        result.isFailure shouldBe true
        result.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
    }

    test("rejects archive when single file uncompressed size exceeds maxSingleFileBytes") {
        val largeContent = "A".repeat(200)
        val zipData = createSampleZip(
            mapOf("repo-sha/bomb.txt" to largeContent)
        )
        val zipPath = tempBaseDir / "single_file_bomb.zip"
        val targetDir = tempBaseDir / "target_single_file_bomb"

        fileSystem.sink(zipPath, append = false).buffered().use {
            it.writeByteArray(zipData)
            it.flush()
        }

        val customExtractor = HenrikBranchExtractor(
            fileSystem = fileSystem,
            securityConfig = ZipSecurityConfig(maxSingleFileBytes = 50L)
        )

        val result = runCatching {
            customExtractor.extract(zipPath, targetDir)
        }
        result.isFailure shouldBe true
        result.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
    }

    test("rejects archive when total uncompressed size exceeds maxTotalUncompressedBytes") {
        val content = "B".repeat(60)
        val zipData = createSampleZip(
            mapOf(
                "repo-sha/part1.txt" to content,
                "repo-sha/part2.txt" to content
            )
        )
        val zipPath = tempBaseDir / "total_bomb.zip"
        val targetDir = tempBaseDir / "target_total_bomb"

        fileSystem.sink(zipPath, append = false).buffered().use {
            it.writeByteArray(zipData)
            it.flush()
        }

        val customExtractor = HenrikBranchExtractor(
            fileSystem = fileSystem,
            securityConfig = ZipSecurityConfig(
                maxSingleFileBytes = 100L,
                maxTotalUncompressedBytes = 100L
            )
        )

        val result = runCatching {
            customExtractor.extract(zipPath, targetDir)
        }
        result.isFailure shouldBe true
        result.exceptionOrNull().shouldBeInstanceOf<IllegalStateException>()
    }
})
