package com.github.saintleva.sourcechew.domain.models

import okio.Path

data class BranchNode(
    val path: Path,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long? = null
)
