package ca.cstjean.pokeledger.ui.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.goals.Goal
import ca.cstjean.pokeledger.domain.goals.GoalDraft
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalRejection
import ca.cstjean.pokeledger.domain.goals.GoalRepository
import ca.cstjean.pokeledger.domain.goals.GoalResult
import ca.cstjean.pokeledger.domain.goals.GoalRules
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.domain.goals.SaveGoalResult
import ca.cstjean.pokeledger.domain.goals.SetError
import ca.cstjean.pokeledger.domain.goals.SetOptionsResult
import ca.cstjean.pokeledger.domain.goals.TargetError
import ca.cstjean.pokeledger.domain.goals.TargetInput
import ca.cstjean.pokeledger.domain.inventory.QuantityInput
import ca.cstjean.pokeledger.domain.inventory.QuantityRules
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The create/edit form of a goal or a wishlist. One instance per visit (the screen keys it), so a new
 * visit starts empty. Nothing is saved, and no success is shown, before the server confirmed it: an error
 * leaves every field as the user typed it.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One form, many small user actions.
class GoalEditorViewModel @Inject constructor(private val goals: GoalRepository) : ViewModel() {

    private val mutableState = MutableStateFlow(GoalEditorUiState())
    val state: StateFlow<GoalEditorUiState> = mutableState.asStateFlow()

    private var started = false

    /** Opens the form for [goalId], or for a new goal when null. Only the first call has an effect. */
    fun start(goalId: String?) {
        if (started) return
        started = true
        mutableState.update { it.copy(goalId = goalId) }
        if (goalId == null) loadSets() else loadGoal(goalId)
    }

    fun retryLoad() {
        val id = mutableState.value.goalId
        if (id == null) loadSets() else loadGoal(id)
    }

    private fun loadGoal(id: String) {
        mutableState.update { it.copy(isLoading = true, loadFailure = null, notFound = false) }
        viewModelScope.launch {
            when (val result = goals.get(id)) {
                is GoalResult.Success -> mutableState.update { it.withGoal(result.goal) }

                GoalResult.NotFound ->
                    mutableState.update { it.copy(isLoading = false, notFound = true) }

                is GoalResult.Failed ->
                    mutableState.update { it.copy(isLoading = false, loadFailure = result.failure) }
            }
        }
    }

    private fun GoalEditorUiState.withGoal(goal: Goal) = copy(
        isLoading = false,
        name = goal.name,
        kind = goal.kind,
        setId = goal.setId,
        setName = goal.setName,
        targets = goal.targets.map {
            EditorTarget(
                card = it.card,
                quantityText = it.targetQuantity.toString(),
                priority = it.priority,
                owned = it.owned,
                isSecret = it.isSecret
            )
        }
    )

    fun onNameChange(value: String) = mutableState.update {
        it.copy(name = value, nameError = null, saveFailure = null, hasChanges = true)
    }

    fun selectKind(kind: GoalKind) {
        if (mutableState.value.isEditing) return
        mutableState.update {
            it.copy(kind = kind, setError = null, saveFailure = null, hasChanges = true)
        }
        if (kind == GoalKind.SET) loadSetsIfNeeded()
    }

    fun selectSet(id: String) = mutableState.update { state ->
        state.copy(
            setId = id,
            setName = state.sets.firstOrNull { it.id == id }?.name,
            setError = null,
            saveFailure = null,
            hasChanges = true
        )
    }

    fun selectDefaultPriority(priority: Priority) = mutableState.update {
        it.copy(defaultPriority = priority, saveFailure = null, hasChanges = true)
    }

    private fun loadSetsIfNeeded() {
        val current = mutableState.value
        if (current.sets.isEmpty() && !current.isLoadingSets) loadSets()
    }

    private fun loadSets() {
        mutableState.update { it.copy(isLoadingSets = true, setsFailure = null) }
        viewModelScope.launch {
            when (val result = goals.setOptions()) {
                is SetOptionsResult.Success -> mutableState.update {
                    it.copy(sets = result.options, isLoadingSets = false)
                }

                is SetOptionsResult.Failed -> mutableState.update {
                    it.copy(isLoadingSets = false, setsFailure = result.failure)
                }
            }
        }
    }

    fun retrySets() = loadSets()

    /** Adds [card] to the wanted cards. A card already in the goal is refused and named (RM-GOL-08). */
    fun addCard(card: CatalogCard) {
        mutableState.update { state ->
            if (GoalRules.isDuplicate(state.targets.map { it.card.id }, card.id)) {
                state.copy(duplicate = card)
            } else {
                state.copy(
                    targets =
                        state.targets + EditorTarget(card = card, isSecret = card.isSecret == true),
                    duplicate = null,
                    saveFailure = null,
                    hasChanges = true
                )
            }
        }
    }

    fun onQuantityChange(cardId: String, value: String) =
        editTarget(cardId) { copy(quantityText = value, error = null) }

    fun onPriorityChange(cardId: String, priority: Priority) =
        editTarget(cardId) { copy(priority = priority, error = null) }

    fun removeTarget(cardId: String) = mutableState.update { state ->
        val kept = state.targets.filterNot {
            it.card.id == cardId && !state.isLocked(it)
        }
        state.copy(
            targets = kept,
            saveFailure = null,
            hasChanges = state.hasChanges || kept.size != state.targets.size
        )
    }

    /**
     * « ‹ » or back: true when the form may close now. With changes not saved, it asks first (the
     * screen shows the question) and answers false; nothing closes while a save is running.
     */
    fun requestClose(): Boolean {
        val current = mutableState.value
        val closes = !current.isSaving && (!current.hasChanges || current.saved)
        if (!closes && !current.isSaving) mutableState.update { it.copy(askLeave = true) }
        return closes
    }

    /** « Continuer » in the question: the form stays as it was. */
    fun keepEditing() = mutableState.update { it.copy(askLeave = false) }

    /** « Abandonner » in the question: the changes are dropped and the form may close. */
    fun discardChanges() = mutableState.update { it.copy(askLeave = false, hasChanges = false) }

    private fun editTarget(cardId: String, change: EditorTarget.() -> EditorTarget) =
        mutableState.update { state ->
            state.copy(
                targets = state.targets.map { if (it.card.id == cardId) it.change() else it },
                saveFailure = null,
                hasChanges = true
            )
        }

    /** Checks the form, then asks the server. Repeated taps are ignored while a request is running. */
    fun save() {
        val current = mutableState.value
        if (current.isSaving || current.saved || current.isLoading) return
        val checked = check(current)
        if (checked.hasError()) {
            mutableState.value =
                checked.copy(saveFailure = null, refusedSaves = current.refusedSaves + 1)
            return
        }
        mutableState.value = checked.copy(isSaving = true, saveFailure = null)
        val inputs = checked.targets.map { it.toInput() }
        viewModelScope.launch {
            val result = if (checked.goalId == null) {
                goals.create(
                    GoalDraft(
                        name = checked.name,
                        kind = checked.kind,
                        setId = checked.setId,
                        defaultPriority = checked.defaultPriority,
                        targets = inputs
                    )
                )
            } else {
                goals.update(checked.goalId, checked.name, inputs)
            }
            mutableState.update { it.withSaveResult(result) }
        }
    }

    /**
     * « Suivant » of the « Nom » step of the editor: the name, and the extension of an extension
     * goal, are checked before the cards. True when they are valid; otherwise their errors are shown.
     */
    fun checkDetails(): Boolean {
        val current = mutableState.value
        val checked = check(current)
        mutableState.value =
            current.copy(nameError = checked.nameError, setError = checked.setError)
        return checked.nameError == null && checked.setError == null
    }

    // Local checks, the same as the server's: a refused form is never sent.
    private fun check(state: GoalEditorUiState) = state.copy(
        nameError = GoalRules.nameError(state.name),
        setError = if (state.kind == GoalKind.SET &&
            state.setId == null
        ) {
            SetError.REQUIRED
        } else {
            null
        },
        targets = state.targets.map { target ->
            val input = QuantityRules.parse(target.quantityText)
            target.copy(
                error = (input as? QuantityInput.Invalid)?.let { TargetError.Quantity(it.error) }
            )
        }
    )

    private fun GoalEditorUiState.hasError() =
        nameError != null || setError != null || targets.any { it.error != null }

    private fun EditorTarget.toInput() = TargetInput(
        cardId = card.id,
        quantity = (QuantityRules.parse(quantityText) as QuantityInput.Valid).value,
        priority = priority
    )

    private fun GoalEditorUiState.withSaveResult(result: SaveGoalResult) = when (result) {
        is SaveGoalResult.Saved -> copy(isSaving = false, saved = true)
        is SaveGoalResult.Rejected -> withRejection(result.rejection).copy(isSaving = false)
        SaveGoalResult.NotFound -> copy(isSaving = false, notFound = true)
        is SaveGoalResult.Failed -> copy(isSaving = false, saveFailure = result.failure)
    }

    private fun GoalEditorUiState.withRejection(rejection: GoalRejection) = copy(
        nameError = rejection.name,
        setError = rejection.set,
        targets = targets.map { it.copy(error = rejection.targets[it.card.id]) }
    )
}
