package ca.cstjean.pokeledger.ui.goals

import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalRejection
import ca.cstjean.pokeledger.domain.goals.GoalResult
import ca.cstjean.pokeledger.domain.goals.NameError
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.domain.goals.SaveGoalResult
import ca.cstjean.pokeledger.domain.goals.SetError
import ca.cstjean.pokeledger.domain.goals.SetOptionsResult
import ca.cstjean.pokeledger.domain.goals.TargetError
import ca.cstjean.pokeledger.domain.goals.TargetInput
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import ca.cstjean.pokeledger.ui.addcard.card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LargeClass") // One form, every rule of it.
class GoalEditorViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val goals = FakeGoalRepository()
    private val eevee = card("eevee", "Eevee")
    private val pikachu = card("pikachu", "Pikachu")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.created(): GoalEditorViewModel = GoalEditorViewModel(goals).also {
        it.start(null)
        advanceUntilIdle()
    }

    private fun TestScope.edited(): GoalEditorViewModel {
        goals.getResult = GoalResult.Success(
            goal(
                id = "g9",
                name = "Compléter 151",
                kind = GoalKind.SET,
                setId = "151",
                setName = "151",
                targets = listOf(
                    target(eevee, quantity = 2, priority = Priority.LOW, owned = 1),
                    target(card("charizard", "Charizard ex"), 1, Priority.HIGH, 0, isSecret = true)
                )
            )
        )
        return GoalEditorViewModel(goals).also {
            it.start("g9")
            advanceUntilIdle()
        }
    }

    @Test
    fun aNewGoal_startsEmpty_andReadsTheExtensions() = runTest(dispatcher) {
        val viewModel = created()

        val state = viewModel.state.value
        assertFalse(state.isEditing)
        assertEquals("", state.name)
        assertEquals(GoalKind.WISHLIST, state.kind)
        assertEquals(setOptions, state.sets)
        assertTrue(state.targets.isEmpty())
    }

    @Test
    fun newlyPickedSecretCardsImmediatelyHaveTheirOwnSection() = runTest(dispatcher) {
        val viewModel = created()
        val secret = pikachu.copy(isSecret = true)
        viewModel.selectKind(GoalKind.SET)
        viewModel.addCard(eevee.copy(isSecret = null))
        viewModel.addCard(secret)

        assertEquals(listOf(eevee), viewModel.state.value.baseTargets.map { it.card })
        assertEquals(listOf(secret), viewModel.state.value.secretTargets.map { it.card })
    }

    @Test
    fun leavingAnUntouchedForm_closesAtOnce() = runTest(dispatcher) {
        val viewModel = edited()

        assertTrue(viewModel.requestClose())
        assertFalse(viewModel.state.value.askLeave)
    }

    @Test
    fun leavingWithChanges_asksFirst_thenKeepsOrDiscardsThem() = runTest(dispatcher) {
        val viewModel = edited()
        viewModel.onQuantityChange("eevee", "3")

        assertFalse(viewModel.requestClose())
        assertTrue(viewModel.state.value.askLeave)

        viewModel.keepEditing()
        assertFalse(viewModel.state.value.askLeave)
        val eeveeTarget = viewModel.state.value.targets.first { it.card.id == "eevee" }
        assertEquals("3", eeveeTarget.quantityText)

        assertFalse(viewModel.requestClose())
        viewModel.discardChanges()
        assertFalse(viewModel.state.value.askLeave)
        assertTrue(viewModel.requestClose())
    }

    @Test
    fun everyUserChange_countsAsAChange() = runTest(dispatcher) {
        val changes: List<GoalEditorViewModel.() -> Unit> = listOf(
            { onNameChange("Autre") },
            { onPriorityChange("eevee", Priority.HIGH) },
            { onQuantityChange("eevee", "4") },
            { removeTarget("eevee") },
            { addCard(pikachu) },
            { selectDefaultPriority(Priority.HIGH) }
        )
        changes.forEach { change ->
            val viewModel = edited()
            viewModel.change()
            assertTrue(viewModel.state.value.hasChanges)
        }
    }

    @Test
    fun noRemovalOrARefusedDuplicate_isNotAChange() = runTest(dispatcher) {
        val viewModel = edited()

        viewModel.removeTarget("unknown") // Not in the goal: nothing removed.
        viewModel.addCard(eevee) // Already wanted: refused.

        assertFalse(viewModel.state.value.hasChanges)
        assertTrue(viewModel.requestClose())
    }

    @Test
    fun startingTwice_hasNoEffect() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.onNameChange("typed")

        viewModel.start("g9")
        advanceUntilIdle()

        assertEquals("typed", viewModel.state.value.name)
        assertFalse(viewModel.state.value.isEditing)
        assertEquals(1, goals.setsCalls)
    }

    @Test
    fun theExtensionsFailing_canBeRetried() = runTest(dispatcher) {
        goals.setsResult = SetOptionsResult.Failed(RequestFailure.NETWORK)
        val viewModel = created()
        assertEquals(RequestFailure.NETWORK, viewModel.state.value.setsFailure)

        goals.setsResult = SetOptionsResult.Success(setOptions)
        viewModel.retrySets()
        advanceUntilIdle()

        assertNull(viewModel.state.value.setsFailure)
        assertEquals(setOptions, viewModel.state.value.sets)
    }

    @Test
    fun editing_loadsTheGoal_withOwnershipAndSecretCardsApart() = runTest(dispatcher) {
        val viewModel = edited()

        val state = viewModel.state.value
        assertTrue(state.isEditing)
        assertEquals("Compléter 151", state.name)
        assertEquals(GoalKind.SET, state.kind)
        assertEquals("151", state.setName)
        assertEquals(listOf("Eevee"), state.baseTargets.map { it.card.name })
        assertEquals(listOf("Charizard ex"), state.secretTargets.map { it.card.name })
        assertEquals("2", state.baseTargets.single().quantityText)
        assertEquals(1, state.baseTargets.single().owned)
        assertEquals(0, goals.setsCalls)
    }

    @Test
    fun onlySecretsFromTheChosenExtensionAreMandatory() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.selectKind(GoalKind.SET)
        viewModel.selectSet("151")
        val own = eevee.copy(setId = "151", isSecret = true)
        val other = pikachu.copy(setId = "other", isSecret = true)
        viewModel.addCard(own)
        viewModel.addCard(other)
        viewModel.removeTarget(own.id)
        assertEquals(2, viewModel.state.value.targets.size)
        viewModel.removeTarget(other.id)
        assertEquals(listOf(own), viewModel.state.value.targets.map { it.card })
        viewModel.selectKind(GoalKind.CUSTOM)
        viewModel.removeTarget(own.id)
        assertTrue(viewModel.state.value.targets.isEmpty())
    }

    @Test
    fun baseCardsOfTheChosenExtensionCannotBeRemoved() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.selectKind(GoalKind.SET)
        viewModel.selectSet("151")
        val base = eevee.copy(setId = "151", isSecret = false)
        val other = pikachu.copy(setId = "other", isSecret = false)
        viewModel.addCard(base)
        viewModel.addCard(other)

        viewModel.removeTarget(base.id)
        viewModel.removeTarget(other.id)

        assertEquals(listOf(base), viewModel.state.value.targets.map { it.card })
    }

    @Test
    fun editingAGoalThatIsGone_isNotFound() = runTest(dispatcher) {
        goals.getResult = GoalResult.NotFound
        val viewModel = GoalEditorViewModel(goals)

        viewModel.start("g9")
        advanceUntilIdle()

        assertTrue(viewModel.state.value.notFound)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun aLoadFailure_canBeRetried() = runTest(dispatcher) {
        goals.getResult = GoalResult.Failed(RequestFailure.SERVER)
        val viewModel = GoalEditorViewModel(goals)
        viewModel.start("g9")
        advanceUntilIdle()
        assertEquals(RequestFailure.SERVER, viewModel.state.value.loadFailure)

        goals.getResult = GoalResult.Success(goal(id = "g9"))
        viewModel.retryLoad()
        advanceUntilIdle()

        assertNull(viewModel.state.value.loadFailure)
        assertEquals("Ma wishlist", viewModel.state.value.name)
    }

    @Test
    fun retryingTheLoadOfANewGoal_readsTheExtensionsAgain() = runTest(dispatcher) {
        val viewModel = created()

        viewModel.retryLoad()
        advanceUntilIdle()

        assertEquals(2, goals.setsCalls)
    }

    @Test
    fun chosingAnExtension_keepsItsName_andTheKindCannotChangeWhenEditing() = runTest(dispatcher) {
        val viewModel = created()

        viewModel.selectKind(GoalKind.SET)
        viewModel.selectSet("prismatic-evolutions")
        viewModel.selectDefaultPriority(Priority.LOW)

        val state = viewModel.state.value
        assertEquals(GoalKind.SET, state.kind)
        assertEquals("Prismatic Evolutions", state.setName)
        assertEquals(Priority.LOW, state.defaultPriority)

        val editing = edited()
        editing.selectKind(GoalKind.WISHLIST)
        assertEquals(GoalKind.SET, editing.state.value.kind)
    }

    @Test
    fun theExtensions_areReadWhenTheKindBecomesAnExtension() = runTest(dispatcher) {
        goals.setsResult = SetOptionsResult.Failed(RequestFailure.NETWORK)
        val viewModel = created()
        goals.setsResult = SetOptionsResult.Success(setOptions)

        viewModel.selectKind(GoalKind.SET)
        advanceUntilIdle()

        assertEquals(setOptions, viewModel.state.value.sets)
        // Already read: switching again does not ask again.
        viewModel.selectKind(GoalKind.CUSTOM)
        viewModel.selectKind(GoalKind.SET)
        advanceUntilIdle()
        assertEquals(2, goals.setsCalls)
    }

    @Test
    fun addingACard_addsAWantedCardWithoutAnyPossession() = runTest(dispatcher) {
        val viewModel = created()

        viewModel.addCard(eevee)

        val added = viewModel.state.value.targets.single()
        assertEquals(eevee, added.card)
        assertEquals("1", added.quantityText)
        assertEquals(Priority.MEDIUM, added.priority)
        // Ownership is unknown until the server has read it: it is not shown as "not owned".
        assertNull(added.owned)
    }

    @Test
    fun aCardAddedTwice_isRefusedAndNamed_notMergedNorCounted() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.addCard(eevee)
        viewModel.onQuantityChange("eevee", "3")

        viewModel.addCard(eevee)

        val state = viewModel.state.value
        assertEquals(eevee, state.duplicate)
        assertEquals(1, state.targets.size)
        assertEquals("3", state.targets.single().quantityText)
        // Adding another card clears the notice.
        viewModel.addCard(pikachu)
        assertNull(viewModel.state.value.duplicate)
    }

    @Test
    fun theQuantityAndThePriority_areEditedPerCard_andACardCanBeRemoved() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.addCard(eevee)
        viewModel.addCard(pikachu)

        viewModel.onQuantityChange("eevee", "4")
        viewModel.onPriorityChange("eevee", Priority.LOW)
        viewModel.removeTarget("pikachu")

        val state = viewModel.state.value
        assertEquals(listOf("eevee"), state.targets.map { it.card.id })
        assertEquals("4", state.targets.single().quantityText)
        assertEquals(Priority.LOW, state.targets.single().priority)
    }

    @Test
    fun aValidNewGoal_isSentOnce_andOnlyTheServerConfirmationEndsTheForm() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.onNameChange("  Ma wishlist ")
        viewModel.addCard(eevee)
        viewModel.onQuantityChange("eevee", " 3 ")
        viewModel.onPriorityChange("eevee", Priority.HIGH)
        goals.holdSave()

        viewModel.save()
        advanceUntilIdle()
        viewModel.save()
        advanceUntilIdle()

        // Waiting for the server: not saved yet, and a second tap sent nothing.
        assertTrue(viewModel.state.value.isSaving)
        assertFalse(viewModel.state.value.saved)
        assertEquals(1, goals.created.size)

        goals.answerSave(SaveGoalResult.Saved(goal()))
        advanceUntilIdle()

        assertTrue(viewModel.state.value.saved)
        assertFalse(viewModel.state.value.isSaving)
        val sent = goals.created.single()
        assertEquals(GoalKind.WISHLIST, sent.kind)
        assertEquals(listOf(TargetInput("eevee", 3, Priority.HIGH)), sent.targets)
        // Once saved, another tap does nothing.
        viewModel.save()
        advanceUntilIdle()
        assertEquals(1, goals.created.size)
    }

    @Test
    fun anExtensionGoal_sendsItsExtensionAndDefaultPriority() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.onNameChange("Compléter 151")
        viewModel.selectKind(GoalKind.SET)
        viewModel.selectSet("151")
        viewModel.selectDefaultPriority(Priority.LOW)

        viewModel.save()
        advanceUntilIdle()

        val sent = goals.created.single()
        assertEquals(GoalKind.SET, sent.kind)
        assertEquals("151", sent.setId)
        assertEquals(Priority.LOW, sent.defaultPriority)
        assertTrue(sent.targets.isEmpty())
    }

    @Test
    fun anObjectiveWithoutCards_isValid() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.onNameChange("Vide")

        viewModel.save()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.saved)
        assertTrue(goals.created.single().targets.isEmpty())
    }

    @Test
    fun invalidValues_areFlagged_andNothingIsSent() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.selectKind(GoalKind.SET)
        viewModel.addCard(eevee)
        viewModel.onQuantityChange("eevee", "0")

        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.state.value
        // The screen goes to the first field to fix each time a save is refused.
        assertEquals(1, state.refusedSaves)
        assertEquals(NameError.REQUIRED, state.nameError)
        assertEquals(SetError.REQUIRED, state.setError)
        assertEquals(
            TargetError.Quantity(QuantityError.NOT_POSITIVE),
            state.targets.single().error
        )
        assertTrue(goals.created.isEmpty())
        assertFalse(state.saved)
    }

    @Test
    fun everyKindOfInvalidQuantity_isFlagged() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.onNameChange("n")
        viewModel.addCard(eevee)
        val expected = mapOf(
            "" to QuantityError.REQUIRED,
            "1.5" to QuantityError.NOT_INTEGER,
            "abc" to QuantityError.NOT_INTEGER,
            "-3" to QuantityError.NOT_POSITIVE,
            "99999999999" to QuantityError.TOO_LARGE
        )

        expected.forEach { (text, error) ->
            viewModel.onQuantityChange("eevee", text)
            viewModel.save()
            advanceUntilIdle()
            assertEquals(TargetError.Quantity(error), viewModel.state.value.targets.single().error)
        }

        assertTrue(goals.created.isEmpty())
        viewModel.onQuantityChange("eevee", "2147483647")
        viewModel.save()
        advanceUntilIdle()
        assertEquals(2_147_483_647, goals.created.single().targets.single().quantity)
    }

    @Test
    fun aTooLongName_isFlagged() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.onNameChange("a".repeat(101))

        viewModel.save()

        assertEquals(NameError.TOO_LONG, viewModel.state.value.nameError)
        viewModel.onNameChange("ok")
        assertNull(viewModel.state.value.nameError)
    }

    @Test
    fun aRefusal_keepsEveryFieldAndFlagsTheCardsTheServerNamed() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.onNameChange("Ma wishlist")
        viewModel.addCard(eevee)
        viewModel.addCard(pikachu)
        viewModel.onQuantityChange("eevee", "5")
        goals.saveResult = SaveGoalResult.Rejected(
            GoalRejection(
                name = NameError.TOO_LONG,
                set = SetError.NOT_FOUND,
                targets = mapOf("pikachu" to TargetError.CardNotFound)
            )
        )

        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("Ma wishlist", state.name)
        assertEquals(NameError.TOO_LONG, state.nameError)
        assertEquals(SetError.NOT_FOUND, state.setError)
        assertEquals("5", state.targets[0].quantityText)
        assertNull(state.targets[0].error)
        assertEquals(TargetError.CardNotFound, state.targets[1].error)
        assertFalse(state.saved)
        assertFalse(state.isSaving)
    }

    @Test
    fun aFailure_keepsTheInput_showsNoSuccess_andACorrectedRetryWorks() = runTest(dispatcher) {
        val viewModel = created()
        viewModel.onNameChange("Ma wishlist")
        viewModel.addCard(eevee)
        viewModel.onQuantityChange("eevee", "5")
        goals.saveResult = SaveGoalResult.Failed(RequestFailure.NETWORK)

        viewModel.save()
        advanceUntilIdle()

        var state = viewModel.state.value
        assertEquals(RequestFailure.NETWORK, state.saveFailure)
        assertFalse(state.saved)
        assertFalse(state.isSaving)
        assertEquals("Ma wishlist", state.name)
        assertEquals("5", state.targets.single().quantityText)

        goals.saveResult = SaveGoalResult.Saved(goal())
        viewModel.save()
        advanceUntilIdle()

        state = viewModel.state.value
        assertTrue(state.saved)
        assertNull(state.saveFailure)
        assertEquals(2, goals.created.size)
    }

    @Test
    fun editing_sendsTheNameAndAllTheCards_andKeepsTheKind() = runTest(dispatcher) {
        val viewModel = edited()
        viewModel.onNameChange("Renamed")
        viewModel.onQuantityChange("eevee", "6")

        viewModel.save()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.saved)
        val (id, name, targets) = goals.updated.single()
        assertEquals("g9", id)
        assertEquals("Renamed", name)
        assertEquals(
            listOf(
                TargetInput("eevee", 6, Priority.LOW),
                TargetInput("charizard", 1, Priority.HIGH)
            ),
            targets
        )
        assertTrue(goals.created.isEmpty())
    }

    @Test
    fun savingAGoalThatIsGone_isNotFound() = runTest(dispatcher) {
        val viewModel = edited()
        goals.saveResult = SaveGoalResult.NotFound

        viewModel.save()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.notFound)
        assertFalse(viewModel.state.value.saved)
    }

    @Test
    fun savingWhileTheGoalLoads_isIgnored() = runTest(dispatcher) {
        val viewModel = GoalEditorViewModel(goals)
        viewModel.start("g9")

        viewModel.save()
        advanceUntilIdle()

        assertTrue(goals.updated.isEmpty())
    }
}
