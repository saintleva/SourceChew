package com.github.saintleva.sourcechew.domain.repository

import com.github.saintleva.sourcechew.domain.models.BranchNode
import com.github.saintleva.sourcechew.domain.models.BranchRef
import okio.Path
import okio.Path.Companion.toPath

interface BranchContentRepository {
    /**
     * Lists direct child nodes within [directoryPath] for the given [branchRef].
     * @param directoryPath Path relative to the branch repository root. Defaults to root "/".
     * @return List of child [BranchNode] elements, typically sorted with directories first.
     */
    suspend fun getChildren(branchRef: BranchRef, directoryPath: Path = "/".toPath()): List<BranchNode>

    /**
     * Reads the UTF-8 text content of a file located at [filePath] within [branchRef].
     */
    suspend fun readFile(branchRef: BranchRef, filePath: Path): String

    /**
     * Reads the raw byte content of a file located at [filePath] within [branchRef].
     */
    suspend fun readFileBytes(branchRef: BranchRef, filePath: Path): ByteArray

    /**
     * Checks if a file or directory exists at [path] for [branchRef].
     */
    suspend fun exists(branchRef: BranchRef, path: Path): Boolean
}
