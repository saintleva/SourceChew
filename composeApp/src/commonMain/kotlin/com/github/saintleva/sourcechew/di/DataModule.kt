package com.github.saintleva.sourcechew.di

import androidx.datastore.core.okio.OkioSerializer
import com.github.saintleva.sourcechew.data.network.DownloadBranchApiService
import com.github.saintleva.sourcechew.data.network.KtorBranchesApiService
import com.github.saintleva.sourcechew.data.network.KtorMembersApiService
import com.github.saintleva.sourcechew.data.network.KtorOwnerDetailsApiService
import com.github.saintleva.sourcechew.data.network.KtorOwnerReposApiService
import com.github.saintleva.sourcechew.data.network.KtorRepoDetailsApiService
import com.github.saintleva.sourcechew.data.network.KtorSearchInOwnersApiService
import com.github.saintleva.sourcechew.data.network.KtorSearchInReposApiService
import com.github.saintleva.sourcechew.data.network.KtorUserOrgsApiService
import com.github.saintleva.sourcechew.data.network.OwnerDetailsApiService
import com.github.saintleva.sourcechew.data.network.RepoDetailsApiService
import com.github.saintleva.sourcechew.data.network.createMainHttpClient
import com.github.saintleva.sourcechew.data.network.createProxyHttpClient
import com.github.saintleva.sourcechew.data.repository.DownloadBranchRepositoryImpl
import com.github.saintleva.sourcechew.data.repository.OwnerDetailsRepositoryImpl
import com.github.saintleva.sourcechew.data.repository.RepoDetailsRepositoryImpl
import com.github.saintleva.sourcechew.data.storage.content.BranchArchiveStorage
import com.github.saintleva.sourcechew.data.storage.content.BranchExtractor
import com.github.saintleva.sourcechew.data.storage.content.BranchFileStorage
import com.github.saintleva.sourcechew.data.storage.content.HenrikBranchExtractor
import com.github.saintleva.sourcechew.data.storage.content.SsioBranchArchiveStorage
import com.github.saintleva.sourcechew.data.storage.content.SsioBranchFileStorage
import com.github.saintleva.sourcechew.data.storage.content.ZipSecurityConfig
import com.github.saintleva.sourcechew.data.storage.preferences.AppPreferences
import com.github.saintleva.sourcechew.data.storage.preferences.BytesCodec
import com.github.saintleva.sourcechew.data.storage.preferences.CodecOkioSerializer
import com.github.saintleva.sourcechew.data.storage.preferences.StringFormatCodec
import com.github.saintleva.sourcechew.domain.models.FoundOwner
import com.github.saintleva.sourcechew.domain.models.FoundRepo
import com.github.saintleva.sourcechew.domain.models.OwnerSearchConditions
import com.github.saintleva.sourcechew.domain.models.RepoSearchConditions
import com.github.saintleva.sourcechew.domain.repository.BranchesRepository
import com.github.saintleva.sourcechew.domain.repository.DownloadBranchRepository
import com.github.saintleva.sourcechew.domain.repository.MembersRepository
import com.github.saintleva.sourcechew.domain.repository.OwnerDetailsRepository
import com.github.saintleva.sourcechew.domain.repository.OwnerReposRepository
import com.github.saintleva.sourcechew.domain.repository.RepoDetailsRepository
import com.github.saintleva.sourcechew.domain.repository.SearchRepository
import com.github.saintleva.sourcechew.domain.repository.UserOrgsRepository
import dev.karmakrafts.ssio.AsyncSystemFileSystem
import dev.karmakrafts.ssio.api.AsyncFileSystem
import io.ktor.client.HttpClient
import kotlinx.serialization.StringFormat
import kotlinx.serialization.json.Json
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.QualifierValue
import org.koin.core.qualifier.qualifier
import org.koin.dsl.module


object MainHttpClientQualifier : Qualifier {
    override val value get() = "MainHttpClientQualifier"
}

object ProxyHttpClientQualifier : Qualifier {
    override val value get() = "ProxyHttpClientQualifier"
}

object BranchStorageDirectoryQualifier : Qualifier {
    override val value get() = "BranchStorageDirectoryQualifier"
}

val dataModule = module {

    single<StringFormat>(qualifier<AppPreferences>()) {
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }

    single<BytesCodec<AppPreferences>> {
        StringFormatCodec(
            format = get(qualifier<AppPreferences>()),
            serializer = AppPreferences.serializer()
        )
    }

    single<OkioSerializer<AppPreferences>> {
        CodecOkioSerializer(
            defaultValue = AppPreferences(),
            codec = get()
        )
    }

    single<HttpClient>(MainHttpClientQualifier) {
        createMainHttpClient(
            authRepository = get(),
            baseUrl = "api.github.com"
        )
    }

    single<HttpClient>(ProxyHttpClientQualifier) {
        createProxyHttpClient(
            baseUrl = "sourcechew-proxy.liaukevichanton.workers.dev"
        )
    }

    single<SearchRepository<RepoSearchConditions, FoundRepo>>(qualifier<FoundRepo>()) {
        KtorSearchInReposApiService(httpClient = get(qualifier = MainHttpClientQualifier))
    }

    single<SearchRepository<OwnerSearchConditions, FoundOwner>>(qualifier<FoundOwner>()) {
        KtorSearchInOwnersApiService(httpClient = get(qualifier = MainHttpClientQualifier))
    }

    single<RepoDetailsApiService> {
        KtorRepoDetailsApiService(httpClient = get(qualifier = MainHttpClientQualifier))
    }

    single<BranchesRepository> {
        KtorBranchesApiService(httpClient = get(qualifier = MainHttpClientQualifier))
    }

    single<OwnerDetailsApiService> {
        KtorOwnerDetailsApiService(httpClient = get(qualifier = MainHttpClientQualifier))
    }

    single<MembersRepository> {
        KtorMembersApiService(httpClient = get(qualifier = MainHttpClientQualifier))
    }

    single<UserOrgsRepository> {
        KtorUserOrgsApiService(httpClient = get(qualifier = MainHttpClientQualifier))
    }

    single<OwnerReposRepository> {
        KtorOwnerReposApiService(httpClient = get(qualifier = MainHttpClientQualifier))
    }

    single<RepoDetailsRepository> {
        RepoDetailsRepositoryImpl(apiService = get())
    }

    single<OwnerDetailsRepository> {
        OwnerDetailsRepositoryImpl(apiService = get())
    }

    single<AsyncFileSystem> { AsyncSystemFileSystem }

    single { ZipSecurityConfig() }

    single<BranchExtractor> {
        HenrikBranchExtractor(
            fileSystem = get(),
            securityConfig = get()
        )
    }

    single<BranchFileStorage> {
        SsioBranchFileStorage(
            baseDir = get(qualifier = BranchStorageDirectoryQualifier),
            fileSystem = get(),
            extractor = get()
        )
    }

    single<BranchArchiveStorage> {
        SsioBranchArchiveStorage(
            branchFileStorage = get(),
            fileSystem = get()
        )
    }

    single<DownloadBranchRepository> {
        DownloadBranchRepositoryImpl(
            apiService = get(),
            archiveStorage = get()
        )
    }
}
