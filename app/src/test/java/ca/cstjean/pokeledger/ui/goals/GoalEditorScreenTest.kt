package ca.cstjean.pokeledger.ui.goals

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.NameError
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.domain.goals.SetError
import ca.cstjean.pokeledger.domain.goals.TargetError
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en-w411dp-h4000dp")
@Suppress("LargeClass") // One form, every state of it.
class GoalEditorScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val eevee = card("eevee", "Eevee")
    private val pikachu = card("pikachu", "Pikachu")
    private val secretCard = card("charizard", "Charizard ex")

    // The step of the editor a test starts at (P2A26E1-152); null for the first one.
    private var step: GoalEditorStep? = null

    private fun show(
        state: GoalEditorUiState,
        actions: GoalEditorActions = GoalEditorActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) {
                GoalEditorScreen(state = state, actions = actions, startAt = step)
            }
        }
    }

    private fun form(
        targets: List<EditorTarget> = emptyList(),
        change: GoalEditorUiState.() -> GoalEditorUiState = { this }
    ) = GoalEditorUiState(targets = targets).change()

    // --- Opening -----------------------------------------------------------------------------

    @Test
    fun aNewGoal_hasItsTitleAndTheThreeKinds() {
        show(form())

        composeRule.onNodeWithText("Nouvel objectif").assertIsDisplayed()
        GoalKind.entries.forEach {
            composeRule.onNodeWithTag(GoalEditorTags.kind(it)).assertIsDisplayed()
        }
        composeRule.onNodeWithText("Wishlist").assertIsDisplayed()
        composeRule.onNodeWithText("Sélection personnelle").assertIsDisplayed()
    }

    @Test
    fun loadingAnExistingGoal_isAnnouncedUnderTheEditTitle() {
        show(GoalEditorUiState(goalId = "g1", isLoading = true))
        composeRule.onNodeWithTag(GoalEditorTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("Modifier l'objectif").assertIsDisplayed()
    }

    @Test
    fun aMissingGoal_canBeLeft() {
        var back = 0
        show(
            GoalEditorUiState(goalId = "g1", notFound = true),
            GoalEditorActions(onBack = { back++ })
        )

        composeRule.onNodeWithTag(GoalEditorTags.NOT_FOUND).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.BACK).performClick()

        assertEquals(1, back)
    }

    @Test
    fun aLoadError_canBeRetriedOrLeft() {
        var retries = 0
        var back = 0
        show(
            GoalEditorUiState(goalId = "g1", loadFailure = RequestFailure.NETWORK),
            GoalEditorActions(onRetryLoad = { retries++ }, onBack = { back++ })
        )

        composeRule.onNodeWithTag(GoalEditorTags.LOAD_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.RETRY).performClick()
        composeRule.onNodeWithTag(GoalEditorTags.BACK).performClick()

        assertEquals(1, retries)
        assertEquals(1, back)
    }

    @Test
    fun editing_showsTheFixedKindAndExtension_withoutTheKindChoice() {
        show(
            form {
                copy(
                    goalId = "g1",
                    name = "Compléter 151",
                    kind = GoalKind.SET,
                    setId = "151",
                    setName = "151"
                )
            }
        )

        composeRule.onNodeWithText("Extension : 151").assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.kind(GoalKind.CUSTOM)).assertDoesNotExist()
    }

    // --- Header ------------------------------------------------------------------------------

    @Test
    fun theName_andTheKind_reportTheirChanges() {
        var name = ""
        var kind: GoalKind? = null
        show(
            form(),
            GoalEditorActions(onNameChange = { name = it }, onSelectKind = { kind = it })
        )

        // Step 1, the type; « Suivant » goes to the name.
        composeRule.onNodeWithTag(GoalEditorTags.kind(GoalKind.SET)).performClick()
        composeRule.onNodeWithTag(GoalEditorTags.NEXT).performClick()
        composeRule.onNodeWithTag(GoalEditorTags.NAME).performTextInput("Ma wishlist")

        assertEquals("Ma wishlist", name)
        assertEquals(GoalKind.SET, kind)
    }

    @Test
    fun anInvalidName_keepsTheEditorOnTheNameStep() {
        step = GoalEditorStep.DETAILS
        show(form(), GoalEditorActions(onCheckDetails = { false }))

        composeRule.onNodeWithTag(GoalEditorTags.NEXT).performClick()

        composeRule.onNodeWithTag(GoalEditorTags.NAME).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.QUERY).assertDoesNotExist()
    }

    @Test
    fun aStepDone_isReachedAgainByItsCircle() {
        step = GoalEditorStep.CARDS
        show(form())

        composeRule.onNodeWithTag(GoalEditorTags.step(GoalEditorStep.KIND)).performClick()

        composeRule.onNodeWithTag(GoalEditorTags.kind(GoalKind.WISHLIST)).assertIsDisplayed()
    }

    @Test
    fun theFieldErrors_areShownNextToTheirField() {
        step = GoalEditorStep.DETAILS
        show(
            form {
                copy(
                    kind = GoalKind.SET,
                    nameError = NameError.REQUIRED,
                    setError = SetError.REQUIRED
                )
            }
        )

        composeRule.onNodeWithText("Donnez un nom à l'objectif.").assertIsDisplayed()
        composeRule.onNodeWithText("Choisissez une extension.").assertIsDisplayed()
    }

    @Test
    fun anExtensionGoal_offersTheExtensions_theHint_andTheDefaultPriority() {
        step = GoalEditorStep.DETAILS
        var set: String? = null
        var priority: Priority? = null
        show(
            form { copy(kind = GoalKind.SET, sets = setOptions, setId = "151") },
            GoalEditorActions(onSelectSet = {
                set = it
            }, onSelectDefaultPriority = { priority = it })
        )

        composeRule.onNodeWithTag(GoalEditorTags.SET_HINT).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.set("151")).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.set("prismatic-evolutions")).performClick()
        composeRule.onNodeWithTag(GoalEditorTags.defaultPriority(Priority.LOW)).performClick()

        assertEquals("prismatic-evolutions", set)
        assertEquals(Priority.LOW, priority)
    }

    @Test
    fun theExtensionsLoading_isShown() {
        step = GoalEditorStep.DETAILS
        show(form { copy(kind = GoalKind.SET, isLoadingSets = true) })
        composeRule.onNodeWithTag(GoalEditorTags.SET_LOADING).assertIsDisplayed()
    }

    @Test
    fun anExtensionsFailure_canBeRetried() {
        step = GoalEditorStep.DETAILS
        var retries = 0
        show(
            form { copy(kind = GoalKind.SET, setsFailure = RequestFailure.SERVER) },
            GoalEditorActions(onRetrySets = { retries++ })
        )

        composeRule.onNodeWithTag(GoalEditorTags.SET_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.SET_RETRY).performClick()

        assertEquals(1, retries)
    }

    // --- Wanted cards ------------------------------------------------------------------------

    @Test
    fun noCard_saysSo() {
        step = GoalEditorStep.CARDS
        show(form())

        composeRule.onNodeWithTag(GoalEditorTags.TARGETS_EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Aucune carte recherchée pour l'instant.").assertIsDisplayed()
    }

    @Test
    fun aCardNotOwned_isClearlyIdentified_aCardOwnedShowsItsStock() {
        step = GoalEditorStep.CARDS
        show(
            form(
                listOf(
                    EditorTarget(eevee, owned = 0),
                    EditorTarget(pikachu, "3", Priority.LOW, owned = 2)
                )
            )
        )

        composeRule.onNodeWithTag(GoalEditorTags.status("eevee")).assertIsDisplayed()
        composeRule.onNodeWithText("Non possédée").assertIsDisplayed()
        composeRule.onNodeWithText("Possédée : 2").assertIsDisplayed()
    }

    @Test
    fun aCardJustPicked_doesNotPretendToBeNotOwned() {
        step = GoalEditorStep.CARDS
        show(form(listOf(EditorTarget(eevee))))

        composeRule.onNodeWithText("Possession vérifiée après l'enregistrement").assertIsDisplayed()
        composeRule.onNodeWithText("Non possédée").assertDoesNotExist()
        composeRule.onNodeWithTag(GoalEditorTags.BASE_PROGRESS).assertDoesNotExist()
    }

    @Test
    fun secretCards_haveTheirOwnSectionAndCount_apartFromTheBaseSet() {
        step = GoalEditorStep.CARDS
        show(
            form(
                listOf(
                    EditorTarget(eevee, "1", owned = 1),
                    EditorTarget(pikachu, "2", owned = 0),
                    EditorTarget(secretCard, "1", owned = 0, isSecret = true)
                )
            )
        )

        composeRule.onNodeWithTag(GoalEditorTags.BASE_PROGRESS).assertIsDisplayed()
        composeRule.onNodeWithText("Acquises : 1 sur 2").assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.SECRET_SECTION).assertIsDisplayed()
        composeRule.onNodeWithText("Cartes secrètes").assertIsDisplayed()
        composeRule.onNodeWithText("Acquises : 0 sur 1").assertIsDisplayed()
    }

    @Test
    fun withoutSecretCards_thereIsNoSecretSection() {
        step = GoalEditorStep.CARDS
        show(form(listOf(EditorTarget(eevee, owned = 0))))

        composeRule.onNodeWithTag(GoalEditorTags.SECRET_SECTION).assertDoesNotExist()
    }

    @Test
    fun aQuantityThatIsNotANumber_countsAsOneInTheProgress() {
        step = GoalEditorStep.CARDS
        show(form(listOf(EditorTarget(eevee, "abc", owned = 1))))

        composeRule.onNodeWithText("Acquises : 1 sur 1").assertIsDisplayed()
    }

    @Test
    fun everyCardError_isExplained() {
        step = GoalEditorStep.CARDS
        show(
            form(
                listOf(
                    EditorTarget(
                        eevee,
                        "0",
                        error = TargetError.Quantity(QuantityError.NOT_POSITIVE)
                    ),
                    EditorTarget(pikachu, "1", error = TargetError.Duplicate),
                    EditorTarget(secretCard, "1", error = TargetError.CardNotFound),
                    EditorTarget(card("mew", "Mew"), "1", error = TargetError.InvalidPriority)
                )
            )
        )

        composeRule.onNodeWithText("La quantité doit être d'au moins 1.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Cette carte est déjà dans l'objectif.").assertIsDisplayed()
        composeRule.onNodeWithText("Cette carte n'existe plus. Retirez-la.").assertIsDisplayed()
        composeRule.onNodeWithText("Choisissez Haute, Moyenne ou Basse.").assertIsDisplayed()
    }

    @Test
    fun theQuantity_thePriority_andTheRemoval_reportTheirCard() {
        step = GoalEditorStep.CARDS
        var quantity: Pair<String, String>? = null
        var priority: Pair<String, Priority>? = null
        var removed: String? = null
        show(
            form(listOf(EditorTarget(eevee, "1"))),
            GoalEditorActions(
                onQuantityChange = { id, text -> quantity = id to text },
                onPriorityChange = { id, value -> priority = id to value },
                onRemove = { removed = it }
            )
        )

        composeRule.onNodeWithTag(GoalEditorTags.quantity("eevee")).performTextInput("5")
        composeRule.onNodeWithTag(GoalEditorTags.priority("eevee", Priority.HIGH)).performClick()
        composeRule.onNodeWithTag(GoalEditorTags.remove("eevee")).performClick()

        assertEquals("eevee", quantity?.first)
        assertEquals("eevee" to Priority.HIGH, priority)
        assertEquals("eevee", removed)
    }

    // --- Search ------------------------------------------------------------------------------

    @Test
    fun searching_reportsTheQuery_andTheResultsCanBeAdded() {
        step = GoalEditorStep.CARDS
        var query = ""
        var searches = 0
        var added: String? = null
        show(
            form { copy(query = "e", results = listOf(eevee, pikachu), searched = true) },
            GoalEditorActions(
                onQueryChange = { query = it },
                onSearch = { searches++ },
                onAddCard = { added = it.id }
            )
        )

        composeRule.onNodeWithTag(GoalEditorTags.QUERY).performTextInput("v")
        composeRule.onNodeWithTag(GoalEditorTags.SEARCH).performClick()
        composeRule.onNodeWithTag(GoalEditorTags.add("pikachu")).performClick()

        // The state is fixed here, so the cursor sits before the "e": only the typed letter matters.
        assertTrue(query.contains("v"))
        assertEquals(1, searches)
        assertEquals("pikachu", added)
    }

    @Test
    fun aCardAlreadyInTheGoal_isMarked_andAddingItAgainIsNamedAsADuplicate() {
        step = GoalEditorStep.CARDS
        show(
            form(listOf(EditorTarget(eevee))) {
                copy(results = listOf(eevee), searched = true, duplicate = eevee)
            }
        )

        composeRule.onNodeWithText("Déjà ajoutée").assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.DUPLICATE).assertIsDisplayed()
        composeRule.onNodeWithText(
            "« Eevee » est déjà dans l'objectif. Augmentez plutôt sa quantité cible."
        ).assertIsDisplayed()
    }

    @Test
    fun nothingFound_isSaidExplicitly() {
        step = GoalEditorStep.CARDS
        show(form { copy(searched = true) })
        composeRule.onNodeWithTag(GoalEditorTags.SEARCH_EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Aucune carte trouvée.").assertIsDisplayed()
    }

    @Test
    fun aSearchError_canBeRetried() {
        step = GoalEditorStep.CARDS
        var searches = 0
        show(
            form { copy(searched = true, searchFailure = RequestFailure.NETWORK) },
            GoalEditorActions(onSearch = { searches++ })
        )

        composeRule.onNodeWithTag(GoalEditorTags.SEARCH_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.SEARCH_EMPTY).assertDoesNotExist()
        composeRule.onNodeWithTag(GoalEditorTags.SEARCH_RETRY).performClick()

        assertEquals(1, searches)
    }

    @Test
    fun moreResults_canBeLoaded() {
        step = GoalEditorStep.CARDS
        var more = 0
        show(
            form { copy(results = listOf(eevee), searched = true, hasMore = true) },
            GoalEditorActions(onLoadMore = { more++ })
        )

        composeRule.onNodeWithTag(GoalEditorTags.MORE).performClick()

        assertEquals(1, more)
    }

    // --- Saving ------------------------------------------------------------------------------

    @Test
    fun saving_isRequestedByTheButton() {
        step = GoalEditorStep.CARDS
        var saves = 0
        show(form(), GoalEditorActions(onSave = { saves++ }))

        composeRule.onNodeWithTag(GoalEditorTags.SAVE).performClick()

        assertEquals(1, saves)
    }

    @Test
    fun whileSaving_theButtonIsBusy_andNoSuccessIsShown() {
        step = GoalEditorStep.CARDS
        show(form { copy(isSaving = true) })

        composeRule.onNodeWithTag(GoalEditorTags.SAVE).assertIsNotEnabled()
        composeRule.onNodeWithText("Enregistrement…").assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.SAVE_ERROR).assertDoesNotExist()
    }

    @Test
    fun aSaveError_isShown_withTheTypedValuesStillThere() {
        step = GoalEditorStep.CARDS
        show(
            form(listOf(EditorTarget(eevee, "7"))) {
                copy(name = "Ma wishlist", saveFailure = RequestFailure.NETWORK)
            }
        )

        composeRule.onNodeWithTag(GoalEditorTags.SAVE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithText("7").assertIsDisplayed()
        composeRule.onNodeWithTag(GoalEditorTags.SAVE).assertIsDisplayed()
    }

    @Test
    fun theScreen_rendersInTheDarkTheme() {
        step = GoalEditorStep.CARDS
        show(form(listOf(EditorTarget(eevee, owned = 1))), dark = true)

        composeRule.onNodeWithTag(GoalEditorTags.target("eevee")).assertIsDisplayed()
    }

    @Test
    fun aRefusedSave_putsTheCursorInTheNameField_whenTheNameIsMissing() {
        composeRule.setContent {
            var state by remember { mutableStateOf(form()) }
            PokeLedgerTheme {
                GoalEditorScreen(
                    startAt = GoalEditorStep.CARDS,
                    state = state,
                    actions = GoalEditorActions(
                        onSave = {
                            state =
                                state.copy(nameError = NameError.REQUIRED, refusedSaves = 1)
                        }
                    )
                )
            }
        }

        composeRule.onNodeWithTag(GoalEditorTags.NAME).assertDoesNotExist()
        composeRule.onNodeWithTag(GoalEditorTags.SAVE).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(GoalEditorTags.NAME).assertIsFocused()
    }

    @Test
    fun aRefusedSave_goesToTheQuantityFieldOfTheCardToFix() {
        composeRule.setContent {
            var state by remember {
                mutableStateOf(
                    form(
                        listOf(EditorTarget(eevee), EditorTarget(pikachu))
                    ).copy(name = "Mon objectif")
                )
            }
            PokeLedgerTheme {
                GoalEditorScreen(
                    startAt = GoalEditorStep.CARDS,
                    state = state,
                    actions = GoalEditorActions(
                        onSave = {
                            state = state.copy(
                                targets = state.targets.map {
                                    if (it.card.id == "pikachu") {
                                        it.copy(
                                            error = TargetError.Quantity(QuantityError.NOT_POSITIVE)
                                        )
                                    } else {
                                        it
                                    }
                                },
                                refusedSaves = 1
                            )
                        }
                    )
                )
            }
        }

        composeRule.onNodeWithTag(GoalEditorTags.SAVE).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(GoalEditorTags.quantity("pikachu")).assertIsFocused()
    }

    @Test
    fun theRowOfACard_isFoundInTheListOfTheForm() {
        val base = EditorTarget(eevee, owned = 1)
        val other = EditorTarget(pikachu, owned = 2)
        val secret = EditorTarget(secretCard, isSecret = true, owned = 0)
        val state = form(listOf(base, other, secret))

        // header, « Cartes voulues », « x sur y », then the rows; the secret title and count come after them.
        assertEquals(3, targetItemIndex(state, "eevee"))
        assertEquals(4, targetItemIndex(state, "pikachu"))
        assertEquals(7, targetItemIndex(state, "charizard"))
        // Nothing read yet: no count line.
        assertEquals(2, targetItemIndex(form(listOf(EditorTarget(eevee))), "eevee"))
    }
}
