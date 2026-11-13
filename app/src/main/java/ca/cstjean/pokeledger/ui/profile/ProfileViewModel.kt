package ca.cstjean.pokeledger.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.profile.Profile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileField
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.profile.ProfileRules
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ProfileViewModel @Inject constructor(private val repository: ProfileRepository) :
    ViewModel() {
    private val mutableState = MutableStateFlow(ProfileUiState(isLoading = true))
    val state: StateFlow<ProfileUiState> = mutableState.asStateFlow()

    fun load() {
        if (mutableState.value.isSaving) return
        viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, failure = null, saved = false) }
            when (val result = repository.load()) {
                is ProfileLoadResult.Success -> mutableState.value = result.profile.toUiState()
                ProfileLoadResult.NetworkError -> fail(ProfileFailure.NETWORK)
                ProfileLoadResult.SessionExpired -> fail(ProfileFailure.SESSION_EXPIRED)
                ProfileLoadResult.ServerError -> fail(ProfileFailure.SERVER)
            }
        }
    }

    fun edit() {
        mutableState.update { it.copy(isEditing = true, failure = null, saved = false) }
    }

    fun cancel() {
        mutableState.update { current ->
            current.profile?.toUiState() ?: current.copy(isEditing = false, failure = null)
        }
    }

    fun changeDisplayName(value: String) = changeDraft(ProfileField.DISPLAY_NAME) {
        copy(displayName = value)
    }

    fun changeBio(value: String) = changeDraft(ProfileField.BIO) { copy(bio = value) }

    fun retry() {
        if (mutableState.value.isEditing) save() else load()
    }

    fun save() {
        val current = mutableState.value
        if (!current.isEditing || current.isSaving) return
        val draft = ProfileRules.normalize(ProfileDraft(current.displayName, current.bio))
        val errors = ProfileRules.validate(draft)
        if (errors.isNotEmpty()) {
            mutableState.update { it.copy(fieldErrors = errors, failure = null, saved = false) }
            return
        }
        viewModelScope.launch {
            mutableState.update {
                it.copy(isSaving = true, fieldErrors = emptyMap(), failure = null, saved = false)
            }
            when (val result = repository.save(draft)) {
                is ProfileSaveResult.Success ->
                    mutableState.value = result.profile.toUiState().copy(saved = true)

                ProfileSaveResult.Rejected -> fail(ProfileFailure.REJECTED)

                ProfileSaveResult.NetworkError -> fail(ProfileFailure.NETWORK)

                ProfileSaveResult.SessionExpired -> fail(ProfileFailure.SESSION_EXPIRED)

                ProfileSaveResult.ServerError -> fail(ProfileFailure.SERVER)
            }
        }
    }

    private fun changeDraft(field: ProfileField, update: ProfileUiState.() -> ProfileUiState) {
        mutableState.update {
            it.update().copy(
                fieldErrors = it.fieldErrors - field,
                failure = null,
                saved = false
            )
        }
    }

    private fun fail(failure: ProfileFailure) {
        mutableState.update { it.copy(isLoading = false, isSaving = false, failure = failure) }
    }

    private fun Profile.toUiState() = ProfileUiState(
        profile = this,
        displayName = displayName.orEmpty(),
        bio = bio.orEmpty()
    )
}
