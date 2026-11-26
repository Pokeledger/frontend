package ca.cstjean.pokeledger.ui.trades

import ca.cstjean.pokeledger.domain.common.RequestFailure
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SocialViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val social = SocialFake()
    private val trades = TradeFakes()

    @Before fun before() {
        Dispatchers.setMain(dispatcher)
    }

    @After fun after() {
        Dispatchers.resetMain()
    }

    @Test
    fun changingQueryCancelsOldSearch_andBlankClearsResults() = runTest(dispatcher) {
        val vm = PeopleViewModel(social, trades)
        vm.query("old")
        advanceTimeBy(350)
        vm.query("new")
        advanceUntilIdle()
        assertEquals("new", vm.state.value.people.single().profile.username)
        vm.query("")
        assertTrue(vm.state.value.people.isEmpty())
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun failedFriendRequestNeverLooksSent_andSuccessUsesInternalId() = runTest(dispatcher) {
        val vm = PeopleViewModel(social, trades)
        vm.query("Ondine")
        advanceUntilIdle()
        val person = vm.state.value.people.single()
        trades.refusal = TradeResult.Refused(TradeRefusal.NOT_FOUND)
        vm.send(person)
        advanceUntilIdle()
        assertEquals("none", vm.state.value.people.single().relationship)
        // The refusal is shown as such, not as a search that failed to load.
        assertEquals(TradeProblem.Refused(TradeRefusal.NOT_FOUND), vm.state.value.sendProblem)
        assertFalse(vm.state.value.failed)
        trades.refusal = null
        vm.send(person)
        advanceUntilIdle()
        assertEquals("outgoing", vm.state.value.people.single().relationship)
        assertEquals("friend:internal-Ondine", trades.calls.last())
        assertEquals(null, vm.state.value.sendProblem)
    }

    @Test
    fun accessRevocationClearsLoadedBinderInsteadOfRetainingPrivateCards() = runTest(dispatcher) {
        val vm = SharedBindersViewModel(social)
        vm.open("owner")
        advanceUntilIdle()
        assertEquals(1, vm.state.value.binders.size)
        vm.select(vm.state.value.binders.single())
        advanceUntilIdle()
        assertEquals(1, vm.state.value.entries.size)
        social.unavailable = true
        vm.more()
        advanceUntilIdle()
        assertTrue(vm.state.value.unavailable)
        assertTrue(vm.state.value.entries.isEmpty())
        assertTrue(vm.state.value.binders.isEmpty())
    }

    @Test
    fun legacyFriendsFormResolvesExactUsernameBeforeSending() = runTest(dispatcher) {
        val vm = FriendsViewModel(trades, social)
        vm.changeRecipient("Ondine")
        vm.send()
        advanceUntilIdle()
        assertEquals("friend:internal-Ondine", trades.calls.first())
    }

    @Test
    fun tradeFriendButton_readsTheLinkOnce_andKeepsItUnknownOnFailure() = runTest(dispatcher) {
        social.person = Person(trades.other, true, "friend")
        val vm = AddFriendViewModel(trades, social)
        assertTrue(vm.state.value.readsLinks)
        vm.check(trades.other)
        vm.check(trades.other)
        advanceUntilIdle()
        assertEquals(mapOf(trades.other.id to "friend"), vm.state.value.relationships)
        assertEquals(1, social.searches)

        social.failed = true
        val stranger = trades.other.copy(id = "stranger", username = "stranger")
        vm.check(stranger)
        advanceUntilIdle()
        assertEquals(null, vm.state.value.relationships.getValue("stranger"))
        // Without a search, every person is offered the button, as before.
        assertFalse(AddFriendViewModel(trades).state.value.readsLinks)
    }

    @Test
    fun publicProfileLoadsRelationshipAndSurvivesLookupFailure() = runTest(dispatcher) {
        social.person = Person(trades.other, true, "friend")
        val vm = PublicProfileViewModel(trades, trades, social)
        vm.open(trades.other.id)
        advanceTimeBy(100)
        // While the link is read, nothing offers « Ajouter en ami ».
        assertEquals(trades.other, vm.state.value.profile)
        assertEquals(null, vm.state.value.relationship)
        assertTrue(vm.state.value.checkingRelationship)
        advanceUntilIdle()
        assertEquals("friend", vm.state.value.relationship)
        assertFalse(vm.state.value.checkingRelationship)
        social.failed = true
        vm.open(trades.other.id)
        advanceUntilIdle()
        assertEquals(trades.other, vm.state.value.profile)
        assertFalse(vm.state.value.isLoading)
        // Unknown, never « none »: a friend is not offered « Ajouter en ami ».
        assertEquals(null, vm.state.value.relationship)
        social.failed = false
        vm.checkRelationship()
        advanceUntilIdle()
        assertEquals("friend", vm.state.value.relationship)
    }

    @Test
    fun usernameLookupFailureOrPartialMatchNeverSendsRequest() = runTest(dispatcher) {
        val vm = FriendsViewModel(trades, social)
        social.person = Person(trades.other, true, "none")
        vm.changeRecipient("Mist")
        vm.send()
        advanceUntilIdle()
        assertTrue(trades.calls.isEmpty())
        assertEquals("Mist", vm.state.value.recipientId)
        social.failure = RequestFailure.SESSION_EXPIRED
        vm.send()
        advanceUntilIdle()
        assertTrue(trades.calls.isEmpty())
        assertEquals(TradeProblem.Failed(RequestFailure.SESSION_EXPIRED), vm.state.value.problem)
        social.failure = null
        social.unavailable = true
        vm.send()
        advanceUntilIdle()
        assertEquals(TradeProblem.Failed(RequestFailure.SERVER), vm.state.value.problem)
    }

    @Test
    fun reopeningTheSameProfile_keepsTheOpenBinder() = runTest(dispatcher) {
        val vm = SharedBindersViewModel(social)
        vm.open("owner")
        advanceUntilIdle()
        vm.select(vm.state.value.binders.single())
        advanceUntilIdle()
        vm.open("owner")
        advanceUntilIdle()
        assertEquals("binder", vm.state.value.selected?.id)
        assertEquals(1, vm.state.value.entries.size)
    }

    @Test
    fun binderListFailureCanRetryWithoutPretendingAccessWasRevoked() = runTest(dispatcher) {
        social.failed = true
        val vm = SharedBindersViewModel(social)
        vm.open("owner")
        advanceUntilIdle()
        assertTrue(vm.state.value.failed)
        assertFalse(vm.state.value.unavailable)
        social.failed = false
        vm.more()
        advanceUntilIdle()
        assertFalse(vm.state.value.failed)
        assertEquals(1, vm.state.value.binders.size)
    }

    private class SocialFake : SocialRepository {
        var unavailable = false
        var failed = false
        var person: Person? = null
        var failure: RequestFailure? = null
        var searches = 0
        override suspend fun search(username: String, page: Int): SocialResult<SocialPage<Person>> {
            searches++
            delay(500)
            val refused = when {
                failed -> SocialResult.Failure()
                failure != null -> SocialResult.Failure(failure = checkNotNull(failure))
                unavailable -> SocialResult.Failure(unavailable = true)
                else -> null
            }
            return refused ?: SocialResult.Success(
                SocialPage(
                    listOf(
                        person ?: Person(
                            PublicProfile(
                                "internal-$username",
                                username,
                                ProfileVisibility.PUBLIC
                            ),
                            true,
                            "none"
                        )
                    ),
                    page,
                    1
                )
            )
        }
        override suspend fun binders(
            profileId: String,
            page: Int
        ): SocialResult<SocialPage<SharedBinderSummary>> = if (failed) {
            SocialResult.Failure()
        } else {
            SocialResult.Success(
                SocialPage(listOf(SharedBinderSummary("binder", "Favoris", 1)), page, 1)
            )
        }
        override suspend fun binder(
            profileId: String,
            binderId: String,
            page: Int
        ): SocialResult<SocialPage<SharedEntry>> = if (unavailable) {
            SocialResult.Failure(true)
        } else {
            SocialResult.Success(
                SocialPage(
                    listOf(
                        SharedEntry(
                            "entry",
                            ca.cstjean.pokeledger.ui.addcard.card(),
                            "normal",
                            null
                        )
                    ),
                    page,
                    1
                )
            )
        }
        override suspend fun avatar(photo: PhotoUpload?, revision: Int): SocialResult<OwnProfile> =
            SocialResult.Failure()
    }
}
