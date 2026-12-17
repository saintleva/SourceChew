package com.github.saintleva.sourcechew.data.storage.content

import dev.karmakrafts.ssio.api.Path

interface BranchExtractor {
    /**
     * Atomically extracts [zipPath] into [targetDirPath], stripping any single top-level directory
     * prefix (such as GitHub's `owner-repo-sha/`).
     *
     * Extraction happens into a staging directory first, with Zip Slip validation on every entry.
     * Only after all entries are extracted and the archive is closed does directory swap
     * replace [targetDirPath]. If an error or cancellation occurs, [targetDirPath] remains intact
     * and temporary staging/backup directories are cleaned up.
     */
    suspend fun extract(
        zipPath: Path,
        targetDirPath: Path,
        onExtractProgress: ((filesExtracted: Int, totalFiles: Int?) -> Unit)? = null
    ): String
}