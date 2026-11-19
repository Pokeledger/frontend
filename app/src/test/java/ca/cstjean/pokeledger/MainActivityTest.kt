package ca.cstjean.pokeledger

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.mock.MockAuthScenarios
import ca.cstjean.pokeledger.domain.auth.FakeSessionStore
import ca.cstjean.pokeledger.domain.auth.MutableClock
import ca.cstjean.pokeledger.domain.auth.SessionManager
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.AppTags
import ca.cstjean.pokeledger.ui.AppViewModel
import ca.cstjean.pokeledger.ui.MainTab
import ca.cstjean.pokeledger.ui.addcard.AddCardTags
import ca.cstjean.pokeledger.ui.card.CardDetailTags
import ca.cstjean.pokeledger.ui.card.CardDetailViewModel
import ca.cstjean.pokeledger.ui.catalogue.CatalogueTags
import ca.cstjean.pokeledger.ui.catalogue.CatalogueViewModel
import ca.cstjean.pokeledger.ui.goals.GoalEditorRoute
import ca.cstjean.pokeledger.ui.goals.GoalEditorTags
import ca.cstjean.pokeledger.ui.goals.GoalsTags
import ca.cstjean.pokeledger.ui.inventory.InventoryTags
import ca.cstjean.pokeledger.ui.login.ForgotPasswordRoute
import ca.cstjean.pokeledger.ui.login.ForgotPasswordTags
import ca.cstjean.pokeledger.ui.login.LoginRoute
import ca.cstjean.pokeledger.ui.login.LoginTags
import ca.cstjean.pokeledger.ui.more.MoreTags
import ca.cstjean.pokeledger.ui.register.FakeAuthRepository
import ca.cstjean.pokeledger.ui.register.RegisterRoute
import ca.cstjean.pokeledger.ui.register.RegisterTags
import ca.cstjean.pokeledger.ui.register.RegisterViewModel
import ca.cstjean.pokeledger.ui.scan.ScanTags
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import ca.cstjean.pokeledger.ui.trades.NewOfferViewModel
import ca.cstjean.pokeledger.ui.trades.TradeTags
import ca.cstjean.pokeledger.ui.valuation.ValuationTags
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

// Runs on the JVM with Robolectric so the CI can test Compose UI without an emulator. The app is
// wired by Hilt as in production, with the simulated services and their seed (Ash's collection).
@RunWith(AndroidJUnit4::class)
// A tall screen,
// so that the lists show their first cards without scrolling.
@Config(qualifiers = "fr-w411dp-h1600dp")
class MainActivityTest {
    @get:Rule
    val activityRule = createAndroidComposeRule<MainActivity>()

    private fun waitForTag(tag: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForText(text: String) = activityRule.waitUntil(WAIT_MILLIS) {
        activityRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun count(tag: String) = activityRule.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    /** The ViewModels of the private screens live in the store of the session, not of the activity. */
    private fun privateStore() =
        ViewModelProvider(activityRule.activity)[AppViewModel::class.java].privateViewModels

    private fun privateModels() = ViewModelProvider.create(
        privateStore(),
        activityRule.activity.defaultViewModelProviderFactory,
        activityRule.activity.defaultViewModelCreationExtras
    )

    private fun modelKeys() = privateStore().keys().filterIsInstance<String>()

    private fun back() = activityRule.activity.onBackPressedDispatcher.onBackPressed()

    private fun signIn(identifier: String, password: String) {
        waitForTag(LoginTags.IDENTIFIER)
        activityRule.onNodeWithTag(LoginTags.IDENTIFIER).performTextInput(identifier)
        activityRule.onNodeWithTag(LoginTags.PASSWORD).performTextInput(password)
        activityRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()
    }

    private fun signInAsAsh() {
        signIn(MockAuthScenarios.USER_EMAIL, MockAuthScenarios.USER_PASSWORD)
        waitForTag(AppTags.BOTTOM_BAR)
    }

    private fun open(tab: MainTab) {
        activityRule.onNodeWithTag(tab.tag).performClick()
    }

    @Test
    fun launch_withoutSession_showsSignIn() {
        waitForTag(LoginTags.IDENTIFIER)

        activityRule.onNodeWithText("PokeLedger").assertIsDisplayed()
        activityRule.onNodeWithTag(LoginTags.SUBMIT).assertIsDisplayed()
        assertEquals(0, count(AppTags.RESTORING))
    }

    @Test
    fun emptySubmit_showsRequiredErrorsWithHilt() {
        waitForTag(LoginTags.SUBMIT)

        activityRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()

        activityRule.onAllNodesWithText("Ce champ est obligatoire.").fetchSemanticsNodes().let {
            check(it.size == 2) { "Expected 2 required errors, got ${it.size}" }
        }
    }

    @Test
    fun signIn_opensTheCollection_withTheSeededCards() {
        signInAsAsh()

        activityRule.onNodeWithTag(MainTab.COLLECTION.tag).assertIsSelected()
        waitForTag(InventoryTags.card(EEVEE))
        activityRule.onNodeWithText("2 (Normale ×1, Holo ×1)").assertIsDisplayed()
    }

    @Test
    fun valuationRefreshesOverMore_andBackOrChangingTabsKeepsInventoryAvailable() {
        signInAsAsh()
        open(MainTab.MORE)
        activityRule.onNodeWithTag(MoreTags.VALUATION).performScrollTo().performClick()
        waitForTag(ValuationTags.TOTAL)
        activityRule.onNodeWithTag(AppTags.BOTTOM_BAR).assertIsDisplayed()
        activityRule.onNodeWithTag(ValuationTags.REFRESH).performClick()
        waitForTag(ValuationTags.TOTAL)
        back()
        waitForTag(MoreTags.VALUATION)
        activityRule.onNodeWithTag(MoreTags.VALUATION).performScrollTo().performClick()
        waitForTag(ValuationTags.TOTAL)
        open(MainTab.COLLECTION)
        waitForTag(InventoryTags.SEARCH)
        open(MainTab.MORE)
        waitForTag(MoreTags.VALUATION)
        activityRule.onNodeWithTag(MoreTags.SIGN_OUT).performScrollTo().performClick()
        waitForTag(LoginTags.SUBMIT)
        signIn(MockAuthScenarios.ADMIN_EMAIL, MockAuthScenarios.ADMIN_PASSWORD)
        waitForTag(AppTags.BOTTOM_BAR)
        open(MainTab.MORE)
        activityRule.onNodeWithTag(MoreTags.VALUATION).performScrollTo().performClick()
        waitForTag(ValuationTags.EMPTY)
        assertEquals(0, count(ValuationTags.TOTAL))
    }

    @Test
    fun theCatalogue_opensACardDetail_andBackReturnsThroughTheTabs() {
        signInAsAsh()
        open(MainTab.CATALOGUE)
        // The catalogue opens on its extensions.
        waitForTag(CatalogueTags.set("sv3pt5"))
        activityRule.onNodeWithTag(CatalogueTags.set("sv3pt5")).performClick()
        waitForTag(CatalogueTags.card(EEVEE))
        activityRule.onNodeWithTag(CatalogueTags.card(EEVEE)).performClick()
        waitForText("2 (Normale ×1, Holo ×1)")
        activityRule.onNodeWithTag(AppTags.BOTTOM_BAR).assertIsDisplayed()

        back()
        waitForTag(CatalogueTags.card(EEVEE))
        back()
        waitForTag(CatalogueTags.SETS)
        back()
        waitForTag(InventoryTags.SEARCH)
        back()
        activityRule.waitUntil(WAIT_MILLIS) { activityRule.activity.isFinishing }
    }

    @Test
    fun addingFromTheCardDetail_updatesWhatIsOwned() {
        signInAsAsh()
        waitForTag(InventoryTags.card(EEVEE))
        // From the collection, the detail is about the copies owned: no « Ajouter à ma collection ».
        activityRule.onNodeWithTag(InventoryTags.card(EEVEE)).performClick()
        waitForText("2 (Normale ×1, Holo ×1)")
        assertEquals(0, count(CardDetailTags.ADD))
        back()
        openEeveeFromTheCatalogue()
        waitForText("2 (Normale ×1, Holo ×1)")

        // The detail shows the holo copy first: « Ajouter à ma collection » adds a holo.
        activityRule.onNodeWithTag(CardDetailTags.ADD).performScrollTo().performClick()
        waitForTag(AddCardTags.CONFIRM)
        activityRule.onNodeWithTag(AddCardTags.CONFIRM).performScrollTo().performClick()

        waitForText("3 (Normale ×1, Holo ×2)")
    }

    @Test
    fun editingAndRemovingFromTheDetail_updatesCollectionAndGoalShortfalls() {
        signInAsAsh()
        waitForTag(InventoryTags.card(EEVEE))
        activityRule.onNodeWithTag(InventoryTags.card(EEVEE)).performClick()
        waitForTag(CardDetailTags.changeFinish("seed-possession-3"))
        // Dialog interactions are covered by CardDetailScreenTest. Here the real Hilt model
        // verifies shared persistence and navigation without Robolectric's activity-dialog idle loop.
        val detail = currentCardDetail()
        activityRule.runOnUiThread {
            val holo = detail.state.value.owned!!.possessions.first { it.finish == Finish.HOLO }
            detail.startEditing(holo)
            detail.changeQuantity("8")
            detail.selectFinish(Finish.NORMAL)
            detail.saveEdits()
        }
        waitForText("9 (Normale ×9)")
        back()
        waitForText("9 (Normale ×9)")
        activityRule.onNodeWithTag(InventoryTags.card(EEVEE)).performClick()
        waitForTag(CardDetailTags.remove("seed-possession-4"))
        val reopened = currentCardDetail()
        activityRule.runOnUiThread {
            val normal = reopened.state.value.owned!!.possessions.single()
            reopened.startRemoving(normal)
            reopened.stopRemoving()
        }
        activityRule.onNodeWithText("9 (Normale ×9)").performScrollTo().assertIsDisplayed()
        activityRule.runOnUiThread {
            reopened.startRemoving(reopened.state.value.owned!!.possessions.single())
            reopened.confirmRemoval()
        }
        waitForText("0")
        back()
        waitForTag(InventoryTags.SEARCH)
        activityRule.waitUntil(WAIT_MILLIS) { count(InventoryTags.card(EEVEE)) == 0 }
        open(MainTab.GOALS)
        waitForTag(GoalsTags.stripCard("seed-goal-eevee", EEVEE))
        activityRule.onNodeWithText("Famille Évoli").assertIsDisplayed()
    }

    @Test
    fun theSocialTab_switchesSections_findsOndine_andOpensMyProfile() {
        signInAsAsh()
        open(MainTab.TRADES)
        waitForTag("social_section_2")
        activityRule.onNodeWithTag("social_section_1").performClick()
        waitForText("Mes amis")
        activityRule.onNodeWithTag("social_section_2").performClick()
        waitForTag("social_search_field")
        activityRule.onNodeWithTag("social_search_field").performTextInput("ondi")
        waitForText("@Ondine")
        activityRule.onNodeWithText("Mon profil").performClick()
        waitForText("Galerie")
        activityRule.onNodeWithText("Caméra").assertIsDisplayed()
    }

    private fun openEeveeFromTheCatalogue() {
        open(MainTab.CATALOGUE)
        waitForTag(CatalogueTags.set("sv3pt5"))
        activityRule.onNodeWithTag(CatalogueTags.set("sv3pt5")).performClick()
        waitForTag(CatalogueTags.card(EEVEE))
        activityRule.onNodeWithTag(CatalogueTags.card(EEVEE)).performClick()
    }

    private fun currentCardDetail(): CardDetailViewModel {
        val key = modelKeys()
            .filter {
                it.startsWith("card-") && !it.startsWith("card-binders-") &&
                    !it.startsWith("card-photo-")
            }
            .maxBy { it.substringAfterLast('-').toInt() }
        return privateModels()[key, CardDetailViewModel::class]
    }

    @Test
    fun leavingAnAdditionStartedFromTheDetail_returnsToTheDetail() {
        signInAsAsh()
        waitForTag(InventoryTags.card(EEVEE))
        openEeveeFromTheCatalogue()
        waitForTag(CardDetailTags.ADD)
        activityRule.onNodeWithTag(CardDetailTags.ADD).performScrollTo().performClick()
        waitForTag(AddCardTags.CONFIRM)

        back()

        waitForTag(CardDetailTags.NAME)
    }

    @Test
    fun theScanManualSearch_opensTheCatalogue_likeTheInventoryAddButton() {
        signInAsAsh()
        val catalogueKey = modelKeys().single {
            it.startsWith("catalogue-")
        }
        val catalogue = privateModels()[catalogueKey, CatalogueViewModel::class]
        activityRule.runOnIdle {
            catalogue.onFieldChange(SearchField.POKEDEX_NUMBER)
            catalogue.onSetChange("sv8pt5")
            catalogue.onFinishChange(Finish.HOLO)
            catalogue.onTextChange("133")
        }
        open(MainTab.SCAN)
        waitForTag(ScanTags.MANUAL)

        activityRule.onNodeWithTag(ScanTags.MANUAL).performScrollTo().performClick()
        waitForTag(CatalogueTags.set("sv3pt5"))
        assertEquals(CardQuery(), catalogue.state.value.query)
        back()

        waitForTag(InventoryTags.SEARCH)
    }

    @Test
    fun theInventoryAddButton_opensTheCatalogue_andBackReturns() {
        signInAsAsh()
        waitForTag(InventoryTags.ADD)
        activityRule.onNodeWithTag(InventoryTags.ADD).performClick()
        waitForTag(CatalogueTags.set("sv3pt5"))

        back()

        waitForTag(InventoryTags.ADD)
    }

    @Test
    fun wrongPassword_staysOnSignInWithAMessage() {
        signIn(MockAuthScenarios.USER_EMAIL, "wrong-password")

        waitForTag(LoginTags.FAILURE)

        activityRule.onNodeWithText("Courriel, nom d'utilisateur ou mot de passe incorrect.")
            .assertIsDisplayed()
        assertEquals(0, count(AppTags.BOTTOM_BAR))
    }

    @Test
    fun theMoreTab_greets_andSignOutBringsTheSignInBack() {
        signIn(MockAuthScenarios.USER_USERNAME, MockAuthScenarios.USER_PASSWORD)
        waitForTag(AppTags.BOTTOM_BAR)
        open(MainTab.MORE)
        waitForTag(MoreTags.ACCOUNT)
        activityRule.onNodeWithText("Bonjour, Ash_Ketchum!").assertIsDisplayed()

        activityRule.onNodeWithTag(MoreTags.SIGN_OUT).performClick()

        waitForTag(LoginTags.IDENTIFIER)
        assertEquals(0, count(AppTags.BOTTOM_BAR))
        // A fresh form: the previous user's input is not left behind.
        assertEquals(
            0,
            activityRule.onAllNodesWithText(
                MockAuthScenarios.USER_USERNAME
            ).fetchSemanticsNodes().size
        )
        activityRule.activity.onBackPressedDispatcher.onBackPressed()
        activityRule.waitUntil(WAIT_MILLIS) { activityRule.activity.isFinishing }
    }

    @Test
    fun anotherAccountCannotReuseThePreviousNewOfferInventory() {
        signInAsAsh()
        open(MainTab.TRADES)
        waitForTag(TradeTags.SECTION)
        activityRule.onNodeWithTag("${TradeTags.SECTION}_mine").performClick()
        waitForTag(TradeTags.NEW_OFFER)
        activityRule.onNodeWithTag(TradeTags.NEW_OFFER).performClick()
        waitForText("Eevee")
        val firstKey = modelKeys().single {
            it.startsWith("new-offer-")
        }
        back()
        open(MainTab.MORE)
        activityRule.onNodeWithTag(MoreTags.SIGN_OUT).performClick()
        signIn(MockAuthScenarios.ADMIN_EMAIL, MockAuthScenarios.ADMIN_PASSWORD)
        waitForTag(AppTags.BOTTOM_BAR)
        open(MainTab.TRADES)
        waitForTag(TradeTags.SECTION)
        activityRule.onNodeWithTag("${TradeTags.SECTION}_mine").performClick()
        waitForTag(TradeTags.NEW_OFFER)
        activityRule.onNodeWithTag(TradeTags.NEW_OFFER).performClick()
        waitForTag(TradeTags.EMPTY)
        val nextKeys = modelKeys().filter {
            it.startsWith("new-offer-") &&
                it != firstKey
        }
        assertEquals(1, nextKeys.size)
        val next = privateModels()[nextKeys.single(), NewOfferViewModel::class]
        assertEquals(
            emptyList<Possession>(),
            next.state.value.possessions
        )
    }

    @Test
    fun anotherAccount_neverSeesThePreviousCriteria() {
        signInAsAsh()
        open(MainTab.CATALOGUE)
        waitForTag(CatalogueTags.SEARCH)
        activityRule.onNodeWithTag(CatalogueTags.SEARCH).performTextInput("zzz")
        waitForTag(CatalogueTags.EMPTY)
        open(MainTab.MORE)
        activityRule.onNodeWithTag(MoreTags.SIGN_OUT).performClick()

        signIn(MockAuthScenarios.ADMIN_EMAIL, MockAuthScenarios.ADMIN_PASSWORD)
        waitForTag(AppTags.BOTTOM_BAR)
        waitForTag(InventoryTags.EMPTY)
        open(MainTab.MORE)
        activityRule.onNodeWithTag(MoreTags.ADMIN, useUnmergedTree = true).assertIsDisplayed()
        open(MainTab.CATALOGUE)

        waitForTag(CatalogueTags.SETS)
        activityRule.onNodeWithText("zzz").assertDoesNotExist()
    }

    @Test
    fun theOpenTab_survivesARecreationOfTheActivity() {
        signInAsAsh()
        open(MainTab.CATALOGUE)
        waitForTag(CatalogueTags.SEARCH)

        activityRule.activityRule.scenario.recreate()

        waitForTag(CatalogueTags.SEARCH)
        activityRule.onNodeWithTag(MainTab.CATALOGUE.tag).assertIsSelected()
    }

    @Test
    fun signUp_signsTheNewAccountInAtOnce() {
        waitForTag(LoginTags.CREATE_ACCOUNT)
        activityRule.onNodeWithTag(LoginTags.CREATE_ACCOUNT).performScrollTo().performClick()
        waitForTag(RegisterTags.EMAIL)
        activityRule.onNodeWithTag(RegisterTags.EMAIL).performTextInput("misty@pokeledger.test")
        activityRule.onNodeWithTag(RegisterTags.USERNAME).performTextInput("Misty")
        activityRule.onNodeWithTag(RegisterTags.PASSWORD).performTextInput("Staryu1234")
        activityRule.onNodeWithTag(
            RegisterTags.PASSWORD_CONFIRMATION
        ).performTextInput("Staryu1234")
        activityRule.onNodeWithTag(RegisterTags.SUBMIT).performScrollTo().performClick()

        // No detour through the sign-in screen: the new account's (empty) collection opens.
        waitForTag(AppTags.BOTTOM_BAR)
        waitForTag(InventoryTags.EMPTY)
        assertEquals(0, count(LoginTags.IDENTIFIER))
        open(MainTab.MORE)
        waitForText("Bonjour, Misty!")
    }

    @Test
    fun registerScreen_hasALinkBackToSignIn_andSystemBackDoesToo() {
        waitForTag(LoginTags.CREATE_ACCOUNT)
        activityRule.onNodeWithTag(LoginTags.CREATE_ACCOUNT).performScrollTo().performClick()
        waitForTag(RegisterTags.SIGN_IN)
        activityRule.onNodeWithTag(RegisterTags.SIGN_IN).performScrollTo().performClick()
        waitForTag(LoginTags.IDENTIFIER)

        activityRule.onNodeWithTag(LoginTags.CREATE_ACCOUNT).performScrollTo().performClick()
        waitForTag(RegisterTags.EMAIL)
        back()

        waitForTag(LoginTags.IDENTIFIER)
    }

    @Test
    fun aCreatedAccountRestoredWithoutASession_continuesToPrefilledSignIn() {
        waitForTag(LoginTags.CREATE_ACCOUNT)
        activityRule.onNodeWithTag(LoginTags.CREATE_ACCOUNT).performScrollTo().performClick()
        waitForTag(RegisterTags.EMAIL)
        activityRule.runOnUiThread {
            val activity = activityRule.activity
            val key = activity.viewModelStore.keys().filterIsInstance<String>()
                .single { it.startsWith("register-") }
            val repository = FakeAuthRepository()
            val restored = SavedStateHandle(
                mapOf(
                    "register_account_id" to "restored-account",
                    "register_account_email" to "misty@pokeledger.test",
                    "register_account_username" to "Misty"
                )
            )
            activity.viewModelStore.put(
                key,
                RegisterViewModel(
                    repository,
                    SessionManager(
                        FakeSessionStore(),
                        repository,
                        MutableClock(),
                        Dispatchers.Unconfined
                    ),
                    restored
                )
            )
        }
        activityRule.activityRule.scenario.recreate()
        waitForTag(RegisterTags.CONTINUE)
        activityRule.onNodeWithTag(RegisterTags.CONTINUE).performScrollTo().performClick()

        waitForTag(LoginTags.IDENTIFIER)
        activityRule.onNodeWithText("misty@pokeledger.test").assertIsDisplayed()
        assertEquals(0, count(AppTags.BOTTOM_BAR))
    }

    @Test
    fun publicAndGoalRoutes_resolveTheirDefaultHiltViewModels() {
        var route by mutableStateOf(0)
        activityRule.runOnUiThread {
            activityRule.activity.setContent {
                PokeLedgerTheme {
                    when (route) {
                        0 -> RegisterRoute(onRegistered = {})

                        1 -> LoginRoute(
                            sessionLost = false,
                            prefilledIdentifier = "",
                            onForgotPassword = {},
                            onCreateAccount = {}
                        )

                        3 -> ForgotPasswordRoute(onBack = {}, onRecovered = {})

                        else -> GoalEditorRoute(
                            editorKey = 1,
                            goalId = null,
                            onClose = {},
                            onSaved = {}
                        )
                    }
                }
            }
        }
        waitForTag(RegisterTags.EMAIL)
        activityRule.onNodeWithTag(RegisterTags.SIGN_IN).performScrollTo().performClick()
        activityRule.runOnUiThread { route = 1 }
        waitForTag(LoginTags.IDENTIFIER)
        activityRule.runOnUiThread { route = 2 }
        // The editor opens on the type of goal; « Suivant » goes to its name.
        waitForTag(GoalEditorTags.NEXT)
        activityRule.onNodeWithTag(GoalEditorTags.NEXT).performClick()
        waitForTag(GoalEditorTags.NAME)
        activityRule.onNodeWithTag(GoalEditorTags.NAME).performTextInput("Ma wishlist")
        activityRule.onNodeWithText("Ma wishlist").assertIsDisplayed()
        activityRule.runOnUiThread { route = 3 }
        waitForTag(ForgotPasswordTags.EMAIL)
        activityRule.onNodeWithTag(ForgotPasswordTags.EMAIL).performTextInput("ash@pokeledger.test")
        activityRule.onNodeWithTag(ForgotPasswordTags.SUBMIT).performScrollTo().performClick()
        waitForTag(ForgotPasswordTags.CODE)
    }

    @Test
    fun forgotPassword_opensTheRecoveryScreen_andComesBack() {
        waitForTag(LoginTags.FORGOT_PASSWORD)
        activityRule.onNodeWithTag(LoginTags.FORGOT_PASSWORD).performScrollTo().performClick()

        waitForTag(ForgotPasswordTags.BACK)
        activityRule.onNodeWithTag(ForgotPasswordTags.BACK).performClick()

        waitForTag(LoginTags.IDENTIFIER)
    }

    @Test
    fun forgotPassword_changesTheMockPassword_andReturnsToAFreshLogin() {
        waitForTag(LoginTags.IDENTIFIER)
        activityRule.onNodeWithTag(LoginTags.IDENTIFIER).performTextInput("old-identifier")
        activityRule.onNodeWithTag(LoginTags.PASSWORD).performTextInput("old-password")
        activityRule.onNodeWithTag(LoginTags.FORGOT_PASSWORD).performScrollTo().performClick()
        waitForTag(ForgotPasswordTags.EMAIL)
        activityRule.onNodeWithTag(ForgotPasswordTags.EMAIL)
            .performTextInput(MockAuthScenarios.USER_EMAIL)
        activityRule.onNodeWithTag(ForgotPasswordTags.SUBMIT).performScrollTo().performClick()
        waitForTag(ForgotPasswordTags.CODE)
        activityRule.onNodeWithTag(ForgotPasswordTags.CODE).performTextInput("123456")
        activityRule.onNodeWithTag(ForgotPasswordTags.PASSWORD).performTextInput("NewPassword25")
        activityRule.onNodeWithTag(ForgotPasswordTags.CONFIRMATION)
            .performTextInput("NewPassword25")
        activityRule.onNodeWithTag(ForgotPasswordTags.SUBMIT).performScrollTo().performClick()
        waitForTag(ForgotPasswordTags.CONTINUE)
        activityRule.onNodeWithTag(ForgotPasswordTags.CONTINUE).performScrollTo().performClick()
        waitForTag(LoginTags.PASSWORD)
        activityRule.onNodeWithTag(LoginTags.PASSWORD).performTextInput("NewPassword25")
        activityRule.onNodeWithTag(LoginTags.SUBMIT).performScrollTo().performClick()
        waitForTag(AppTags.BOTTOM_BAR)
        waitForTag(InventoryTags.card(EEVEE))
    }

    private companion object {
        const val WAIT_MILLIS = 10_000L
        const val EEVEE = "sv3pt5-133"
    }
}
