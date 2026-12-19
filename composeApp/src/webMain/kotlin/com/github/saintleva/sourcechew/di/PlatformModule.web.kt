package com.github.saintleva.sourcechew.di

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.WebLocalStorage
import com.github.saintleva.sourcechew.data.network.DownloadBranchApiService
import com.github.saintleva.sourcechew.data.network.KtorProxyDownloadBranchApiService
import com.github.saintleva.sourcechew.data.storage.preferences.AppPreferences
import dev.karmakrafts.ssio.api.Path
import org.koin.dsl.module

val webCommonModule = module {

    single<DataStore<AppPreferences>> {
        DataStoreFactory.create(
            storage = WebLocalStorage(
                serializer = get(),
                name = PREFS_DATA_STORE_FILE_NAME,
            )
        )
    }

    single<Path>(BranchStorageDirectoryQualifier) {
        Path("/repos")
    }

    single<DownloadBranchApiService> {
        KtorProxyDownloadBranchApiService(httpClient = get(qualifier = ProxyHttpClientQualifier))
    }
}
