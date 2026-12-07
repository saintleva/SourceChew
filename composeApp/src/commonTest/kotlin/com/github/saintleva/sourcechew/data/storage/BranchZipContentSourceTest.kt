package com.github.saintleva.sourcechew.data.storage

import com.github.saintleva.sourcechew.data.storage.content.BranchZipContentSource
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import no.synth.kmpzip.okio.zipTo
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

class BranchZipContentSourceTest : FunSpec({

    val fileSystem = FileSystem.SYSTEM
    val testBaseDir = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "sourcechew_zip_test_${kotlin.random.Random.nextInt(100000)}"

    beforeSpec {
        fileSystem.createDirectories(testBaseDir)
    }

    afterSpec {
        if (fileSystem.exists(testBaseDir)) {
            fileSystem.deleteRecursively(testBaseDir)
        }
    }

    test("BranchZipContentSource strips GitHub topPrefix and navigates tree") {
        val stagedDir = testBaseDir / "staged"
        val topPrefixDir = stagedDir / "octocat-Hello-World-abc1234"
        val srcDir = topPrefixDir / "src"
        fileSystem.createDirectories(srcDir)

        val mainFile = srcDir / "Main.kt"
        fileSystem.sink(mainFile).buffer().use { sink ->
            sink.writeUtf8("fun main() = println(\"Hello, World!\")")
        }

        val readmeFile = topPrefixDir / "README.md"
        fileSystem.sink(readmeFile).buffer().use { sink ->
            sink.writeUtf8("# Hello World")
        }

        val zipFile = testBaseDir / "archive.zip"
        fileSystem.zipTo(zipFile, listOf(topPrefixDir))

        val contentSource = BranchZipContentSource(zipPath = zipFile, fileSystem = fileSystem)
        try {
            // Root should contain README.md and src/ (directories first)
            val rootChildren = contentSource.getChildren("/".toPath())
            rootChildren shouldHaveSize 2
            rootChildren[0].name shouldBe "src"
            rootChildren[0].isDirectory shouldBe true
            rootChildren[1].name shouldBe "README.md"
            rootChildren[1].isDirectory shouldBe false

            // Subfolder /src should contain Main.kt
            val srcChildren = contentSource.getChildren("/src".toPath())
            srcChildren shouldHaveSize 1
            srcChildren[0].name shouldBe "Main.kt"
            srcChildren[0].isDirectory shouldBe false

            // Reading files
            val mainContent = contentSource.readFile("/src/Main.kt".toPath())
            mainContent shouldBe "fun main() = println(\"Hello, World!\")"

            val readmeContent = contentSource.readFile("/README.md".toPath())
            readmeContent shouldBe "# Hello World"

            // Existence checks
            contentSource.exists("/src".toPath()) shouldBe true
            contentSource.exists("/src/Main.kt".toPath()) shouldBe true
            contentSource.exists("/nonexistent".toPath()) shouldBe false
        } finally {
            contentSource.close()
        }
    }
})
