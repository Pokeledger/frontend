package ca.cstjean.pokeledger.ui.trades

import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.domain.inventory.PhotoUpload
import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.Person
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.domain.profile.PublicProfile
import ca.cstjean.pokeledger.domain.profile.SharedBinderSummary
import ca.cstjean.pokeledger.domain.profile.SharedEntry
import ca.cstjean.pokeledger.domain.profile.SocialPage
import ca.cstjean.pokeledger.domain.profile.SocialRepository
import ca.cstjean.pokeledger.domain.profile.SocialResult
import ca.cstjean.pokeledger.domain.trades.TradeRefusal
import ca.cstjean.pokeledger.domain.trades.TradeResult
import ca.cstjean.pokeledger.ui.addcard.card
import ca.cstjean.pokeledger.ui.profile.AvatarEditor
import ca.cstjean.pokeledger.ui.profile.AvatarViewModel
import ca.cstjean.pokeledger.ui.theme.PokeLedgerTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class SocialScreenTest {
    @get:Rule val compose = createComposeRule()
    private val api = SocialScreenFake()

    @Test
    fun searchShowsDisplayNameAndUsername_butPrivateProfileHasNoOpenAction() {
        val vm = PeopleViewModel(api, TradeFakes())
        var opened = ""
        compose.setContent { PokeLedgerTheme { PeopleScreen(vm) { opened = it } } }
        compose.runOnIdle { vm.query("ond") }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        compose.waitUntil(5000) { vm.state.value.people.isNotEmpty() }
        compose.onNodeWithText("La collection bleue").assertExists()
        compose.onNodeWithText("@Ondine").assertExists()
        compose.onNodeWithText("Voir le profil").assertDoesNotExist()
        compose.onNodeWithText("Ajouter en ami").performClick()
        compose.waitUntil(5000) { vm.state.value.people.single().relationship == "outgoing" }
        assertEquals("", opened)
        compose.runOnIdle {
            api.canView = true
            vm.query("ondine")
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        compose.waitUntil(5000) { vm.state.value.people.firstOrNull()?.canView == true }
        compose.onNodeWithText("Voir le profil").performClick()
        assertEquals("other", opened)
    }

    @Test
    fun aRefusedRequest_isShownAsSuch_notAsAFailedSearch() {
        val trades = TradeFakes().apply {
            refusal = TradeResult.Refused(TradeRefusal.NOT_FOUND)
        }
        val vm = PeopleViewModel(api, trades)
        compose.setContent { PokeLedgerTheme { PeopleScreen(vm) {} } }
        compose.runOnIdle { vm.query("ond") }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        compose.waitUntil(5000) { vm.state.value.people.isNotEmpty() }
        compose.onNodeWithText("Ajouter en ami").performClick()
        compose.waitUntil(5000) { vm.state.value.sendProblem != null }
        compose.onNodeWithTag(TradeTags.PROBLEM).assertExists()
        compose.onNodeWithText("Impossible de charger ces données. Réessayez.").assertDoesNotExist()
        compose.onNodeWithText("Voir la suite / Réessayer").assertDoesNotExist()
    }

    @Test
    fun anUncheckedLink_offersACheck_neverAddFriend() {
        val trades = TradeFakes()
        api.failed = true
        val vm = PublicProfileViewModel(trades, trades, api)
        compose.setContent { PokeLedgerTheme { PublicProfileRoute(vm, {}) } }
        compose.runOnIdle { vm.open("other") }
        compose.waitUntil(5000) {
            vm.state.value.profile != null && vm.state.value.relationship == null
        }
        compose.waitForIdle()
        compose.onNodeWithText("Impossible de vérifier", substring = true).assertExists()
        compose.onNodeWithText("Ajouter en ami").assertDoesNotExist()
        compose.runOnIdle { api.failed = false }
        compose.onNodeWithText("Réessayer").performClick()
        compose.waitUntil(5000) { vm.state.value.relationship == "none" }
        compose.onNodeWithText("Ajouter en ami").assertExists()
    }

    @Test
    fun binderOpensReadOnly_andRevokedAccessRemovesItsCards() {
        val vm = SharedBindersViewModel(api)
        compose.setContent { PokeLedgerTheme { Column { SharedBinders(api.person.profile, vm) } } }
        compose.waitForIdle()
        compose.onNodeWithText("Favoris").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("1 carte").assertDoesNotExist()
        compose.waitForIdle()
        compose.onNodeWithText("Lecture seule").assertExists()
        compose.onNodeWithText(api.entry.card.name).assertExists()
        compose.onNodeWithText("Modifier le placement").assertDoesNotExist()
        compose.runOnIdle { api.unavailable = true }
        compose.onNodeWithText("Rafraîchir").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(api.entry.card.name).assertDoesNotExist()
    }

    @Test
    fun failedSearchCanRetry_andEmptyResultIsDistinct() {
        val vm = PeopleViewModel(api, TradeFakes())
        api.failed = true
        compose.setContent { PokeLedgerTheme { PeopleScreen(vm) {} } }
        compose.runOnIdle { vm.query("ond") }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        compose.waitUntil(5000) { vm.state.value.failed }
        compose.onNodeWithText("Impossible de charger ces données. Réessayez.").assertExists()
        compose.runOnIdle {
            api.failed = false
            api.empty = true
        }
        compose.onNodeWithText("Voir la suite / Réessayer").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Aucun pseudo correspondant.").assertExists()
    }

    @Test
    fun avatarRemovalWaitsForSuccess_andErrorDoesNotClaimSuccess() {
        val profile =
            OwnProfile(
                "me",
                "Ash",
                ProfileVisibility.PRIVATE,
                null,
                0,
                avatarUrl = "file:///missing.png"
            )
        var saved = 0
        val viewModel = AvatarViewModel(api)
        compose.setContent {
            PokeLedgerTheme { AvatarEditor(profile, true, { saved++ }, viewModel) }
        }
        compose.onNodeWithText("Retirer la photo de profil").performClick()
        compose.waitForIdle()
        assertEquals(1, saved)
        compose.runOnIdle { api.failed = true }
        compose.onNodeWithText("Retirer la photo de profil").performClick()
        compose.waitForIdle()
        assertEquals(1, saved)
        compose.onNodeWithText("Photo non enregistrée.", substring = true).assertExists()
    }
}

private class SocialScreenFake : SocialRepository {
    var canView = false
    var failed = false
    var empty = false
    var unavailable = false
    val person =
        Person(
            PublicProfile("other", "Ondine", ProfileVisibility.PRIVATE, "La collection bleue"),
            false,
            "none"
        )
    val entry = SharedEntry("entry", card(), "normal", null)
    override suspend fun search(username: String, page: Int): SocialResult<SocialPage<Person>> =
        if (failed) {
            SocialResult.Failure()
        } else {
            SocialResult.Success(
                SocialPage(
                    if (empty) emptyList() else listOf(person.copy(canView = canView)),
                    page,
                    if (empty) 0 else 1
                )
            )
        }
    override suspend fun binders(
        profileId: String,
        page: Int
    ): SocialResult<SocialPage<SharedBinderSummary>> = SocialResult.Success(
        SocialPage(listOf(SharedBinderSummary("binder", "Favoris", 1)), page, 1)
    )
    override suspend fun binder(
        profileId: String,
        binderId: String,
        page: Int
    ): SocialResult<SocialPage<SharedEntry>> = if (unavailable) {
        SocialResult.Failure(
            true
        )
    } else {
        SocialResult.Success(SocialPage(listOf(entry), page, 1))
    }
    override suspend fun avatar(photo: PhotoUpload?, revision: Int): SocialResult<OwnProfile> =
        if (failed) {
            SocialResult.Failure()
        } else {
            SocialResult.Success(
                OwnProfile(
                    "me",
                    "Ash",
                    ProfileVisibility.PRIVATE,
                    null,
                    revision + 1
                )
            )
        }
}
