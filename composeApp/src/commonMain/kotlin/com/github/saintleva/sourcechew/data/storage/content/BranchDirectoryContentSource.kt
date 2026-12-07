package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchNode
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

class BranchDirectoryContentSource(
    private val rootDir: Path,
    private val fileSystem: FileSystem
) : BranchContentSource {

    override suspend fun getChildren(directoryPath: Path): List<BranchNode> {
        val targetPath = resolvePath(directoryPath)
        if (!fileSystem.exists(targetPath) || !fileSystem.metadata(targetPath).isDirectory) {
            return emptyList()
        }

        return fileSystem.list(targetPath)
            .map { childPath ->
                val md = fileSystem.metadata(childPath)
                val isDir = md.isDirectory
                val relativePath = "/${childPath.relativeTo(rootDir)}".toPath()
                BranchNode(
                    path = relativePath,
                    name = childPath.name,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) null else md.size
                )
            }
            .sortedWith(compareByDescending<BranchNode> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    override suspend fun readFile(filePath: Path): String {
        return readFileBytes(filePath).decodeToString()
    }

    override suspend fun readFileBytes(filePath: Path): ByteArray {
        val targetPath = resolvePath(filePath)
        return fileSystem.source(targetPath).buffer().use { it.readByteArray() }
    }

    override suspend fun exists(path: Path): Boolean {
        val targetPath = resolvePath(path)
        return fileSystem.exists(targetPath)
    }

    override fun close() {
        // No persistent resources to close for directory source
    }

    private fun resolvePath(relativePath: Path): Path {
        val clean = relativePath.toString().trim('/')
        return if (clean.isEmpty()) rootDir else rootDir / clean
    }
}
