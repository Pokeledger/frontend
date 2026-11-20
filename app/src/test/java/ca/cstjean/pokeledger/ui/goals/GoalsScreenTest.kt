package ca.cstjean.pokeledger.ui.goals

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.GoalKind
import ca.cstjean.pokeledger.domain.goals.GoalProgress
import ca.cstjean.pokeledger.domain.goals.GoalSummary
import ca.cstjean.pokeledger.domain.goals.MissingCard
import ca.cstjean.pokeledger.domain.goals.Priority
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h2000dp")
class GoalsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val wishlist = summary("g1", "Ma wishlist", count = 3)
    private val set =
        summary("g2", "Compléter 151", GoalKind.SET, setName = "151", count = 7, completed = 5)

    private fun show(
        state: GoalsUiState,
        actions: GoalsActions = GoalsActions(),
        dark: Boolean = false
    ) {
        composeRule.setContent {
            PokeLedgerTheme(darkTheme = dark) { GoalsScreen(state = state, actions = actions) }
        }
    }

    @Test
    fun staleAndUnavailableGoalCardsHaveTheirOwnWarningAndRetry() {
        var retried: String? = null
        var state by mutableStateOf(
            GoalsUiState(
                goals = listOf(wishlist),
                isLoading = false,
                details = mapOf("g1" to goal(targets = listOf(target(card())))),
                detailFailures = mapOf("g1" to RequestFailure.NETWORK)
            )
        )
        composeRule.setContent {
            PokeLedgerTheme {
                GoalsScreen(state, GoalsActions(onRetryDetail = { retried = it }))
            }
        }
        composeRule.onNodeWithText(
            "Les cartes affichées datent de la dernière lecture réussie."
        ).assertExists()
        composeRule.onNodeWithTag("goals_detail_retry_g1").performClick()
        assertEquals("g1", retried)
        state = state.copy(loadingDetails = setOf("g1"))
        composeRule.onNodeWithTag("goals_detail_loading_g1", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("goals_detail_retry_g1").assertDoesNotExist()
        state = state.copy(details = emptyMap(), loadingDetails = emptySet())
        composeRule.onNodeWithText(
            "Impossible de charger les cartes de cet objectif."
        ).assertExists()
        state = state.copy(detailFailures = emptyMap())
        composeRule.onNodeWithTag("goals_detail_warning_g1").assertDoesNotExist()
    }

    @Test
    fun aSetGoalShowsSecretCardsInTheirOwnStrip() {
        val secret = card("secret", "Secret")
        show(
            GoalsUiState(
                goals = listOf(set),
                isLoading = false,
                details = mapOf(
                    "g2" to goal(
                        kind = GoalKind.SET,
                        targets = listOf(
                            target(card()),
                            target(secret, isSecret = true)
                        )
                    )
                )
            )
        )
        composeRule.onNodeWithTag(GoalsTags.stripCard("g2", "eevee")).assertExists()
        composeRule.onNodeWithTag(GoalsTags.stripCard("g2", "secret")).assertDoesNotExist()
        composeRule.onNodeWithTag(GoalsTags.stripCard("g2-secrets", "secret")).assertExists()
    }

    @Test
    fun loading_isAnnounced() {
        show(GoalsUiState(isLoading = true))

        composeRule.onNodeWithTag(GoalsTags.LOADING).assertIsDisplayed()
        composeRule.onNodeWithText("Chargement des objectifs…").assertIsDisplayed()
    }

    @Test
    fun empty_invitesToCreateAGoal_andSaysTheInventoryIsUnchanged() {
        show(GoalsUiState(isLoading = false))

        composeRule.onNodeWithTag(GoalsTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Aucun objectif").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Créez une wishlist ou un objectif pour planifier vos acquisitions. " +
                "Ajouter une carte recherchée ne change pas votre inventaire."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.CREATE).assertIsDisplayed()
    }

    @Test
    fun anError_isNotTheEmptyState_andCanBeRetried() {
        var retries = 0
        show(
            GoalsUiState(isLoading = false, failure = RequestFailure.NETWORK),
            GoalsActions(onRetry = { retries++ })
        )

        composeRule.onNodeWithTag(GoalsTags.ERROR).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Impossible de joindre le serveur. Vérifiez votre connexion et réessayez."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.RETRY).performClick()

        assertEquals(1, retries)
        composeRule.onNodeWithTag(GoalsTags.EMPTY).assertDoesNotExist()
    }

    @Test
    fun theGoals_areListedWithTheirKindExtensionAndProgress() {
        val empty = summary("g3", "Vide", GoalKind.CUSTOM, count = 0)
        show(GoalsUiState(goals = listOf(wishlist, set, empty), isLoading = false))

        composeRule.onNodeWithTag(GoalsTags.item("g1")).assertIsDisplayed()
        composeRule.onNodeWithText("Ma wishlist").assertIsDisplayed()
        composeRule.onNodeWithText("Wishlist · 0 carte sur 3").assertIsDisplayed()
        composeRule.onNodeWithTag(
            GoalsTags.percent("g1"),
            useUnmergedTree = true
        ).assertTextEquals("0 %")
        composeRule.onNodeWithText("Extension 151 · 5 cartes sur 7").assertIsDisplayed()
        composeRule.onNodeWithTag(
            GoalsTags.percent("g2"),
            useUnmergedTree = true
        ).assertTextEquals("71 %")
        // RM-GOL-07: an empty goal has nothing to complete, so no percentage.
        composeRule.onNodeWithText("Sélection personnelle · aucune carte").assertIsDisplayed()
        composeRule.onNodeWithTag(
            GoalsTags.percent("g3"),
            useUnmergedTree = true
        ).assertTextEquals("—")
    }

    @Test
    fun theStripOfAGoal_showsItsMissingCards_thenItsAcquiredOnes() {
        val umbreon = card("sv8pt5-60", "Umbreon")
        val detail = goal(
            id = "g1",
            targets = listOf(
                target(umbreon, quantity = 1, owned = 0),
                target(card(), quantity = 1, owned = 1)
            )
        )
        show(
            GoalsUiState(
                goals = listOf(wishlist),
                isLoading = false,
                details = mapOf("g1" to detail)
            )
        )

        composeRule.onNodeWithText("Manquantes 1").assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.stripCard("g1", "sv8pt5-60")).assertExists()
        composeRule.onNodeWithTag(GoalsTags.stripCard("g1", "eevee")).assertDoesNotExist()

        composeRule.onNodeWithTag(GoalsTags.showOwned("g1")).performClick()

        composeRule.onNodeWithTag(GoalsTags.stripCard("g1", "eevee")).assertExists()
        composeRule.onNodeWithTag(GoalsTags.stripCard("g1", "sv8pt5-60")).assertDoesNotExist()
    }

    @Test
    fun aGoalNotReadYet_hasNoStrip_andOpensItsPage() {
        var opened: String? = null
        show(
            GoalsUiState(goals = listOf(wishlist), isLoading = false),
            GoalsActions(onOpen = { opened = it.id })
        )

        composeRule.onNodeWithTag(GoalsTags.showMissing("g1")).assertDoesNotExist()
        composeRule.onNodeWithTag(GoalsTags.item("g1")).performClick()
        assertEquals("g1", opened)
    }

    @Test
    fun aFailedRefresh_keepsTheListAndShowsTheError() {
        show(
            GoalsUiState(
                goals = listOf(wishlist),
                isLoading = false,
                failure = RequestFailure.SERVER
            )
        )

        composeRule.onNodeWithTag(GoalsTags.item("g1")).assertIsDisplayed()
        composeRule.onNodeWithText("Une erreur est survenue sur le serveur. Réessayez plus tard.")
            .assertIsDisplayed()
    }

    @Test
    fun theButtons_reportTheirGoal() {
        var created = 0
        var edited: GoalSummary? = null
        var asked: GoalSummary? = null
        show(
            GoalsUiState(goals = listOf(wishlist, set), isLoading = false),
            GoalsActions(
                onCreate = { created++ },
                onEdit = { edited = it },
                onAskDelete = { asked = it }
            )
        )

        composeRule.onNodeWithTag(GoalsTags.CREATE).performClick()
        composeRule.onNodeWithTag(GoalsTags.menu("g2")).performClick()
        composeRule.onNodeWithTag(GoalsTags.edit("g2")).performClick()
        composeRule.onNodeWithTag(GoalsTags.menu("g1")).performClick()
        composeRule.onNodeWithTag(GoalsTags.delete("g1")).performClick()

        assertEquals(1, created)
        assertEquals(set, edited)
        assertEquals(wishlist, asked)
    }

    @Test
    fun theNotices_areShownOnlyWhenGiven() {
        show(GoalsUiState(goals = listOf(wishlist), isLoading = false, notice = GoalsNotice.SAVED))

        composeRule.onNodeWithText("Objectif enregistré.").assertIsDisplayed()
    }

    @Test
    fun theNotice_isAPopUpOverTheList_thatAsksToGoAwayAfterTwoSeconds() {
        var dismissed = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            PokeLedgerTheme {
                GoalsScreen(
                    state = GoalsUiState(
                        goals = listOf(wishlist),
                        isLoading = false,
                        notice = GoalsNotice.SAVED
                    ),
                    actions = GoalsActions(onDismissNotice = { dismissed++ })
                )
            }
        }

        composeRule.onNodeWithTag(GoalsTags.NOTICE).assertIsDisplayed()
        // It floats over the list: the first goal stays where it is.
        composeRule.onNodeWithTag(GoalsTags.item(wishlist.id)).assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(NOTICE_MILLIS - 100)
        assertEquals(0, dismissed)
        composeRule.mainClock.advanceTimeBy(200)
        composeRule.waitForIdle()
        assertEquals(1, dismissed)
    }

    @Test
    fun aDeletion_isNoticedOnceDone() {
        show(GoalsUiState(goals = listOf(set), isLoading = false, notice = GoalsNotice.DELETED))

        composeRule.onNodeWithText("Objectif supprimé.").assertIsDisplayed()
    }

    @Test
    fun theDeletionDialog_namesTheGoal_andOffersToConfirmOrCancel() {
        var confirmed = 0
        var cancelled = 0
        show(
            GoalsUiState(goals = listOf(wishlist), isLoading = false, pendingDelete = wishlist),
            GoalsActions(onConfirmDelete = { confirmed++ }, onCancelDelete = { cancelled++ })
        )

        composeRule.onNodeWithTag(GoalsTags.DELETE_DIALOG).assertIsDisplayed()
        composeRule.onNodeWithText("Supprimer cet objectif?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "« Ma wishlist » sera supprimé. Votre inventaire et vos autres objectifs ne changent pas."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.DELETE_CONFIRM).performClick()
        composeRule.onNodeWithTag(GoalsTags.DELETE_CANCEL).performClick()

        assertEquals(1, confirmed)
        assertEquals(1, cancelled)
    }

    @Test
    fun whileDeleting_theButtonsAreDisabled() {
        show(
            GoalsUiState(
                goals = listOf(wishlist),
                isLoading = false,
                pendingDelete = wishlist,
                isDeleting = true
            )
        )

        composeRule.onNodeWithTag(GoalsTags.DELETE_CONFIRM).assertIsNotEnabled()
        composeRule.onNodeWithTag(GoalsTags.DELETE_CANCEL).assertIsNotEnabled()
        composeRule.onNodeWithText("Suppression…").assertIsDisplayed()
    }

    @Test
    fun aFailedDeletion_isShownInTheDialog_withoutSuccess() {
        show(
            GoalsUiState(
                goals = listOf(wishlist),
                isLoading = false,
                pendingDelete = wishlist,
                deleteFailure = RequestFailure.NETWORK
            )
        )

        composeRule.onNodeWithTag(GoalsTags.DELETE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.NOTICE).assertDoesNotExist()
    }

    @Test
    fun theScreen_rendersInTheDarkTheme() {
        show(GoalsUiState(goals = listOf(wishlist, set), isLoading = false), dark = true)

        composeRule.onNodeWithTag(GoalsTags.item("g1")).assertIsDisplayed()
    }

    @Test
    fun theCopiesAcquiredTargetedAndMissing_areShownPerGoal() {
        val goal = summary("g4", "Évoli", GoalKind.CUSTOM, count = 3, completed = 1)
            .copy(progress = GoalProgress(1, 3, acquired = 4, target = 7, missing = 3))
        show(GoalsUiState(goals = listOf(goal), isLoading = false))

        composeRule.onNodeWithTag(GoalsTags.copies("g4"), useUnmergedTree = true)
            .assertTextEquals("4 sur 7 exemplaires · manque 3")
        composeRule.onNodeWithTag(GoalsTags.complete("g4")).assertDoesNotExist()
    }

    @Test
    fun aCompleteGoal_isAnnounced_unlikeAnEmptyOneOrOneInProgress() {
        val done = summary("g5", "Fini", GoalKind.CUSTOM, count = 2)
            .copy(progress = GoalProgress(2, 2, acquired = 2, target = 2, missing = 0))
        val empty = summary("g6", "Vide", GoalKind.CUSTOM, count = 0)
        show(GoalsUiState(goals = listOf(done, empty, wishlist), isLoading = false))

        composeRule.onNodeWithTag(GoalsTags.complete("g5"), useUnmergedTree = true)
            .assertTextEquals("Objectif terminé")
        composeRule.onNodeWithTag(GoalsTags.percent("g5"), useUnmergedTree = true)
            .assertTextEquals("100 %")
        composeRule.onNodeWithTag(GoalsTags.complete("g6")).assertDoesNotExist()
        composeRule.onNodeWithTag(GoalsTags.complete("g1")).assertDoesNotExist()
    }

    @Test
    fun theSecretCards_areShownApart_andNotInTheSetPercentage() {
        val goal = summary("g7", "151", GoalKind.SET, setName = "151", count = 11, completed = 5)
            .copy(
                progress = GoalProgress(5, 10, acquired = 5, target = 10, missing = 5),
                secretProgress = GoalProgress(1, 1, acquired = 1, target = 1, missing = 0)
            )
        show(GoalsUiState(goals = listOf(goal), isLoading = false))

        composeRule.onNodeWithTag(GoalsTags.percent("g7"), useUnmergedTree = true)
            .assertTextEquals("50 %")
        composeRule.onNodeWithTag(GoalsTags.secret("g7"), useUnmergedTree = true)
            .assertTextEquals("Cartes secrètes : 1 sur 1 · 0 exemplaire manquant")
        composeRule.onNodeWithTag(GoalsTags.secret("g1")).assertDoesNotExist()
    }

    @Test
    fun theList_canBePulledToRefresh() {
        show(GoalsUiState(goals = listOf(wishlist), isLoading = false))

        composeRule.onNodeWithTag(GoalsTags.REFRESH).assertIsDisplayed()
    }

    @Test
    fun withASingleCopy_theWordsAreInTheSingular() {
        val goal = summary("g8", "Une carte", GoalKind.SET, setName = "151", count = 2)
            .copy(
                progress = GoalProgress(0, 1, acquired = 0, target = 1, missing = 1),
                secretProgress = GoalProgress(0, 1, acquired = 0, target = 1, missing = 1)
            )
        show(GoalsUiState(goals = listOf(goal), isLoading = false))

        composeRule.onNodeWithTag(GoalsTags.copies("g8"), useUnmergedTree = true)
            .assertTextEquals("0 sur 1 exemplaire · manque 1")
        composeRule.onNodeWithTag(GoalsTags.secret("g8"), useUnmergedTree = true)
            .assertTextEquals("Cartes secrètes : 0 sur 1 · 1 exemplaire manquant")
    }

    @Test
    fun theEmptyAndErrorStates_canBePulledToo() {
        show(GoalsUiState(isLoading = false))
        composeRule.onNodeWithTag(GoalsTags.REFRESH).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.EMPTY).assertIsDisplayed()
    }

    @Test
    fun theErrorState_keepsItsRetryInsideThePullZone() {
        show(GoalsUiState(isLoading = false, failure = RequestFailure.NETWORK))

        composeRule.onNodeWithTag(GoalsTags.REFRESH).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTags.RETRY).assertIsDisplayed()
    }
}
