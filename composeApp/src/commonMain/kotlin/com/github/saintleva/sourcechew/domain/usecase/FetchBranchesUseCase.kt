package com.github.saintleva.sourcechew.domain.usecase

import com.github.saintleva.sourcechew.domain.models.AppSettings
import com.github.saintleva.sourcechew.domain.models.Branch
import com.github.saintleva.sourcechew.domain.models.DetailsBase
import com.github.saintleva.sourcechew.domain.models.RepoRef
import com.github.saintleva.sourcechew.domain.repository.BranchesRepository
import com.github.saintleva.sourcechew.domain.repository.ConfigStore
import com.github.saintleva.sourcechew.domain.repository.RepoDetailsRepository
import com.github.saintleva.sourcechew.domain.result.AppException
import com.github.saintleva.sourcechew.domain.result.BranchDetailsResult
import com.github.saintleva.sourcechew.domain.result.DetailsError
import com.github.saintleva.sourcechew.domain.result.PagingBranchesException
import com.github.saintleva.sourcechew.domain.result.Result
import com.github.saintleva.sourcechew.domain.result.UnknownInfrastructureException
import com.jamal_aliev.paginator.offset.Paginator
import com.jamal_aliev.paginator.offset.dsl.paginator
import com.jamal_aliev.paginator.offset.load.LoadResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

class BranchData(
    val default: BranchDetailsResult,
    val paginator: Paginator<Branch>
)

/**
 * UseCase for parallel initialization of repository branch data.
 *
 * ### Error Handling Contracts:
 * - **Default Branch Details ([BranchData.default])**: Failures during fetching default branch details
 *   are caught and wrapped into a [BranchDetailsResult] sealed hierarchy ([BranchDetailsResult.Success],
 *   [BranchDetailsResult.NonExistent], [BranchDetailsResult.Error], or [BranchDetailsResult.InfrastructureError]).
 *   This allows UI components to display appropriate header states without failing the UseCase.
 * - **Branch List Paginator ([BranchData.paginator])**: Failure when fetching paged branch lists throws a
 *   [PagingBranchesException] inside the paginator's `load` block, as required by the paginator library's
 *   error state contract.
 * - **Settings**: App settings reads are guaranteed safe against DataStore I/O errors by returning
 *   default preferences on storage failure, ensuring `coroutineScope` execution is not interrupted.
 */
interface FetchBranchesUseCase {
    suspend operator fun invoke(repoRef: RepoRef): BranchData
}

class FetchBranchesUseCaseImpl(
    private val appSettingsStore: ConfigStore<AppSettings>,
    private val branchesRepository: BranchesRepository,
    private val repoDetailsRepository: RepoDetailsRepository
) : FetchBranchesUseCase {

    override suspend fun invoke(repoRef: RepoRef): BranchData = coroutineScope {
        val defaultResultDeferred = async {
            // Safely fetch default branch details, catching both Result failures and thrown exceptions
            try {
                when (val repoDetailsResult = repoDetailsRepository.getRepoDetails(repoRef, forceRefresh = true)) {
                    is Result.Success -> {
                        val defaultBranchName = repoDetailsResult.value.defaultBranch
                        if (defaultBranchName == null) {
                            BranchDetailsResult.NonExistent
                        } else {
                            when (val branchResult = branchesRepository.getSingleBranch(repoRef, defaultBranchName)) {
                                is Result.Success -> BranchDetailsResult.Success(branchResult.value)
                                is Result.Failure -> {
                                    if (branchResult.error is DetailsError.ResourceNotFound) {
                                        BranchDetailsResult.NonExistent
                                    } else {
                                        BranchDetailsResult.Error(branchResult.error)
                                    }
                                }
                            }
                        }
                    }
                    is Result.Failure -> BranchDetailsResult.Error(repoDetailsResult.error)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException) {
                BranchDetailsResult.InfrastructureError(e)
            } catch (e: Exception) {
                BranchDetailsResult.InfrastructureError(UnknownInfrastructureException(e))
            }
        }

        val pageSizeDeferred = async {
            appSettingsStore.config.first().paginationPageSize
        }

        val defaultResult = defaultResultDeferred.await()
        val pageSize = pageSizeDeferred.await()

        val paginator = paginator(capacity = pageSize) {
            load { page ->
                when (val result = branchesRepository.getBranches(repoRef, page, pageSize)) {
                    is Result.Success -> LoadResult(data = result.value)
                    is Result.Failure -> throw PagingBranchesException(result.error)
                }
            }
        }

        BranchData(defaultResult, paginator)
    }
}
