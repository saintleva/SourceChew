package com.github.saintleva.sourcechew.ui.screens.found

import com.github.saintleva.sourcechew.domain.models.FoundOwner
import com.github.saintleva.sourcechew.domain.models.OwnerSearchConditions
import com.github.saintleva.sourcechew.domain.usecase.SearchInteractor

class FoundOwnerViewModel(
    searchInteractor: SearchInteractor<OwnerSearchConditions, FoundOwner>
) : BaseFoundViewModel<OwnerSearchConditions, FoundOwner>(searchInteractor)
