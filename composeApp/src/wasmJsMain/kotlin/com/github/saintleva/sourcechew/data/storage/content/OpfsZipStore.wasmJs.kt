package com.github.saintleva.sourcechew.data.storage.content

actual fun createPlatformOpfsZipStore(): OpfsZipStore {
    return InMemoryOpfsZipStore()
}
