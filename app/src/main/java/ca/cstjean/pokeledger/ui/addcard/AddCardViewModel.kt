package ca.cstjean.pokeledger.ui.addcard

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.catalog.LocalCardRules
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.VerifyResult
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.CardPhotoRepository
import ca.cstjean.pokeledger.domain.inventory.CreateCardResult
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.PhotoResult
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityInput
import ca.cstjean.pokeledger.domain.inventory.QuantityRules
import ca.cstjean.pokeledger.domain.scan.ScanPhotoHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The "add cards" flow: pick a catalog card, or describe a card the catalog does not have, then choose
 * the finish and the quantity. One instance per flow (the screen keys it), so a new flow starts empty.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One flow, many small user actions.
class AddCardViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val inventory: InventoryRepository,
    private val savedStateHandle: SavedStateHandle,
    /** Sends the photo of the scan as the photo of the copy, when the user asks for it. */
    private val photos: CardPhotoRepository? = null,
    private val scanPhotos: ScanPhotoHolder = ScanPhotoHolder()
) : ViewModel() {

    // Only what the user typed survives process death; results are fetched again.
    private val mutableState = MutableStateFlow(
        AddCardUiState(
            query = savedStateHandle[KEY_QUERY] ?: "",
            quantityText = savedStateHandle[KEY_QUANTITY] ?: DEFAULT_QUANTITY,
            manual = ManualUiState(
                usesRealLocalCards = inventory.preparesLocalCards,
                draft = LocalCardDraft(
                    name = savedStateHandle[KEY_NAME] ?: "",
                    collectorNumber = savedStateHandle[KEY_NUMBER] ?: "",
                    rarity = savedStateHandle[KEY_RARITY] ?: "",
                    verificationSetId = savedStateHandle[KEY_SET] ?: ""
                )
            )
        )
    )
    val state: StateFlow<AddCardUiState> = mutableState.asStateFlow()

    private var searchJob: Job? = null
    private var started = false
    private var pendingLocalDraft: LocalCardDraft? = null

    init {
        search()
    }

    /**
     * Starts the flow from the scan, once per flow: on [card] when the user picked a candidate (back then
     * leaves the flow instead of going to the search), or on a search for [query] when the scan found
     * nothing, so the user can correct the criteria. Without either, nothing changes.
     */
    fun start(
        card: CatalogCard?,
        query: String,
        finish: Finish? = null,
        fromScan: Boolean = false
    ) {
        if (started) return
        started = true
        // Only a flow opened from the scan offers the photo of the scan, never checked for the user. The photo
        // may still be on its way (it is prepared while the text is read): it is offered as soon as it arrives.
        if (fromScan && photos != null) {
            viewModelScope.launch {
                scanPhotos.photo.collect { photo ->
                    mutableState.update {
                        if (it.isSubmitting || it.photoPendingFor != null || photo == null) {
                            it
                        } else {
                            it.copy(scanPhoto = photo)
                        }
                    }
                }
            }
        }
        if (card != null) {
            startWith(card, finish)
        } else if (query.isNotBlank()) {
            savedStateHandle[KEY_QUERY] = query
            mutableState.update { it.copy(query = query) }
            search()
        }
    }

    // --- Step 1: choose a catalog card -------------------------------------------------------

    fun onQueryChange(value: String) {
        savedStateHandle[KEY_QUERY] = value
        mutableState.update { it.copy(query = value) }
        // Live search: wait for a short pause in the typing, so "ev" does not send "e" then "ev".
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MILLIS)
            runSearch(value)
        }
    }

    /** Searches the catalog from the first page; an older search still running is dropped. */
    fun search() {
        searchJob?.cancel()
        searchJob = viewModelScope.launch { runSearch(mutableState.value.query) }
    }

    private suspend fun runSearch(query: String) {
        mutableState.update {
            it.copy(isSearching = true, isLoadingMore = false, searchFailure = null)
        }
        run {
            when (val result = catalog.search(query, FIRST_PAGE)) {
                is SearchResult.Success -> mutableState.update {
                    it.copy(
                        cards = result.cards.items,
                        isSearching = false,
                        page = result.cards.page,
                        hasMore = result.cards.hasMore
                    )
                }

                is SearchResult.Failed -> mutableState.update {
                    it.copy(
                        cards = emptyList(),
                        isSearching = false,
                        searchFailure = result.failure
                    )
                }
            }
        }
    }

    fun loadMore() {
        val current = mutableState.value
        if (!current.hasMore || current.isLoadingMore || current.isSearching) return
        mutableState.update { it.copy(isLoadingMore = true, searchFailure = null) }
        searchJob = viewModelScope.launch {
            when (val result = catalog.search(current.query, current.page + 1)) {
                is SearchResult.Success -> mutableState.update {
                    it.copy(
                        cards = it.cards + result.cards.items,
                        isLoadingMore = false,
                        page = result.cards.page,
                        hasMore = result.cards.hasMore
                    )
                }

                is SearchResult.Failed -> mutableState.update {
                    it.copy(isLoadingMore = false, searchFailure = result.failure)
                }
            }
        }
    }

    /**
     * Opens the details of [card], on [preferred] when the card exists in it (the finish chosen on the card
     * detail); otherwise normal, the usual finish, or the first one of a card without it.
     */
    fun selectCard(card: CatalogCard, preferred: Finish? = null) {
        pendingLocalDraft = null
        val finish = when {
            preferred != null && preferred in card.availableFinishes -> preferred
            Finish.NORMAL in card.availableFinishes -> Finish.NORMAL
            else -> card.availableFinishes.first()
        }
        savedStateHandle[KEY_QUANTITY] = DEFAULT_QUANTITY
        mutableState.update {
            it.copy(
                step = AddStep.DETAILS,
                selected = card,
                finish = finish,
                quantityText = DEFAULT_QUANTITY,
                quantityError = null,
                failure = null
            )
        }
    }

    fun openManual() {
        if (inventory.preparesLocalCards &&
            mutableState.value.manual.sets.isEmpty()
        ) {
            loadManualSets()
        }

        mutableState.update { state ->
            val draft = state.manual.draft
            // The search words are a good first guess for the name.
            val named = if (draft.name.isBlank()) draft.copy(name = state.query) else draft
            state.copy(step = AddStep.MANUAL, manual = state.manual.copy(draft = named))
        }
    }

    fun loadManualSets() {
        if (mutableState.value.manual.isLoadingSets) return
        updateManual { copy(isLoadingSets = true, failure = null) }
        viewModelScope.launch {
            when (val result = catalog.sets()) {
                is ca.cstjean.pokeledger.domain.catalog.SetsResult.Success ->
                    updateManual { copy(sets = result.sets, isLoadingSets = false) }

                is ca.cstjean.pokeledger.domain.catalog.SetsResult.Failed ->
                    updateManual { copy(failure = result.failure, isLoadingSets = false) }
            }
        }
    }

    fun onManualSetChange(id: String) {
        savedStateHandle[KEY_SET] = id
        editManual(null) { copy(verificationSetId = id) }
    }

    // The flow opened from a card detail: it starts on that card, and « back » returns to the detail.
    private var startedWithCard = false

    /**
     * Starts the flow on [card] (« Ajouter à ma collection » of the card detail), on the [finish] chosen
     * there. Once per flow.
     */
    fun startWith(card: CatalogCard, finish: Finish? = null) {
        if (startedWithCard) return
        startedWithCard = true
        selectCard(card, finish)
    }

    /** Goes one step back. Returns false at the first step: the caller leaves the flow. */
    fun onBack(): Boolean {
        val current = mutableState.value
        // The card is added and only its photo failed: back goes on without the photo, like « Continuer ».
        if (current.photoPendingFor != null && !current.isSubmitting) {
            skipPhoto()
            return true
        }
        // Started on a card, the details are the first step: back leaves, except during the request.
        val firstStep = current.step == AddStep.SEARCH ||
            (startedWithCard && current.step == AddStep.DETAILS)
        val busy = current.isSubmitting || current.manual.isChecking
        if (!firstStep && !busy) {
            mutableState.update { it.copy(step = AddStep.SEARCH, failure = null) }
        }
        return !firstStep || (busy && current.step != AddStep.SEARCH)
    }

    // --- Step 2: finish and quantity ---------------------------------------------------------

    fun selectFinish(finish: Finish) {
        mutableState.update { it.copy(finish = finish, failure = null) }
    }

    fun onQuantityChange(value: String) {
        savedStateHandle[KEY_QUANTITY] = value
        mutableState.update { it.copy(quantityText = value, quantityError = null, failure = null) }
    }

    fun increaseQuantity() = stepQuantity(+1)

    fun decreaseQuantity() = stepQuantity(-1)

    // A text that is not a valid quantity restarts from 1; the stepper never goes below 1 or past Int.
    private fun stepQuantity(delta: Int) {
        val current = (QuantityRules.parse(mutableState.value.quantityText) as? QuantityInput.Valid)
            ?.value ?: 0
        val next = (current.toLong() + delta).coerceIn(1L, Int.MAX_VALUE.toLong())
        onQuantityChange(next.toString())
    }

    fun confirm() {
        val current = mutableState.value
        // Ignore repeated taps while a request is running or once the possession exists.
        val card = current.selected
        val finish = current.finish
        val busy = current.isSubmitting || current.added != null || current.photoPendingFor != null
        if (busy || card == null || finish == null) return
        when (val input = QuantityRules.parse(current.quantityText)) {
            is QuantityInput.Valid -> add(card, finish, input.value)

            is QuantityInput.Invalid ->
                mutableState.update { it.copy(quantityError = input.error, failure = null) }
        }
    }

    private fun add(card: CatalogCard, finish: Finish, quantity: Int) {
        mutableState.update { it.copy(isSubmitting = true, quantityError = null, failure = null) }
        viewModelScope.launch {
            val draft = pendingLocalDraft
            val result = if (draft != null) {
                inventory.addLocal(draft, finish, quantity)
            } else {
                inventory.add(card.id, finish, quantity)
            }
            val photo = mutableState.value.scanPhoto.takeIf { mutableState.value.useScanPhoto }
            if (result is AddResult.Success && photo != null) {
                // The card is added: its copy gets the photo of the scan before the flow closes.
                mutableState.update { it.copy(photoPendingFor = result.possession) }
                savePhoto(result.possession, photo)
            } else {
                mutableState.update { it.withAddResult(result) }
            }
        }
    }

    // --- The photo of the scan (P2A26E1-147) --------------------------------------------------

    /** « Utiliser la photo du scan pour cette carte ». */
    fun onUseScanPhotoChange(use: Boolean) {
        if (mutableState.value.isSubmitting) return
        mutableState.update { it.copy(useScanPhoto = use && it.scanPhoto != null) }
    }

    /** The card was added but its photo was not saved: sends it again. */
    fun retryPhoto() {
        val current = mutableState.value
        val possession = current.photoPendingFor
        val photo = current.scanPhoto
        if (possession != null && photo != null && !current.isSubmitting) {
            viewModelScope.launch { savePhoto(possession, photo) }
        }
    }

    /** The card was added but its photo was not saved: leaves without it. */
    fun skipPhoto() {
        val current = mutableState.value
        val possession = current.photoPendingFor ?: return
        if (current.isSubmitting) return
        scanPhotos.clear()
        mutableState.update {
            it.copy(added = possession, photoPendingFor = null, photoError = null)
        }
    }

    private suspend fun savePhoto(possession: Possession, photo: PhotoUpload) {
        val repository = photos ?: return
        mutableState.update {
            it.copy(isSubmitting = true, isSavingPhoto = true, photoError = null)
        }
        val result = repository.upload(possession.id, photo)
        if (result is PhotoResult.Success) scanPhotos.clear()
        mutableState.update {
            when (result) {
                is PhotoResult.Success -> it.copy(
                    isSubmitting = false,
                    isSavingPhoto = false,
                    added = result.possession,
                    photoPendingFor = null
                )

                is PhotoResult.Failed -> it.copy(
                    isSubmitting = false,
                    isSavingPhoto = false,
                    photoError = result.error
                )
            }
        }
    }

    private fun AddCardUiState.withAddResult(result: AddResult) = when (result) {
        is AddResult.Success -> copy(isSubmitting = false, added = result.possession)

        is AddResult.InvalidQuantity ->
            copy(isSubmitting = false, quantityError = result.error)

        AddResult.FinishNotAvailable ->
            copy(isSubmitting = false, failure = AddFailure.FinishNotAvailable)

        AddResult.CardNotFound -> copy(isSubmitting = false, failure = AddFailure.CardNotFound)

        AddResult.QuantityOverflow -> copy(isSubmitting = false, failure = AddFailure.Overflow)

        is AddResult.Failed ->
            copy(isSubmitting = false, failure = AddFailure.Request(result.failure))
    }

    // --- Alternative step: a card the catalog does not have ----------------------------------

    fun onManualNameChange(value: String) {
        savedStateHandle[KEY_NAME] = value
        editManual(LocalCardField.NAME) { copy(name = value) }
    }

    fun onManualNumberChange(value: String) {
        // Only digits and "/" (133/165): anything else typed or pasted is dropped.
        val number = value.filter { it in '0'..'9' || it == '/' }
        savedStateHandle[KEY_NUMBER] = number
        editManual(LocalCardField.COLLECTOR_NUMBER) { copy(collectorNumber = number) }
    }

    fun onManualRarityChange(value: String) {
        savedStateHandle[KEY_RARITY] = value
        editManual(LocalCardField.RARITY) { copy(rarity = value) }
    }

    fun onManualCategoryChange(value: CardCategory) = editManual(null) { copy(category = value) }

    /** An edit clears the error of its field and the previous verification outcome. */
    private fun editManual(field: LocalCardField?, change: LocalCardDraft.() -> LocalCardDraft) {
        mutableState.update { state ->
            val manual = state.manual
            state.copy(
                manual = manual.copy(
                    draft = manual.draft.change(),
                    errors = if (field == null) manual.errors else manual.errors - field,
                    matches = emptyList(),
                    notice = null,
                    failure = null
                )
            )
        }
    }

    /**
     * Verifies the card against the catalog, then creates it as a personal card when the catalog
     * answers that it does not know it (RM-CAT-14). Nothing is created for any other answer.
     */
    @Suppress("ReturnCount") // Required set, invalid draft, and a request already in flight.
    fun submitManual() {
        val manual = mutableState.value.manual
        if (manual.isChecking) return
        val errors = LocalCardRules.validate(manual.draft).toMutableMap()
        if (inventory.preparesLocalCards) {
            if (manual.draft.verificationSetId.isBlank()) {
                updateManual { copy(notice = ManualNotice.SET_REQUIRED) }
                return
            }
            if (manual.draft.collectorNumber.isBlank()) {
                errors[LocalCardField.COLLECTOR_NUMBER] =
                    ca.cstjean.pokeledger.domain.catalog.LocalCardError.REQUIRED
            }
        }
        if (errors.isNotEmpty()) {
            updateManual {
                copy(errors = errors, matches = emptyList(), notice = null, failure = null)
            }
            return
        }
        updateManual {
            copy(
                isChecking = true,
                errors = emptyMap(),
                matches = emptyList(),
                notice = null,
                failure = null
            )
        }
        viewModelScope.launch { verifyThenCreate(manual.draft) }
    }

    private suspend fun verifyThenCreate(draft: LocalCardDraft) {
        when (val verdict = catalog.verify(draft)) {
            is VerifyResult.Absent -> create(draft, verdict.verificationId)

            is VerifyResult.Found -> updateManual {
                copy(isChecking = false, matches = verdict.cards)
            }

            VerifyResult.Unavailable ->
                updateManual { copy(isChecking = false, notice = ManualNotice.UNAVAILABLE) }

            is VerifyResult.Rejected -> updateManual {
                copy(isChecking = false, errors = verdict.errors)
            }

            is VerifyResult.Failed -> updateManual {
                copy(isChecking = false, failure = verdict.failure)
            }
        }
    }

    private suspend fun create(draft: LocalCardDraft, verificationId: String) {
        when (val result = inventory.createLocalCard(draft, verificationId)) {
            is CreateCardResult.Created -> {
                updateManual { copy(isChecking = false) }
                selectCard(result.card)
                if (inventory.preparesLocalCards) pendingLocalDraft = draft
            }

            is CreateCardResult.Rejected -> updateManual {
                copy(isChecking = false, errors = result.errors)
            }

            CreateCardResult.VerificationRequired ->
                updateManual {
                    copy(isChecking = false, notice = ManualNotice.VERIFICATION_EXPIRED)
                }

            is CreateCardResult.Failed -> updateManual {
                copy(isChecking = false, failure = result.failure)
            }
        }
    }

    private fun updateManual(change: ManualUiState.() -> ManualUiState) {
        mutableState.update { it.copy(manual = it.manual.change()) }
    }

    private companion object {
        const val FIRST_PAGE = 1
        const val SEARCH_DEBOUNCE_MILLIS = 300L
        const val DEFAULT_QUANTITY = "1"
        const val KEY_QUERY = "add_query"
        const val KEY_QUANTITY = "add_quantity"
        const val KEY_NAME = "add_manual_name"
        const val KEY_NUMBER = "add_manual_number"
        const val KEY_SET = "add_manual_set"
        const val KEY_RARITY = "add_manual_rarity"
    }
}
