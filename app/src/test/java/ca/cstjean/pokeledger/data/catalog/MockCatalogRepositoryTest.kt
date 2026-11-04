package ca.cstjean.pokeledger.data.catalog

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.VerifyResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The simulated catalog goes through the same repository mapping as the real one. */
// Robolectric: the scenarios that fail go through ApiCaller, which logs with android.util.Log.
@RunWith(AndroidJUnit4::class)
class MockCatalogRepositoryTest {
    private val json = NetworkModule.json()
    private val repository =
        CatalogRepositoryImpl(MockCatalogApi(json, latencyMillis = 0), ApiCaller(json))

    private suspend fun search(query: String, page: Int = 1) =
        (repository.search(query, page) as SearchResult.Success).cards

    private suspend fun verify(name: String) = repository.verify(LocalCardDraft(name = name))

    @Test
    fun emptyQuery_listsEveryCardByPage() = runTest {
        val first = search("")
        val second = search("", page = 2)

        assertEquals(MockCatalogData.cards.size, first.total)
        assertEquals(10, first.items.size)
        assertTrue(first.hasMore)
        assertEquals(10, second.items.size)
        val lastPage = (MockCatalogData.cards.size - 1) / 10 + 1
        assertFalse(search("", page = lastPage).hasMore)
    }

    @Test
    fun searchByName_ignoresCaseAndMapsTheCard() = runTest {
        val card = search(" EEVEE ").items.single()

        assertEquals("Eevee", card.name)
        assertEquals("133/165", card.collectorNumber)
        assertEquals("151", card.setName)
        assertEquals(Finish.entries, card.availableFinishes)
        assertFalse(card.isLocal)
    }

    @Test
    fun cardsKeepTheFinishesTheyOffer() = runTest {
        assertEquals(listOf(Finish.HOLO), search("charizard").items.single().availableFinishes)
        assertEquals(
            listOf(Finish.NORMAL, Finish.REVERSE),
            search("energy").items.single().availableFinishes
        )
    }

    @Test
    fun noMatch_isAnEmptyPage() = runTest {
        assertTrue(search("zzz").items.isEmpty())
    }

    @Test
    fun searchScenarios_failLikeTheirWords() = runTest {
        suspend fun failure(word: String) =
            (repository.search(word, 1) as SearchResult.Failed).failure

        assertEquals(RequestFailure.NETWORK, failure("offline"))
        assertEquals(RequestFailure.SERVER, failure("servererror"))
        assertEquals(RequestFailure.TOO_MANY_REQUESTS, failure("toomany"))
        assertEquals(RequestFailure.SESSION_EXPIRED, failure("unauthorized"))
    }

    @Test
    fun aKnownName_isFound() = runTest {
        val found = verify("eevee") as VerifyResult.Found

        assertEquals(listOf("Eevee"), found.cards.map { it.name })
    }

    @Test
    fun anUnknownName_isAbsentWithAVerificationId() = runTest {
        val absent = verify(" Pikachu des Alpes ") as VerifyResult.Absent

        assertEquals(MockCatalogData.verificationIdFor("Pikachu des Alpes"), absent.verificationId)
    }

    @Test
    fun theProviderDown_isUnavailableNotAbsent() = runTest {
        assertEquals(VerifyResult.Unavailable, verify("Unavailable"))
    }

    @Test
    fun aBlankOrTooLongName_isRejected() = runTest {
        assertEquals(
            VerifyResult.Rejected(mapOf(LocalCardField.NAME to LocalCardError.REQUIRED)),
            repository.verify(LocalCardDraft(name = " "))
        )
        // The mock mirrors the server's own limit, which the app already checks before sending.
        assertEquals(
            VerifyResult.Rejected(mapOf(LocalCardField.NAME to LocalCardError.TOO_LONG)),
            repository.verify(LocalCardDraft(name = "a".repeat(101)))
        )
    }

    @Test
    fun verifyScenarios_failLikeTheirNames() = runTest {
        suspend fun failure(name: String) = (verify(name) as VerifyResult.Failed).failure

        assertEquals(RequestFailure.NETWORK, failure("offline"))
        assertEquals(RequestFailure.SERVER, failure("servererror"))
        assertEquals(RequestFailure.TOO_MANY_REQUESTS, failure("toomany"))
        assertEquals(RequestFailure.SESSION_EXPIRED, failure("unauthorized"))
    }

    @Test
    fun results_areRankedByRelevance() = runTest {
        val names = search("ch").items.map { it.name }

        assertEquals("Charizard ex", names.first())
        assertEquals("Pikachu", names[names.indexOf("Pikachu")])
        assertTrue(names.indexOf("Charizard ex") < names.indexOf("Pikachu"))
    }

    @Test
    fun aWordStart_beatsAMiddleMatch() = runTest {
        val names = search("re").items.map { it.name }

        assertTrue(names.indexOf("Professor's Research") < names.indexOf("Flareon"))
    }
}
