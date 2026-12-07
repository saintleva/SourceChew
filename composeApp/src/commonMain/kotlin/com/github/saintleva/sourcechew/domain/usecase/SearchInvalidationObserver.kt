package com.github.saintleva.sourcechew.domain.usecase

import com.github.saintleva.sourcechew.domain.coroutines.ioDispatcher
import com.github.saintleva.sourcechew.domain.models.AppSettings
import com.github.saintleva.sourcechew.domain.repository.AuthRepository
import com.github.saintleva.sourcechew.domain.repository.ConfigStore
import io.github.aakira.napier.Napier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

interface SearchInvalidationObserver

class SearchInvalidationObserverImpl(
    authRepository: AuthRepository,
    appSettingsStore: ConfigStore<AppSettings>,
    searchInteractors: List<SearchInteractor<*, *>>,
    coroutineDispatcher: CoroutineDispatcher = ioDispatcher
) : SearchInvalidationObserver {

    private val scope = CoroutineScope(coroutineDispatcher + SupervisorJob())

    init {
        scope.launch {
            authRepository.authToken
                .drop(1)
                .collect {
                    Napier.d(tag = "search") { "Auth token changed, clearing search interactors" }
                    searchInteractors.forEach { it.clear() }
                }
        }
        scope.launch {
            appSettingsStore.config
                .map { it.paginationPageSize }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    Napier.d(tag = "search") { "Page size changed, clearing search interactors" }
                    searchInteractors.forEach { it.clear() }
                }
        }
    }
}
