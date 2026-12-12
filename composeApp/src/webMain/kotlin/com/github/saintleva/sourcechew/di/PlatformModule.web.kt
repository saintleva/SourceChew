package com.github.saintleva.sourcechew.di

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.WebLocalStorage
import com.github.saintleva.sourcechew.data.storage.AppPreferences
import com.github.saintleva.sourcechew.data.storage.content.BranchArchiveStorage
import com.github.saintleva.sourcechew.data.storage.content.OpfsZipStore
import com.github.saintleva.sourcechew.data.storage.content.WebOpfsBranchArchiveStorage
import com.github.saintleva.sourcechew.data.storage.content.createPlatformOpfsZipStore
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import org.koin.core.qualifier.qualifier
import org.koin.dsl.module


val webCommonModule = module {

    single<DataStore<AppPreferences>> {
        DataStoreFactory.create(
            // Use WebLocalStorage which writes directly to the browser's window.localStorage
            storage = WebLocalStorage(
                // Koin resolves OkioSerializer<AppPreferences> provided in DomainModule
                serializer = get(),
                name = PREFS_DATA_STORE_FILE_NAME
            )
        )
    }

    single<FileSystem> {
        FakeFileSystem().apply {
            createDirectories("/repos".toPath())
        }
    }

    single<okio.Path>(qualifier("BranchStorageDirectory")) {
        "/repos".toPath()
    }

    single<OpfsZipStore> {
        createPlatformOpfsZipStore()
    }

    single<BranchArchiveStorage> {
        WebOpfsBranchArchiveStorage(
            opfsZipStore = get(),
            branchFileStorage = get(),
            fileSystem = get()
        )
    }
}
