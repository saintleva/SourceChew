package com.github.saintleva.sourcechew.ui.screens.search

import com.github.saintleva.sourcechew.domain.models.AppSettings
import com.github.saintleva.sourcechew.domain.models.FoundOwner
import com.github.saintleva.sourcechew.domain.models.OwnerSearchConditions
import com.github.saintleva.sourcechew.domain.models.OwnerSearchScope
import com.github.saintleva.sourcechew.domain.models.OwnerSearchSort
import com.github.saintleva.sourcechew.domain.models.OwnerType
import com.github.saintleva.sourcechew.domain.models.Range
import com.github.saintleva.sourcechew.domain.repository.ConfigStore
import com.github.saintleva.sourcechew.domain.usecase.SearchInteractor
import kotlinx.coroutines.flow.update

class OwnerSearchViewModel(
    conditionsStore: ConfigStore<OwnerSearchConditions>,
    appSettingsStore: ConfigStore<AppSettings>,
    searchInteractor: SearchInteractor<OwnerSearchConditions, FoundOwner>
) : BaseSearchViewModel<OwnerSearchConditions, FoundOwner>(
    conditionsStore = conditionsStore,
    appSettingsStore = appSettingsStore,
    searchInteractor = searchInteractor,
    initialConditions = OwnerSearchConditions.default,
    usePreviousSearchLens = AppSettings.UsePreviousOwnerSearchLens
) {

    fun onSortChange(sort: OwnerSearchSort) {
        _conditions.update { it.copy(sort = sort) }
    }

    fun toggleScope(scope: OwnerSearchScope) {
        _conditions.update { current ->
            val newScopes = if (scope in current.inScope) {
                current.inScope - scope
            } else {
                current.inScope + scope
            }
            current.copy(inScope = newScopes)
        }
    }

    fun toggleType(type: OwnerType) {
        _conditions.update { current ->
            val newTypes = if (type in current.types) {
                current.types - type
            } else {
                current.types + type
            }
            current.copy(types = newTypes)
        }
    }

    fun onReposFilterChange(filter: Range<Int>?) {
        _conditions.update { it.copy(repos = filter) }
    }

    fun onFollowersFilterChange(filter: Range<Int>?) {
        _conditions.update { it.copy(followers = filter) }
    }

    fun onLocationsChange(locations: Set<String>) {
        _conditions.update { it.copy(locations = locations) }
    }
}
