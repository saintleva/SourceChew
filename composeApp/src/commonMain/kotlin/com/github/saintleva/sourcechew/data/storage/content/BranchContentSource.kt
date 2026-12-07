package com.github.saintleva.sourcechew.data.storage.content

import com.github.saintleva.sourcechew.domain.models.BranchNode
import okio.Path

interface BranchContentSource : AutoCloseable {
    suspend fun getChildren(directoryPath: Path): List<BranchNode>
    suspend fun readFile(filePath: Path): String
    suspend fun readFileBytes(filePath: Path): ByteArray
    suspend fun exists(path: Path): Boolean
}
