package com.github.saintleva.sourcechew.di

import com.github.saintleva.sourcechew.data.auth.AuthRepositoryImpl
import com.github.saintleva.sourcechew.data.secure.DefaultTokenStorage
import com.github.saintleva.sourcechew.data.secure.SecureTokenStorage
import com.github.saintleva.sourcechew.data.storage.preferences.AppPreferences
import com.github.saintleva.sourcechew.data.storage.preferences.DataStoreConfigStore
import com.github.saintleva.sourcechew.domain.models.AppSettings
import com.github.saintleva.sourcechew.domain.models.FoundOwner
import com.github.saintleva.sourcechew.domain.models.FoundRepo
import com.github.saintleva.sourcechew.domain.models.OwnerSearchConditions
import com.github.saintleva.sourcechew.domain.models.RepoSearchConditions
import com.github.saintleva.sourcechew.domain.repository.AuthRepository
import com.github.saintleva.sourcechew.domain.repository.ConfigStore
import com.github.saintleva.sourcechew.domain.usecase.DownloadBranchUseCase
import com.github.saintleva.sourcechew.domain.usecase.DownloadBranchUseCaseImpl
import com.github.saintleva.sourcechew.domain.usecase.FetchBranchesUseCase
import com.github.saintleva.sourcechew.domain.usecase.FetchBranchesUseCaseImpl
import com.github.saintleva.sourcechew.domain.usecase.FetchFoundItemsUseCase
import com.github.saintleva.sourcechew.domain.usecase.FetchFoundItemsUseCaseImpl
import com.github.saintleva.sourcechew.domain.usecase.FetchMembersUseCase
import com.github.saintleva.sourcechew.domain.usecase.FetchMembersUseCaseImpl
import com.github.saintleva.sourcechew.domain.usecase.FetchUserOrgsUseCase
import com.github.saintleva.sourcechew.domain.usecase.FetchUserOrgsUseCaseImpl
import com.github.saintleva.sourcechew.domain.usecase.FetchOwnerReposUseCase
import com.github.saintleva.sourcechew.domain.usecase.FetchOwnerReposUseCaseImpl
import com.github.saintleva.sourcechew.domain.usecase.SearchInteractor
import com.github.saintleva.sourcechew.domain.usecase.SearchInteractorImpl
import com.github.saintleva.sourcechew.domain.usecase.SearchInvalidationObserver
import com.github.saintleva.sourcechew.domain.usecase.SearchInvalidationObserverImpl
import org.koin.core.qualifier.qualifier
import org.koin.dsl.module


val domainModule = module {

    single<ConfigStore<AppSettings>>(qualifier<AppSettings>()) {
        DataStoreConfigStore(
            dataStore = get(), // Provided by PlatformModule
            lens = AppPreferences.AppSettingsLens
        )
    }

    single<ConfigStore<RepoSearchConditions>>(qualifier<RepoSearchConditions>()) {
        DataStoreConfigStore(
            dataStore = get(), // Provided by PlatformModule
            lens = AppPreferences.RepoSearchLens
        )
    }

    single<ConfigStore<OwnerSearchConditions>>(qualifier<OwnerSearchConditions>()) {
        DataStoreConfigStore(
            dataStore = get(), // Provided by PlatformModule
            lens = AppPreferences.OwnerSearchLens
        )
    }

    single<SecureTokenStorage> { DefaultTokenStorage(storage = get()) }

    single<AuthRepository> {
        AuthRepositoryImpl(storage = get())
    }

    factory<FetchFoundItemsUseCase<RepoSearchConditions, FoundRepo>>(qualifier<FoundRepo>()) {
        FetchFoundItemsUseCaseImpl(
            appSettingsStore = get(qualifier<AppSettings>()),
            searchRepository = get(qualifier<FoundRepo>())
        )
    }

    factory<FetchFoundItemsUseCase<OwnerSearchConditions, FoundOwner>>(qualifier<FoundOwner>()) {
        FetchFoundItemsUseCaseImpl(
            appSettingsStore = get(qualifier<AppSettings>()),
            searchRepository = get(qualifier<FoundOwner>())
        )
    }

    factory<FetchBranchesUseCase> {
        FetchBranchesUseCaseImpl(
            appSettingsStore = get(qualifier<AppSettings>()),
            branchesRepository = get(),
            repoDetailsRepository = get()
        )
    }

    factory<FetchMembersUseCase> {
        FetchMembersUseCaseImpl(
            appSettingsStore = get(qualifier<AppSettings>()),
            membersRepository = get()
        )
    }

    factory<FetchUserOrgsUseCase> {
        FetchUserOrgsUseCaseImpl(
            appSettingsStore = get(qualifier<AppSettings>()),
            userOrgsRepository = get()
        )
    }

    factory<FetchOwnerReposUseCase> {
        FetchOwnerReposUseCaseImpl(
            appSettingsStore = get(qualifier<AppSettings>()),
            ownerReposRepository = get()
        )
    }

    single<SearchInteractor<RepoSearchConditions, FoundRepo>>(qualifier<FoundRepo>()) {
        SearchInteractorImpl(
            fetchFoundItemsUseCase = get(qualifier<FoundRepo>())
        )
    }

    single<SearchInteractor<OwnerSearchConditions, FoundOwner>>(qualifier<FoundOwner>()) {
        SearchInteractorImpl(
            fetchFoundItemsUseCase = get(qualifier<FoundOwner>())
        )
    }

    single<SearchInvalidationObserver>(createdAtStart = true) {
        SearchInvalidationObserverImpl(
            authRepository = get(),
            appSettingsStore = get(qualifier<AppSettings>()),
            searchInteractors = listOf(
                get<SearchInteractor<RepoSearchConditions, FoundRepo>>(qualifier<FoundRepo>()),
                get<SearchInteractor<OwnerSearchConditions, FoundOwner>>(qualifier<FoundOwner>())
            )
        )
    }

    factory<DownloadBranchUseCase> {
        DownloadBranchUseCaseImpl(downloadBranchRepository = get())
    }
}
