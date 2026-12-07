package com.github.saintleva.sourcechew.ui.screens.search

import com.github.saintleva.sourcechew.domain.models.AppSettings
import com.github.saintleva.sourcechew.domain.models.FoundRepo
import com.github.saintleva.sourcechew.domain.models.Range
import com.github.saintleva.sourcechew.domain.models.RepoOnlyFlag
import com.github.saintleva.sourcechew.domain.models.RepoSearchConditions
import com.github.saintleva.sourcechew.domain.models.RepoSearchScope
import com.github.saintleva.sourcechew.domain.models.RepoSearchSort
import com.github.saintleva.sourcechew.domain.repository.ConfigStore
import com.github.saintleva.sourcechew.domain.usecase.SearchInteractor
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate

class RepoSearchViewModel(
    conditionsStore: ConfigStore<RepoSearchConditions>,
    appSettingsStore: ConfigStore<AppSettings>,
    searchInteractor: SearchInteractor<RepoSearchConditions, FoundRepo>
) : BaseSearchViewModel<RepoSearchConditions, FoundRepo>(
    conditionsStore = conditionsStore,
    appSettingsStore = appSettingsStore,
    searchInteractor = searchInteractor,
    initialConditions = RepoSearchConditions.default,
    usePreviousSearchLens = AppSettings.UsePreviousRepoSearchLens
) {

    fun onSortChange(sort: RepoSearchSort) {
        _conditions.update { it.copy(sort = sort) }
    }

    fun toggleScope(scope: RepoSearchScope) {
        _conditions.update { current ->
            val newScopes = if (scope in current.inScope) {
                current.inScope - scope
            } else {
                current.inScope + scope
            }
            current.copy(inScope = newScopes)
        }
    }

    fun toggleOnlyFlag(flag: RepoOnlyFlag) {
        _conditions.update { current ->
            val newFlags = if (flag in current.onlyFlags) {
                current.onlyFlags - flag
            } else {
                current.onlyFlags + flag
            }
            current.copy(onlyFlags = newFlags)
        }
    }

    fun onStarsFilterChange(filter: Range<Int>?) {
        _conditions.update { it.copy(stars = filter) }
    }

    fun onForksFilterChange(filter: Range<Int>?) {
        _conditions.update { it.copy(forks = filter) }
    }

    fun onSizeFilterChange(filter: Range<Int>?) {
        _conditions.update { it.copy(size = filter) }
    }

    fun onPushedFilterChange(filter: Range<LocalDate>?) {
        _conditions.update { it.copy(pushed = filter) }
    }

    fun onOwnersChange(owners: Set<String>) {
        _conditions.update { it.copy(owners = owners) }
    }

    fun onLanguagesChange(languages: Set<String>) {
        _conditions.update { it.copy(languages = languages) }
    }

    fun onTopicsChange(topics: Set<String>) {
        _conditions.update { it.copy(topics = topics) }
    }

    fun onLicensesChange(licenses: Set<String>) {
        _conditions.update { it.copy(licenses = licenses) }
    }
}