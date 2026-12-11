package com.github.saintleva.sourcechew.data.storage.content

actual fun createPlatformOpfsZipStore(): OpfsZipStore {
    return try {
        if (isWasmJsOpfsSupported()) {
            RealWasmJsOpfsZipStore()
        } else {
            InMemoryOpfsZipStore()
        }
    } catch (_: Throwable) {
        InMemoryOpfsZipStore()
    }
}
