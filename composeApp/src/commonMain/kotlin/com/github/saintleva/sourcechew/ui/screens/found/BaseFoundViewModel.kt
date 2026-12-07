package com.github.saintleva.sourcechew.ui.screens.found

import com.github.saintleva.sourcechew.domain.models.FoundBase
import com.github.saintleva.sourcechew.domain.usecase.SearchInteractor
import com.github.saintleva.sourcechew.ui.screens.PaginatedViewModel
import com.jamal_aliev.paginator.offset.Paginator
import io.github.aakira.napier.Napier


open class BaseFoundViewModel<ItemSearchConditions, FoundItem: FoundBase>(
    private val searchInteractor: SearchInteractor<ItemSearchConditions, FoundItem>
) : PaginatedViewModel<FoundItem>() {

    init {
        Napier.d(tag = "init") {
            "BaseFoundViewModel created: ${this.hashCode()} with Interactor: ${searchInteractor.hashCode()}"
        }
    }

    override val paginator: Paginator<FoundItem>?
        get() = searchInteractor.currentPaginator

    fun onNavigationBack() {
        searchInteractor.switchToSelecting()
    }
}
