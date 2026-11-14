package ca.cstjean.pokeledger.ui.valuation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.valuation.CollectionValuation
import ca.cstjean.pokeledger.domain.valuation.ValuationRepository
import ca.cstjean.pokeledger.domain.valuation.ValuationResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ValuationUiState(
    val valuation: CollectionValuation? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val failure: RequestFailure? = null
)

@HiltViewModel
class ValuationViewModel @Inject constructor(private val repository: ValuationRepository) :
    ViewModel() {
    private val mutableState = MutableStateFlow(ValuationUiState())
    val state = mutableState.asStateFlow()
    private var job: Job? = null

    /** Each visit reads again; refresh failures keep the last dated snapshot, explicitly marked stale. */
    fun refresh() {
        if (job?.isActive == true) return
        mutableState.update {
            it.copy(
                isLoading = it.valuation == null,
                isRefreshing = it.valuation != null,
                failure = null
            )
        }
        job = viewModelScope.launch {
            when (val result = repository.estimate()) {
                is ValuationResult.Success ->
                    mutableState.value =
                        ValuationUiState(valuation = result.valuation, isLoading = false)

                is ValuationResult.Failed -> mutableState.update {
                    it.copy(isLoading = false, isRefreshing = false, failure = result.failure)
                }
            }
        }
    }
}
