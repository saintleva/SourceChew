package com.github.saintleva.sourcechew.di

import com.github.saintleva.sourcechew.domain.models.AppSettings
import com.github.saintleva.sourcechew.domain.models.FoundOwner
import com.github.saintleva.sourcechew.domain.models.FoundRepo
import com.github.saintleva.sourcechew.domain.models.OwnerSearchConditions
import com.github.saintleva.sourcechew.domain.models.RepoRef
import com.github.saintleva.sourcechew.domain.models.RepoSearchConditions
import com.github.saintleva.sourcechew.ui.screens.auth.AuthViewModel
import com.github.saintleva.sourcechew.ui.screens.branches.BranchesViewModel
import com.github.saintleva.sourcechew.ui.screens.details.owner.OwnerDetailsViewModel
import com.github.saintleva.sourcechew.ui.screens.ownerrepos.OwnerReposViewModel
import com.github.saintleva.sourcechew.ui.screens.details.repo.RepoDetailsViewModel
import com.github.saintleva.sourcechew.ui.screens.found.FoundOwnerViewModel
import com.github.saintleva.sourcechew.ui.screens.found.FoundRepoViewModel
import com.github.saintleva.sourcechew.ui.screens.members.MembersViewModel
import com.github.saintleva.sourcechew.ui.screens.userorgs.UserOrgsViewModel
import com.github.saintleva.sourcechew.ui.screens.search.OwnerSearchViewModel
import com.github.saintleva.sourcechew.ui.screens.search.RepoSearchViewModel
import com.github.saintleva.sourcechew.ui.screens.settings.SettingsViewModel
import com.mobilebytelabs.kmptoolkit.clipboard.ClipboardManager
import com.mobilebytelabs.kmptoolkit.clipboard.ClipboardManagerConfig
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.qualifier
import org.koin.dsl.module


val appModule = module {

    single<ClipboardManager> {
        ClipboardManager(ClipboardManagerConfig(async = true) )
    }

    viewModel<AuthViewModel> {
        AuthViewModel(
            repository = get(),
            clipboardManager = get()
        )
    }

    viewModel<SettingsViewModel> {
        SettingsViewModel(appSettingsStore = get(qualifier<AppSettings>()))
    }

    viewModel<RepoSearchViewModel> {
        RepoSearchViewModel(
            conditionsStore = get(qualifier<RepoSearchConditions>()),
            appSettingsStore = get(qualifier<AppSettings>()),
            searchInteractor = get(qualifier<FoundRepo>()),
        )
    }

    viewModel<OwnerSearchViewModel> {
        OwnerSearchViewModel(
            conditionsStore = get(qualifier<OwnerSearchConditions>()),
            appSettingsStore = get(qualifier<AppSettings>()),
            searchInteractor = get(qualifier<FoundOwner>()),
        )
    }

    viewModel<FoundRepoViewModel>(qualifier<FoundRepo>()) {
        FoundRepoViewModel(
            searchInteractor = get(qualifier<FoundRepo>()),
            appSettingsStore = get(qualifier<AppSettings>())
        )
    }

    viewModel<FoundOwnerViewModel>(qualifier<FoundOwner>()) {
        FoundOwnerViewModel(
            searchInteractor = get(qualifier<FoundOwner>())
        )
    }

    viewModel<RepoDetailsViewModel> { (repoRef: RepoRef) ->
        RepoDetailsViewModel(
            repoRef = repoRef,
            repository = get(),
            appSettingsStore = get(qualifier<AppSettings>())
        )
    }

    viewModel<OwnerDetailsViewModel> { (login: String) ->
        OwnerDetailsViewModel(
            login = login,
            repository = get()
        )
    }

    viewModel<BranchesViewModel> { (repoRef: RepoRef) ->
        BranchesViewModel(
            repoRef = repoRef,
            fetchBranchesUseCase = get()
        )
    }

    viewModel<MembersViewModel> { (org: String) ->
        MembersViewModel(
            org = org,
            fetchMembersUseCase = get()
        )
    }

    viewModel<UserOrgsViewModel> { (username: String) ->
        UserOrgsViewModel(
            username = username,
            fetchUserOrgsUseCase = get()
        )
    }

    viewModel<OwnerReposViewModel> { (owner: String) ->
        OwnerReposViewModel(
            owner = owner,
            fetchOwnerReposUseCase = get(),
            appSettingsStore = get(qualifier<AppSettings>())
        )
    }

    viewModel<com.github.saintleva.sourcechew.ui.screens.download.DownloadBranchViewModel> {
        com.github.saintleva.sourcechew.ui.screens.download.DownloadBranchViewModel(
            downloadBranchUseCase = get()
        )
    }
}
