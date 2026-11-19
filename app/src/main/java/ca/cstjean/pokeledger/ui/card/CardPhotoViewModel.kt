package ca.cstjean.pokeledger.ui.card

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.inventory.CardPhotoRepository
import ca.cstjean.pokeledger.domain.inventory.PhotoError
import ca.cstjean.pokeledger.domain.inventory.PhotoResult
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.common.clearAll
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the last request did, once it succeeded. */
enum class PhotoOutcome { SENT, REMOVED, COVER }

/**
 * State of the photos of the copies, on the card detail. [choosing] is the copy whose photo menu is open;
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
 * The photo of a copy: taken with the camera or chosen in the gallery, sent to the server, and
 * shown instead of the picture of the card in the user's collection (the catalog does not change); removing
 * it brings the original picture back. The copy shown in the inventory can be chosen too. Nothing is shown as
 * done before the server answered. One request at a time.
 *
 * The copy the camera was opened for is kept in [savedStateHandle]: Android often stops the app while the
 * camera application is in front, and the photo must still go to the right copy when it comes back.
 */
@Suppress("TooManyFunctions") // One small function per action of the photo menu.
@HiltViewModel
class CardPhotoViewModel @Inject constructor(
    private val photos: CardPhotoRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {
    override fun onCleared() = savedStateHandle.clearAll()

    private val mutableState =
        MutableStateFlow(CardPhotoUiState(pendingFor = savedStateHandle[KEY_PENDING]))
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
        val target = mutableState.value.choosing?.id
        savedStateHandle[KEY_PENDING] = target
        mutableState.update { it.copy(pendingFor = target, choosing = null) }
    }

    /** The user came back from the camera or the gallery without a picture: nothing changes. */
    fun cancelPicking() {
        setPending(null)
    }

    /** The picture could not be taken or read on the phone ([PhotoError.PermissionDenied]…). */
    fun fail(error: PhotoError) {
        savedStateHandle[KEY_PENDING] = null
        mutableState.update { it.copy(pendingFor = null, choosing = null, error = error) }
    }

    /**
     * Sends [photo] for the copy the camera or the gallery was opened for. A picture that comes back for no
     * copy (never in practice) is reported instead of being dropped without a word.
     */
    fun send(photo: PhotoUpload) {
        val target = mutableState.value.pendingFor
        if (target == null) {
            fail(PhotoError.Unreadable)
            return
        }
        run(target, PhotoOutcome.SENT) { photos.upload(target, photo) }
    }

    /** Removes the photo of the copy of the menu: the original picture is shown again. */
    fun removePhoto() {
        val target = mutableState.value.choosing?.id ?: return
        run(target, PhotoOutcome.REMOVED) { photos.remove(target) }
    }

    /** Shows [possession] (its photo, or the picture of the card in its finish) in the inventory. */
    fun showInInventory(possession: Possession) {
        run(possession.id, PhotoOutcome.COVER) { photos.setCover(possession.id) }
    }

    fun clearMessage() {
        mutableState.update { it.copy(error = null, outcome = null) }
    }

    private fun setPending(target: String?) {
        savedStateHandle[KEY_PENDING] = target
        mutableState.update { it.copy(pendingFor = target) }
    }

    private fun run(target: String, done: PhotoOutcome, request: suspend () -> PhotoResult) {
        if (mutableState.value.isSending) return
        savedStateHandle[KEY_PENDING] = null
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

    private companion object {
        const val KEY_PENDING = "card_photo_pending"
    }
}
