package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchNode
import no.synth.kmpzip.okio.asSeekableSource
import no.synth.kmpzip.okio.asSource
import no.synth.kmpzip.zip.ZipEntry
import no.synth.kmpzip.zip.ZipFile
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

class BranchZipContentSource(
    zipPath: Path,
    fileSystem: FileSystem
) : BranchContentSource {

    private val zipFile: ZipFile
    private val tree: Map<Path, List<BranchNode>>
    private val entryMap: Map<Path, ZipEntry>
    private val topPrefix: String?

    init {
        val handle = fileSystem.openReadOnly(zipPath)
        zipFile = ZipFile(handle.asSeekableSource())

        val entries = zipFile.entries
        // Detect top-level prefix if present (e.g., owner-repo-sha/)
        val firstDir = entries.firstOrNull()?.name?.takeIf { it.endsWith("/") }
        topPrefix = if (firstDir != null && entries.all { it.name == firstDir || it.name.startsWith(firstDir) }) {
            firstDir
        } else {
            null
        }

        val mutableTree = mutableMapOf<Path, MutableList<BranchNode>>()
        val mutableEntryMap = mutableMapOf<Path, ZipEntry>()

        val rootPath = "/".toPath()
        mutableTree[rootPath] = mutableListOf()

        for (entry in entries) {
            val relativeRaw = if (topPrefix != null && entry.name.startsWith(topPrefix)) {
                entry.name.removePrefix(topPrefix)
            } else {
                entry.name
            }

            val cleanPathString = relativeRaw.trim('/')
            if (cleanPathString.isEmpty()) continue

            val normalizedPath = "/$cleanPathString".toPath()
            val parentPath = normalizedPath.parent ?: rootPath
            val isDirectory = entry.isDirectory || entry.name.endsWith("/")
            val name = normalizedPath.name

            val node = BranchNode(
                path = normalizedPath,
                name = name,
                isDirectory = isDirectory,
                sizeBytes = if (isDirectory) null else entry.size.takeIf { it >= 0 }
            )

            mutableTree.getOrPut(parentPath) { mutableListOf() }.add(node)
            if (isDirectory) {
                mutableTree.getOrPut(normalizedPath) { mutableListOf() }
            } else {
                mutableEntryMap[normalizedPath] = entry
            }
        }

        // Sort each directory's entries: directories first, then alphabetical
        tree = mutableTree.mapValues { (_, list) ->
            list.distinctBy { it.path }
                .sortedWith(compareByDescending<BranchNode> { it.isDirectory }.thenBy { it.name.lowercase() })
        }
        entryMap = mutableEntryMap
    }

    override suspend fun getChildren(directoryPath: Path): List<BranchNode> {
        val normalized = normalizeDirPath(directoryPath)
        return tree[normalized] ?: emptyList()
    }

    override suspend fun readFile(filePath: Path): String {
        return readFileBytes(filePath).decodeToString()
    }

    override suspend fun readFileBytes(filePath: Path): ByteArray {
        val normalized = normalizeFilePath(filePath)
        val entry = entryMap[normalized]
            ?: throw IllegalArgumentException("File not found in branch archive: $filePath")
        return zipFile.getInputStream(entry).asSource().buffer().use { it.readByteArray() }
    }

    override suspend fun exists(path: Path): Boolean {
        val normFile = normalizeFilePath(path)
        if (entryMap.containsKey(normFile)) return true
        val normDir = normalizeDirPath(path)
        return tree.containsKey(normDir)
    }

    override fun close() {
        zipFile.close()
    }

    private fun normalizeDirPath(path: Path): Path {
        val str = path.toString().trim('/')
        return if (str.isEmpty()) "/".toPath() else "/$str".toPath()
    }

    private fun normalizeFilePath(path: Path): Path {
        val str = path.toString().trim('/')
        return "/$str".toPath()
    }
}
