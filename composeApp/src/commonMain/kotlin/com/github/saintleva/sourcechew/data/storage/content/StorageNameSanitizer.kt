package com.github.saintleva.sourcechew.data.storage.content

import okio.ByteString.Companion.encodeUtf8

private val WINDOWS_RESERVED_NAMES = setOf(
    "CON", "PRN", "AUX", "NUL",
    "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
    "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
)

private const val MAX_BASE_NAME_LENGTH = 50

/**
 * Sanitizes an arbitrary name (such as owner, repository name, or branch name) into a safe,
 * deterministic, and collision-resistant filesystem name.
 *
 * It combines a human-readable sanitized prefix with a short 8-character SHA-256 hash
 * of the original input string to guarantee uniqueness across different inputs.
 */
fun sanitizeStorageName(name: String): String {
    val hash = name.encodeUtf8().sha256().hex().take(8)

    val sanitizedRaw = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    val truncated = if (sanitizedRaw.length > MAX_BASE_NAME_LENGTH) {
        sanitizedRaw.take(MAX_BASE_NAME_LENGTH)
    } else {
        sanitizedRaw
    }

    val trimmed = truncated.trimEnd('.', ' ')

    val baseName = if (
        trimmed.isEmpty() ||
        trimmed == "." ||
        trimmed == ".." ||
        WINDOWS_RESERVED_NAMES.contains(trimmed.uppercase())
    ) {
        "_"
    } else {
        trimmed
    }

    return "$baseName-$hash"
}
