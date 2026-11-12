package ca.cstjean.pokeledger.ui.binders

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.binders.BinderNameError
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
// English device on purpose: the app ships French only, whatever the phone language.
@Config(qualifiers = "en-w411dp-h2000dp")
class BindersScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val family = summary("b1", "Famille Évoli", count = 6)
    private val trade = summary("b2", "À échanger", count = 0)
    private val single = summary("b3", "Un seul", count = 1)

    private fun show(
        state: BindersUiState,
        actions: BindersActions = BindersActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) { BindersScreen(state = state, actions = actions) }
        }
    }

    @Test
    fun loading_isAnnounced() {
        show(BindersUiState(isLoading = true))

        composeRule.onNodeWithTag(BindersTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("Chargement des classeurs…").assertIsDisplayed()
    }

    @Test
    fun empty_invitesToCreateABinder_andSaysQuantitiesDoNotChange() {
        var created = 0
        show(BindersUiState(isLoading = false), BindersActions(onNew = { created++ }))

        composeRule.onNodeWithTag(BindersTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Aucun classeur").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Créez un classeur pour organiser vos cartes. Un classeur ne change pas vos " +
                "quantités : une carte peut être dans plusieurs classeurs."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(BindersTags.NEW).performClick()
        assertEquals(1, created)
    }

    @Test
    fun anError_isNotTheEmptyState_andCanBeRetried() {
        var retries = 0
        show(
            BindersUiState(isLoading = false, failure = RequestFailure.NETWORK),
            BindersActions(onRetry = { retries++ })
        )

        composeRule.onNodeWithTag(BindersTags.ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(BindersTags.RETRY).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun theBinders_showTheirNameAndHowManyCards() {
        show(
            BindersUiState(binders = listOf(family, trade, single), isLoading = false),
            dark = true
        )

        composeRule.onNodeWithText("Famille Évoli").assertIsDisplayed()
        composeRule.onNodeWithText("6 cartes").assertIsDisplayed()
        composeRule.onNodeWithText("0 cartes").assertIsDisplayed()
        composeRule.onNodeWithText("1 carte").assertIsDisplayed()
    }

    @Test
    fun aFailureWithBindersOnScreen_isShownUnderTheList() {
        show(
            BindersUiState(
                binders = listOf(family),
                isLoading = false,
                failure = RequestFailure.SERVER
            )
        )

        composeRule.onNodeWithTag(BindersTags.LIST_ERROR).assertIsDisplayed()
        composeRule.onNodeWithText("Famille Évoli").assertIsDisplayed()
    }

    @Test
    fun theActionsOfABinder_reachTheirCallbacks() {
        val calls = mutableListOf<String>()
        show(
            BindersUiState(binders = listOf(family), isLoading = false),
            BindersActions(
                onOpen = { calls += "open ${it.id}" },
                onRename = { calls += "rename ${it.id}" },
                onAskDelete = { calls += "delete ${it.id}" }
            )
        )

        composeRule.onNodeWithTag(BindersTags.item("b1")).performClick()
        composeRule.onNodeWithTag(BindersTags.menu("b1")).performClick()
        composeRule.onNodeWithTag(BindersTags.rename("b1")).performClick()
        composeRule.onNodeWithTag(BindersTags.menu("b1")).performClick()
        composeRule.onNodeWithTag(BindersTags.delete("b1")).performClick()

        assertEquals(listOf("open b1", "rename b1", "delete b1"), calls)
    }

    @Test
    fun aNotice_isShownOnceTheServerConfirmed() {
        show(
            BindersUiState(
                binders = listOf(family),
                isLoading = false,
                notice = BindersNotice.DELETED
            )
        )

        composeRule.onNodeWithTag(BindersTags.NOTICE).assertIsDisplayed()
        composeRule.onNodeWithText("Classeur supprimé. Vos cartes sont toujours dans l'inventaire.")
            .assertIsDisplayed()
    }

    @Test
    fun theCreatedAndRenamedNotices_haveTheirOwnText() {
        assertEquals(R.string.binders_notice_created, noticeMessage(BindersNotice.CREATED))
        assertEquals(R.string.binders_notice_renamed, noticeMessage(BindersNotice.RENAMED))
        show(BindersUiState(isLoading = false, notice = BindersNotice.CREATED))

        composeRule.onNodeWithText("Classeur créé.").assertIsDisplayed()
    }

    @Test
    fun theCreateForm_keepsWhatIsTyped_andReportsAnError() {
        var typed = ""
        var saved = 0
        var cancelled = 0
        show(
            BindersUiState(
                isLoading = false,
                form = BinderForm(name = "x", error = BinderNameError.TOO_LONG)
            ),
            BindersActions(
                onNameChange = { typed = it },
                onSave = { saved++ },
                onCancelForm = { cancelled++ }
            )
        )

        composeRule.onNodeWithTag(BindersTags.FORM).assertIsDisplayed()
        composeRule.onNodeWithText("Nouveau classeur").assertIsDisplayed()
        composeRule.onNodeWithText("Ce nom est trop long.").assertIsDisplayed()
        composeRule.onNodeWithTag(BindersTags.FORM_NAME).performTextInput("y")
        composeRule.onNodeWithTag(BindersTags.FORM_SAVE).performClick()
        composeRule.onNodeWithTag(BindersTags.FORM_CANCEL).performClick()

        assertEquals("yx", typed)
        assertEquals(1, saved)
        assertEquals(1, cancelled)
    }

    @Test
    fun theRenameForm_hasItsOwnTitle_andShowsANetworkFailureWithoutLosingTheName() {
        show(
            BindersUiState(
                isLoading = false,
                form = BinderForm(
                    binderId = "b1",
                    name = "Famille Évoli",
                    failure = RequestFailure.NETWORK
                )
            )
        )

        composeRule.onNodeWithText("Renommer le classeur").assertIsDisplayed()
        composeRule.onNodeWithText("Famille Évoli").assertIsDisplayed()
        composeRule.onNodeWithTag(BindersTags.FORM_ERROR).assertIsDisplayed()
    }

    @Test
    fun aNameRequiredError_hasItsMessage_andASavingFormCannotBeSentAgain() {
        show(
            BindersUiState(
                isLoading = false,
                form = BinderForm(error = BinderNameError.REQUIRED, isSaving = true)
            )
        )

        composeRule.onNodeWithText("Donnez un nom au classeur.").assertIsDisplayed()
        composeRule.onNodeWithTag(BindersTags.FORM_SAVE).assertIsNotEnabled()
        composeRule.onNodeWithTag(BindersTags.FORM_CANCEL).assertIsNotEnabled()
        composeRule.onNodeWithText("Enregistrement…").assertIsDisplayed()
    }

    @Test
    fun deleting_asksFirst_andSaysThatTheCardsStayInTheInventory() {
        var confirmed = 0
        var cancelled = 0
        show(
            BindersUiState(
                binders = listOf(family),
                isLoading = false,
                pendingDelete = family,
                deleteFailure = RequestFailure.SERVER
            ),
            BindersActions(
                onConfirmDelete = { confirmed++ },
                onCancelDelete = { cancelled++ }
            )
        )

        composeRule.onNodeWithTag(BindersTags.DELETE_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithText("Supprimer ce classeur?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "« Famille Évoli » sera supprimé. Vos cartes restent dans votre inventaire : " +
                "seule l'organisation du classeur disparaît."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(BindersTags.DELETE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(BindersTags.DELETE_CONFIRM).performClick()
        composeRule.onNodeWithTag(BindersTags.DELETE_CANCEL).performClick()

        assertEquals(1, confirmed)
        assertEquals(1, cancelled)
    }

    @Test
    fun aDeletionInProgress_cannotBeConfirmedTwiceNorCancelled() {
        show(
            BindersUiState(
                binders = listOf(family),
                isLoading = false,
                pendingDelete = family,
                isDeleting = true
            )
        )

        composeRule.onNodeWithTag(BindersTags.DELETE_CONFIRM).assertIsNotEnabled()
        composeRule.onNodeWithTag(BindersTags.DELETE_CANCEL).assertIsNotEnabled()
        composeRule.onNodeWithText("Suppression…").assertIsDisplayed()
    }

    @Test
    fun theMessages_existForBothNameErrors() {
        assertEquals(
            listOf(R.string.binders_name_required, R.string.binders_name_too_long),
            BinderNameError.entries.map { nameErrorMessage(it) }
        )
    }
}
