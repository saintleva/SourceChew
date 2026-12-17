package com.github.saintleva.sourcechew.di

import androidx.datastore.core.okio.OkioSerializer
import com.github.saintleva.sourcechew.data.network.DownloadBranchApiService
import com.github.saintleva.sourcechew.data.network.KtorBranchesApiService
import com.github.saintleva.sourcechew.data.network.KtorDownloadBranchApiService
import com.github.saintleva.sourcechew.data.network.KtorMembersApiService
import com.github.saintleva.sourcechew.data.network.KtorOwnerDetailsApiService
import com.github.saintleva.sourcechew.data.network.KtorOwnerReposApiService
import com.github.saintleva.sourcechew.data.network.KtorRepoDetailsApiService
import com.github.saintleva.sourcechew.data.network.KtorSearchInOwnersApiService
import com.github.saintleva.sourcechew.data.network.KtorSearchInReposApiService
import com.github.saintleva.sourcechew.data.network.KtorUserOrgsApiService
import com.github.saintleva.sourcechew.data.network.OwnerDetailsApiService
import com.github.saintleva.sourcechew.data.network.RepoDetailsApiService
import com.github.saintleva.sourcechew.data.network.createHttpClient
import com.github.saintleva.sourcechew.data.repository.DownloadBranchRepositoryImpl
import com.github.saintleva.sourcechew.data.repository.OwnerDetailsRepositoryImpl
import com.github.saintleva.sourcechew.data.repository.RepoDetailsRepositoryImpl
import com.github.saintleva.sourcechew.data.storage.preferences.AppPreferences
import com.github.saintleva.sourcechew.data.storage.preferences.BytesCodec
import com.github.saintleva.sourcechew.data.storage.preferences.CodecOkioSerializer
import com.github.saintleva.sourcechew.data.storage.preferences.StringFormatCodec
import com.github.saintleva.sourcechew.data.storage.content.BranchArchiveStorage
import com.github.saintleva.sourcechew.data.storage.content.BranchExtractor
import com.github.saintleva.sourcechew.data.storage.content.BranchFileStorage
import com.github.saintleva.sourcechew.data.storage.content.HenrikBranchExtractor
import com.github.saintleva.sourcechew.data.storage.content.ZipSecurityConfig
import com.github.saintleva.sourcechew.data.storage.content.SsioBranchArchiveStorage
import com.github.saintleva.sourcechew.data.storage.content.SsioBranchFileStorage
import dev.karmakrafts.ssio.AsyncSystemFileSystem
import dev.karmakrafts.ssio.api.AsyncFileSystem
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
import io.ktor.client.HttpClient
import kotlinx.serialization.StringFormat
import kotlinx.serialization.json.Json
import org.koin.core.qualifier.qualifier
import org.koin.dsl.module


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

    single<HttpClient> {
        createHttpClient(
            authRepository = get(),
            baseUrl = "api.github.com"
        )
    }

    single<SearchRepository<RepoSearchConditions, FoundRepo>>(qualifier<FoundRepo>()) {
        KtorSearchInReposApiService(httpClient = get())
    }

    single<SearchRepository<OwnerSearchConditions, FoundOwner>>(qualifier<FoundOwner>()) {
        KtorSearchInOwnersApiService(httpClient = get())
    }

    single<RepoDetailsApiService> {
        KtorRepoDetailsApiService(httpClient = get())
    }

    single<BranchesRepository> {
        KtorBranchesApiService(httpClient = get())
    }

    single<OwnerDetailsApiService> {
        KtorOwnerDetailsApiService(httpClient = get())
    }

    single<MembersRepository> {
        KtorMembersApiService(httpClient = get())
    }

    single<UserOrgsRepository> {
        KtorUserOrgsApiService(httpClient = get())
    }

    single<OwnerReposRepository> {
        KtorOwnerReposApiService(httpClient = get())
    }

    single<RepoDetailsRepository> {
        RepoDetailsRepositoryImpl(apiService = get())
    }

    single<OwnerDetailsRepository> {
        OwnerDetailsRepositoryImpl(apiService = get())
    }

    single<AsyncFileSystem> {
        AsyncSystemFileSystem
    }

    single {
        ZipSecurityConfig()
    }

    single<BranchExtractor> {
        HenrikBranchExtractor(
            fileSystem = get(),
            securityConfig = get()
        )
    }

    single<BranchFileStorage> {
        SsioBranchFileStorage(
            baseDir = get(qualifier = qualifier("BranchStorageDirectory")),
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

    single<DownloadBranchApiService> {
        KtorDownloadBranchApiService(httpClient = get())
    }

    single<DownloadBranchRepository> {
        DownloadBranchRepositoryImpl(
            apiService = get(),
            archiveStorage = get()
        )
    }
}
