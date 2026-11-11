package ca.cstjean.pokeledger.ui.card

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.inventory.CardPhotoRepository
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoResult
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.inventory.Possession
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the last photo request did, once it succeeded. */
enum class PhotoOutcome { SENT, REMOVED }

/**
 * State of the photo of a copy, on the card detail. [choosing] is the copy whose photo menu is open;
 * [pendingFor] the copy a photo is being taken or chosen for (the camera or the gallery is open); [sendingFor]
 * the copy whose request is on its way. [completed] counts the successes: the detail reads its possessions
 * again after each.
 */
data class CardPhotoUiState(
    val choosing: Possession? = null,
    val pendingFor: String? = null,
    val sendingFor: String? = null,
    val error: PhotoError? = null,
    val outcome: PhotoOutcome? = null,
    val completed: Int = 0
) {
    val isSending: Boolean get() = sendingFor != null
}

/**
 * The photo of a copy (P2A26E1-147): taken with the camera or chosen in the gallery, sent to the server, and
 * shown instead of the catalog picture; removing it brings the catalog picture back. Nothing is shown as sent
 * before the server answered. One request at a time.
 */
@HiltViewModel
class CardPhotoViewModel @Inject constructor(private val photos: CardPhotoRepository) :
    ViewModel() {
    private val mutableState = MutableStateFlow(CardPhotoUiState())
    val state: StateFlow<CardPhotoUiState> = mutableState.asStateFlow()

    /** Opens the photo menu of [possession]. */
    fun choose(possession: Possession) {
        if (mutableState.value.isSending) return
        mutableState.update { it.copy(choosing = possession, error = null, outcome = null) }
    }

    fun dismiss() {
        mutableState.update { it.copy(choosing = null) }
    }

    /** The camera or the gallery opens for the copy of the menu; the menu closes. */
    fun startPicking() {
        mutableState.update { it.copy(pendingFor = it.choosing?.id, choosing = null) }
    }

    /** The user came back from the camera or the gallery without a picture: nothing changes. */
    fun cancelPicking() {
        mutableState.update { it.copy(pendingFor = null) }
    }

    /** The picture could not be taken or read on the phone ([PhotoError.PermissionDenied]…). */
    fun fail(error: PhotoError) {
        mutableState.update { it.copy(pendingFor = null, choosing = null, error = error) }
    }

    /** Sends [photo] for the copy the camera or the gallery was opened for. */
    fun send(photo: PhotoUpload) {
        val target = mutableState.value.pendingFor ?: return
        run(target, PhotoOutcome.SENT) { photos.upload(target, photo) }
    }

    /** Removes the photo of the copy of the menu: the catalog picture is shown again. */
    fun removePhoto() {
        val target = mutableState.value.choosing?.id ?: return
        run(target, PhotoOutcome.REMOVED) { photos.remove(target) }
    }

    fun clearMessage() {
        mutableState.update { it.copy(error = null, outcome = null) }
    }

    private fun run(target: String, done: PhotoOutcome, request: suspend () -> PhotoResult) {
        if (mutableState.value.isSending) return
        mutableState.update {
            it.copy(
                sendingFor = target,
                pendingFor = null,
                choosing = null,
                error = null,
                outcome = null
            )
        }
        viewModelScope.launch {
            val result = request()
            mutableState.update {
                when (result) {
                    is PhotoResult.Success -> it.copy(
                        sendingFor = null,
                        outcome = done,
                        completed = it.completed + 1
                    )

                    is PhotoResult.Failed -> it.copy(
                        sendingFor = null,
                        error = result.error,
                        // A copy removed elsewhere: the detail reads its possessions again.
                        completed = if (result.error == PhotoError.NotFound) {
                            it.completed + 1
                        } else {
                            it.completed
                        }
                    )
                }
            }
        }
    }
}
