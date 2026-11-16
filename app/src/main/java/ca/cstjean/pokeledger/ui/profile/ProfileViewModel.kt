package ca.cstjean.pokeledger.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileField
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.profile.ProfileRules
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * « Mon profil » (N3.1): visibility and contact message, saved with the revision read. A conflict (changed from
 * another phone) reads the profile again and says so; the draft is kept after a network or server failure.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One handler per editable profile field and screen action.
class ProfileViewModel @Inject constructor(private val repository: ProfileRepository) :
    ViewModel() {
    private val mutableState = MutableStateFlow(ProfileUiState(isLoading = true))
    val state: StateFlow<ProfileUiState> = mutableState.asStateFlow()

    fun load() {
        if (mutableState.value.isSaving) return
        viewModelScope.launch { read(after = null) }
    }

    private suspend fun read(after: ProfileFailure?) {
        mutableState.update { it.copy(isLoading = true, failure = null, saved = false) }
        when (val result = repository.load()) {
            is ProfileLoadResult.Success ->
                mutableState.value =
                    result.profile.toUiState().copy(failure = after)

            ProfileLoadResult.NetworkError -> fail(ProfileFailure.NETWORK)

            ProfileLoadResult.SessionExpired -> fail(ProfileFailure.SESSION_EXPIRED)

            ProfileLoadResult.ServerError -> fail(ProfileFailure.SERVER)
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

    fun changeDisplayName(value: String) {
        mutableState.update {
            it.copy(
                displayName = value,
                fieldErrors =
                    it.fieldErrors - ProfileField.DISPLAY_NAME
            )
        }
    }

    fun changeVisibility(value: ProfileVisibility) {
        mutableState.update { it.copy(visibility = value, failure = null, saved = false) }
    }

    fun changeContactMessage(value: String) {
        mutableState.update {
            it.copy(
                contactMessage = value,
                fieldErrors = it.fieldErrors - ProfileField.CONTACT_MESSAGE,
                failure = null,
                saved = false
            )
        }
    }

    fun retry() {
        if (mutableState.value.isEditing) save() else load()
    }

    fun save() {
        val current = mutableState.value
        val profile = current.profile
        if (!current.isEditing || current.isSaving || profile == null) return
        val draft = ProfileRules.normalize(
            ProfileDraft(current.visibility, current.contactMessage, current.displayName)
        )
        val errors = ProfileRules.validate(draft)
        if (errors.isNotEmpty()) {
            mutableState.update { it.copy(fieldErrors = errors, failure = null, saved = false) }
            return
        }
        viewModelScope.launch {
            mutableState.update {
                it.copy(isSaving = true, fieldErrors = emptyMap(), failure = null, saved = false)
            }
            when (val result = repository.save(draft, profile.revision)) {
                is ProfileSaveResult.Success ->
                    mutableState.value = result.profile.toUiState().copy(saved = true)

                ProfileSaveResult.Conflict -> {
                    mutableState.update { it.copy(isSaving = false) }
                    read(after = ProfileFailure.CONFLICT)
                }

                ProfileSaveResult.Rejected -> fail(ProfileFailure.REJECTED)

                ProfileSaveResult.NetworkError -> fail(ProfileFailure.NETWORK)

                ProfileSaveResult.SessionExpired -> fail(ProfileFailure.SESSION_EXPIRED)

                ProfileSaveResult.ServerError -> fail(ProfileFailure.SERVER)
            }
        }
    }

    private fun fail(failure: ProfileFailure) {
        mutableState.update { it.copy(isLoading = false, isSaving = false, failure = failure) }
    }

    private fun OwnProfile.toUiState() = ProfileUiState(
        profile = this,
        visibility = visibility,
        contactMessage = contactMessage.orEmpty(),
        displayName = displayName
    )
}
