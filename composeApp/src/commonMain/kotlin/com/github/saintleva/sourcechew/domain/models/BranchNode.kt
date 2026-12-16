package com.github.saintleva.sourcechew.domain.models

data class BranchNode(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long? = null
)
