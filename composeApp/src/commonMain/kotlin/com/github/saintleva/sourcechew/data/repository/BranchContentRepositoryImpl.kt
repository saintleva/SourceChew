package com.github.saintleva.sourcechew.data.repository

import com.github.saintleva.sourcechew.data.storage.content.BranchStorage
import com.github.saintleva.sourcechew.data.storage.content.BranchContentSource
import com.github.saintleva.sourcechew.data.storage.content.BranchDirectoryContentSource
import com.github.saintleva.sourcechew.data.storage.content.BranchZipContentSource
import com.github.saintleva.sourcechew.domain.models.BranchNode
import com.github.saintleva.sourcechew.domain.models.BranchRef
import com.github.saintleva.sourcechew.domain.repository.BranchContentRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.FileSystem
import okio.Path

class BranchContentRepositoryImpl(
    private val branchStorage: BranchStorage,
    private val fileSystem: FileSystem
) : BranchContentRepository {

    private val mutex = Mutex()
    private val activeSources = mutableMapOf<BranchRef, BranchContentSource>()

    override suspend fun getChildren(branchRef: BranchRef, directoryPath: Path): List<BranchNode> {
        val source = getOrCreateSource(branchRef) ?: return emptyList()
        return source.getChildren(directoryPath)
    }

    override suspend fun readFile(branchRef: BranchRef, filePath: Path): String {
        val source = getOrCreateSource(branchRef)
            ?: throw IllegalStateException("Branch $branchRef is not downloaded")
        return source.readFile(filePath)
    }

    override suspend fun readFileBytes(branchRef: BranchRef, filePath: Path): ByteArray {
        val source = getOrCreateSource(branchRef)
            ?: throw IllegalStateException("Branch $branchRef is not downloaded")
        return source.readFileBytes(filePath)
    }

    override suspend fun exists(branchRef: BranchRef, path: Path): Boolean {
        val source = getOrCreateSource(branchRef) ?: return false
        return source.exists(path)
    }

    private suspend fun getOrCreateSource(branchRef: BranchRef): BranchContentSource? {
        return mutex.withLock {
            activeSources[branchRef]?.let { return@withLock it }

            // 1. Check if extracted directory exists
            val targetDir = branchStorage.getTargetDirectoryPath(branchRef)
            if (fileSystem.exists(targetDir)) {
                val dirSource = BranchDirectoryContentSource(targetDir, fileSystem)
                activeSources[branchRef] = dirSource
                return@withLock dirSource
            }

            // 2. Check if permanent zip exists
            val zipPath = branchStorage.getBranchZipPath(branchRef)
            if (fileSystem.exists(zipPath)) {
                val zipSource = BranchZipContentSource(zipPath, fileSystem)
                activeSources[branchRef] = zipSource
                return@withLock zipSource
            }

            // 3. Check if temp zip exists
            val tempZipPath = branchStorage.getTempZipPath(branchRef)
            if (fileSystem.exists(tempZipPath)) {
                val zipSource = BranchZipContentSource(tempZipPath, fileSystem)
                activeSources[branchRef] = zipSource
                return@withLock zipSource
            }

            null
        }
    }
}
