package ca.cstjean.pokeledger.ui.addcard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import ca.cstjean.pokeledger.ui.common.finishChipTag
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en")
class AddCardScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val eevee = card()
    private val calls = mutableListOf<String>()
    private val actions = AddCardActions(
        onBack = { calls += "back" },
        // The screens are driven by a fixed state here: the empty text a controlled field reports
        // when it is not updated is not a user action.
        onQueryChange = { if (it.isNotEmpty()) calls += "query $it" },
        onSearch = { calls += "search" },
        onLoadMore = { calls += "more" },
        onSelectCard = { calls += "select ${it.id}" },
        onOpenManual = { calls += "manual" },
        onSelectFinish = { calls += "finish ${it.apiValue}" },
        onQuantityChange = { calls += "quantity $it" },
        onIncrease = { calls += "plus" },
        onDecrease = { calls += "minus" },
        onConfirm = { calls += "confirm" },
        onManualNameChange = { if (it.isNotEmpty()) calls += "name $it" },
        onManualNumberChange = { if (it.isNotEmpty()) calls += "number $it" },
        onManualRarityChange = { if (it.isNotEmpty()) calls += "rarity $it" },
        onManualCategoryChange = { calls += "category ${it.apiValue}" },
        onSubmitManual = { calls += "submit" }
    )

    private fun show(state: AddCardUiState, dark: Boolean = false) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) { AddCardScreen(state = state, actions = actions) }
        }
    }

    private fun hasError(message: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.Error, message)

    // --- Search ---

    @Test
    fun search_listsTheCatalogCards_andChoosingOneCallsTheAction() {
        show(AddCardUiState(cards = listOf(eevee, card("local", "Mine", isLocal = true))))

        composeRule.onNodeWithText("Ajouter une carte").assertIsDisplayed()
        composeRule.onNodeWithText("Eevee").assertIsDisplayed()
        composeRule.onNodeWithTag(AddCardTags.card("eevee")).performScrollTo().performClick()

        assertEquals(listOf("select eevee"), calls)
    }

    @Test
    fun manual_verificationExpired_requiresANewVerification() {
        show(
            AddCardUiState(
                step = AddStep.MANUAL,
                manual = ManualUiState(notice = ManualNotice.VERIFICATION_EXPIRED)
            )
        )
        composeRule.onNodeWithText(
            "La vérification a expiré. Vérifiez la carte à nouveau."
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun search_typingAndSubmittingFromTheKeyboard_callTheActions() {
        show(AddCardUiState())

        composeRule.onNodeWithTag(AddCardTags.QUERY).performTextInput("eev")
        composeRule.onNodeWithTag(AddCardTags.QUERY).performImeAction()
        composeRule.onNodeWithTag(AddCardTags.SEARCH).performClick()
        composeRule.onNodeWithTag(AddCardTags.BACK).performClick()

        assertEquals(listOf("query eev", "search", "search", "back"), calls)
    }

    @Test
    fun search_withoutResult_saysSo() {
        show(AddCardUiState())

        composeRule.onNodeWithTag(AddCardTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Aucune carte du catalogue ne correspond à cette recherche.")
            .assertIsDisplayed()
    }

    @Test
    fun search_whileLoading_hidesTheEmptyMessageAndBlocksTheButton() {
        show(AddCardUiState(isSearching = true))

        composeRule.onNodeWithTag(AddCardTags.EMPTY).assertDoesNotExist()
        composeRule.onNodeWithTag(AddCardTags.SEARCH).assertIsNotEnabled()
        composeRule.onNodeWithText("Recherche en cours…").assertIsDisplayed()
    }

    @Test
    fun search_failure_canBeRetried() {
        show(AddCardUiState(searchFailure = RequestFailure.NETWORK))

        composeRule.onNodeWithTag(AddCardTags.SEARCH_FAILURE).assertIsDisplayed()
        composeRule.onNodeWithTag(AddCardTags.SEARCH_RETRY).performClick()

        assertEquals(listOf("search"), calls)
    }

    @Test
    fun search_offersMoreResultsAndTheFormForAnAbsentCard() {
        show(AddCardUiState(cards = listOf(eevee), hasMore = true))

        composeRule.onNodeWithTag(AddCardTags.MORE).performScrollTo().performClick()
        composeRule.onNodeWithText(
            "Votre carte n'est pas dans la liste?"
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(AddCardTags.MANUAL_OPEN).performScrollTo().performClick()

        assertEquals(listOf("more", "manual"), calls)
    }

    // --- Finish and quantity ---

    private fun details(
        selected: CatalogCard = eevee,
        finish: Finish? = Finish.NORMAL,
        modify: AddCardUiState.() -> AddCardUiState = { this }
    ) = AddCardUiState(
        step = AddStep.DETAILS,
        selected = selected,
        finish = finish,
        quantityText = "2"
    ).modify()

    @Test
    fun details_showTheCardAndOnlyItsAvailableFinishes() {
        show(details(card("charizard", "Charizard ex", listOf(Finish.HOLO)), Finish.HOLO))

        composeRule.onNodeWithText("Ajouter à ma collection").assertIsDisplayed()
        composeRule.onNodeWithText("Charizard ex").assertIsDisplayed()
        composeRule.onNodeWithTag(finishChipTag(Finish.HOLO)).assertIsDisplayed()
        composeRule.onNodeWithTag(finishChipTag(Finish.NORMAL)).assertDoesNotExist()
        composeRule.onNodeWithTag(finishChipTag(Finish.REVERSE)).assertDoesNotExist()
    }

    @Test
    fun details_simpleControlsCallTheActions() {
        show(details())

        composeRule.onNodeWithTag(finishChipTag(Finish.HOLO)).performScrollTo().performClick()
        composeRule.onNodeWithTag(finishChipTag(Finish.REVERSE)).performScrollTo().performClick()
        composeRule.onNodeWithTag(AddCardTags.MINUS).performScrollTo().performClick()
        composeRule.onNodeWithTag(AddCardTags.PLUS).performScrollTo().performClick()
        composeRule.onNodeWithTag(
            AddCardTags.QUANTITY
        ).performScrollTo().performTextReplacement("25")
        composeRule.onNodeWithTag(AddCardTags.QUANTITY).performImeAction()
        composeRule.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().performClick()
        composeRule.onNodeWithTag(AddCardTags.CHANGE_CARD).performScrollTo().performClick()

        assertEquals(
            listOf(
                "finish holo",
                "finish reverse",
                "minus",
                "plus",
                "quantity 25",
                "confirm",
                "confirm",
                "back"
            ),
            calls
        )
    }

    @Test
    fun details_quantityError_isShownUnderTheFieldAndAnnounced() {
        show(details { copy(quantityText = "1.5", quantityError = QuantityError.NOT_INTEGER) })

        val message = "La quantité doit être un nombre entier, sans décimale."
        composeRule.onNodeWithText(message).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(AddCardTags.QUANTITY).assert(hasError(message))
    }

    @Test
    fun details_everyQuantityError_hasItsMessage() {
        val messages = mapOf(
            QuantityError.REQUIRED to "Entrez une quantité.",
            QuantityError.NOT_POSITIVE to "La quantité doit être d'au moins 1.",
            QuantityError.TOO_LARGE to "Cette quantité est trop grande."
        )
        var state by mutableStateOf(details())
        composeRule.setContent { PokeLedgerTheme { AddCardScreen(state, actions) } }
        messages.forEach { (error, message) ->
            state = details { copy(quantityError = error) }
            composeRule.onNodeWithText(message).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun details_whileSending_blocksEveryControl() {
        show(details { copy(isSubmitting = true) })

        composeRule.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag(AddCardTags.PLUS).assertIsNotEnabled()
        composeRule.onNodeWithTag(AddCardTags.MINUS).assertIsNotEnabled()
        composeRule.onNodeWithTag(AddCardTags.CHANGE_CARD).assertIsNotEnabled()
        composeRule.onNodeWithText("Ajout en cours…").assertIsDisplayed()
    }

    @Test
    fun details_failures_haveTheirMessage() {
        val messages = listOf(
            AddFailure.CardNotFound to
                "Cette carte n'existe plus dans le catalogue. Choisissez-en une autre.",
            AddFailure.FinishNotAvailable to "Cette finition n'est pas offerte pour cette carte.",
            AddFailure.Overflow to "Le total dépasserait la quantité maximale possible.",
            AddFailure.Request(RequestFailure.SESSION_EXPIRED) to
                "Votre session a expiré. Reconnectez-vous pour continuer."
        )
        var state by mutableStateOf(details())
        composeRule.setContent { PokeLedgerTheme { AddCardScreen(state, actions) } }
        messages.forEach { (failure, message) ->
            state = details { copy(failure = failure) }
            composeRule.onNodeWithText(message).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun details_aPersonalCard_saysItIsNotValidatedByCardex() {
        show(details(card("mine", "Pikachu des Alpes", isLocal = true)))

        composeRule.onNodeWithText("Carte personnelle").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Cette carte est personnelle : elle n'est pas validée par Cardex et " +
                "n'appartient à aucune extension officielle."
        ).assertIsDisplayed()
    }

    // --- A card the catalog does not have ---

    private fun manual(modify: ManualUiState.() -> ManualUiState = { this }) =
        AddCardUiState(step = AddStep.MANUAL, manual = ManualUiState().modify())

    @Test
    fun manual_isClearlyIdentified_andAsksNoOfficialSet() {
        show(manual())

        composeRule.onNodeWithText("Carte hors catalogue").assertIsDisplayed()
        composeRule.onNodeWithTag(AddCardTags.MANUAL_NOTICE).assertIsDisplayed()
        composeRule.onNodeWithText("Nom de la carte").assertIsDisplayed()
        composeRule.onNodeWithText("Numéro de collection (facultatif)").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Tel qu'imprimé sur la carte, par exemple 133/165"
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Rareté (facultatif)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Extension").assertDoesNotExist()
    }

    @Test
    fun manual_typingAndChoosingACategory_callTheActions() {
        show(manual())

        composeRule.onNodeWithTag(AddCardTags.MANUAL_NAME).performTextInput("Pika")
        composeRule.onNodeWithTag(AddCardTags.MANUAL_NUMBER).performTextInput("1/2")
        composeRule.onNodeWithTag(
            AddCardTags.category(CardCategory.ENERGY)
        ).performScrollTo().performClick()
        composeRule.onNodeWithTag(
            AddCardTags.MANUAL_RARITY
        ).performScrollTo().performTextInput("Rare")
        composeRule.onNodeWithTag(AddCardTags.MANUAL_RARITY).performImeAction()
        composeRule.onNodeWithTag(AddCardTags.MANUAL_SUBMIT).performScrollTo().performClick()

        assertEquals(
            listOf("name Pika", "number 1/2", "category Energy", "rarity Rare", "submit", "submit"),
            calls
        )
    }

    @Test
    fun manual_fieldErrors_areShownUnderTheirField() {
        show(
            manual {
                copy(
                    errors = mapOf(
                        LocalCardField.NAME to LocalCardError.REQUIRED,
                        LocalCardField.COLLECTOR_NUMBER to LocalCardError.TOO_LONG,
                        LocalCardField.RARITY to LocalCardError.INVALID
                    )
                )
            }
        )

        val required = "Le nom de la carte est obligatoire."
        composeRule.onNodeWithText(required).assertIsDisplayed()
        composeRule.onNodeWithTag(AddCardTags.MANUAL_NAME).assert(hasError(required))
        composeRule.onNodeWithText(
            "Trop long : 20 caractères au plus."
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Cette valeur n'est pas acceptée."
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun manual_aFoundCard_isOfferedInsteadOfCreatingOne() {
        show(manual { copy(matches = listOf(eevee), draft = LocalCardDraft(name = "Eevee")) })

        composeRule.onNodeWithTag(AddCardTags.MANUAL_FOUND).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cette carte existe dans le catalogue").assertIsDisplayed()
        composeRule.onNodeWithTag(AddCardTags.match("eevee")).performScrollTo().performClick()

        assertEquals(listOf("select eevee"), calls)
    }

    @Test
    fun manual_anUnavailableCatalog_isNeverSaidToBeAbsent() {
        show(manual { copy(notice = ManualNotice.UNAVAILABLE) })

        composeRule.onNodeWithTag(
            AddCardTags.MANUAL_UNAVAILABLE
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Le catalogue ne répond pas pour le moment : impossible de savoir si cette carte " +
                "y figure. " +
                "Réessayez plus tard."
        ).assertIsDisplayed()
    }

    @Test
    fun manual_anExpiredVerification_andFailures_areAnnounced() {
        show(
            manual {
                copy(notice = ManualNotice.VERIFICATION_EXPIRED, failure = RequestFailure.SERVER)
            }
        )

        composeRule.onNodeWithText("La vérification a expiré. Vérifiez la carte à nouveau.")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(AddCardTags.MANUAL_FAILURE).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun manual_whileChecking_blocksTheForm() {
        show(manual { copy(isChecking = true) })

        composeRule.onNodeWithTag(AddCardTags.MANUAL_SUBMIT).performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag(AddCardTags.MANUAL_NAME).assertIsNotEnabled()
        composeRule.onNodeWithText("Vérification…").assertIsDisplayed()
    }

    @Test
    fun darkTheme_rendersEveryStep() {
        show(details(), dark = true)
        composeRule.onNodeWithText("Confirmer l'ajout").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun details_withoutACard_showsNothingToConfirm() {
        show(AddCardUiState(step = AddStep.DETAILS))

        composeRule.onNodeWithTag(AddCardTags.CONFIRM).assertDoesNotExist()
    }

    @Test
    fun aCardWithoutNumberSetOrRarity_showsOnlyItsNameAndCategory() {
        val bare = card("bare", "Bare").copy(collectorNumber = null, setName = null, rarity = null)
        show(AddCardUiState(cards = listOf(bare)))

        composeRule.onNodeWithText("Bare").assertIsDisplayed()
        composeRule.onNodeWithText("Pokémon").assertIsDisplayed()
    }

    @Test
    fun manual_tooLongNameAndRarity_nameTheirLimit() {
        show(
            manual {
                copy(
                    errors = mapOf(
                        LocalCardField.NAME to LocalCardError.TOO_LONG,
                        LocalCardField.RARITY to LocalCardError.TOO_LONG
                    )
                )
            }
        )

        composeRule.onNodeWithText("Trop long : 100 caractères au plus.").assertIsDisplayed()
        composeRule.onNodeWithText("Trop long : 50 caractères au plus.").performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun manual_aRequiredFieldOtherThanTheName_isShownAsNotAccepted() {
        show(manual { copy(errors = mapOf(LocalCardField.NAME to LocalCardError.INVALID)) })

        composeRule.onNodeWithText("Cette valeur n'est pas acceptée.").assertIsDisplayed()
    }
}
