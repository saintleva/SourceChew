package com.github.saintleva.sourcechew.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import com.github.saintleva.sourcechew.data.network.DownloadBranchApiService
import com.github.saintleva.sourcechew.data.network.KtorGithubDownloadBranchApiService
import com.github.saintleva.sourcechew.data.secure.SecureKeyValueStorage
import com.github.saintleva.sourcechew.data.storage.KSafeKeyValueStorage
import com.github.saintleva.sourcechew.data.storage.preferences.AppPreferences
import dev.karmakrafts.ssio.api.Path
import eu.anifantakis.lib.ksafe.KSafe
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

actual val platformModule = module {

    single<DataStore<AppPreferences>> {
        DataStoreFactory.create(
            storage = OkioStorage(
                fileSystem = FileSystem.SYSTEM,
                serializer = get(),
                producePath = {
                    get<Context>().filesDir.resolve(PREFS_DATA_STORE_FILE_NAME).toOkioPath()
                }
            )
        )
    }

    single<KSafe> { KSafe(context = androidContext()) }

    single<SecureKeyValueStorage> {
        KSafeKeyValueStorage(ksafe = get())
    }

    single<Path>(BranchStorageDirectoryQualifier) {
        Path(get<Context>().filesDir.resolve("repos").absolutePath)
    }

    single<DownloadBranchApiService> {
        KtorGithubDownloadBranchApiService(httpClient = get(qualifier = MainHttpClientQualifier))
    }
}
