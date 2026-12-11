package com.github.saintleva.sourcechew.data.storage.content

actual fun createPlatformOpfsZipStore(): OpfsZipStore {
    return if (isJsOpfsSupported()) {
        RealJsOpfsZipStore()
    } else {
        InMemoryOpfsZipStore()
    }
}
