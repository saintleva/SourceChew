package com.github.saintleva.sourcechew.ui.screens.found

import androidx.lifecycle.viewModelScope
import com.github.saintleva.sourcechew.domain.models.AppSettings
import com.github.saintleva.sourcechew.domain.models.FoundRepo
import com.github.saintleva.sourcechew.domain.models.RepoSearchConditions
import com.github.saintleva.sourcechew.domain.repository.ConfigStore
import com.github.saintleva.sourcechew.domain.usecase.SearchInteractor
import com.github.saintleva.sourcechew.ui.utils.WhileUiSubscribed
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class FoundRepoViewModel(
    searchInteractor: SearchInteractor<RepoSearchConditions, FoundRepo>,
    appSettingsStore: ConfigStore<AppSettings>
) : BaseFoundViewModel<RepoSearchConditions, FoundRepo>(searchInteractor) {

    val maxDescriptionLength: StateFlow<Int> = appSettingsStore.config
        .map { it.maxFoundRepoDescriptionLength }
        .stateIn(
            scope = viewModelScope,
            started = WhileUiSubscribed,
            initialValue = AppSettings.default.maxFoundRepoDescriptionLength
        )
}
