package ca.cstjean.pokeledger.data.inventory

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.LocalCardDraft
import ca.cstjean.pokeledger.domain.catalog.LocalCardError
import ca.cstjean.pokeledger.domain.catalog.LocalCardField
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.CreateCardResult
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.domain.inventory.QuantityError
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The simulated inventory goes through the same repository mapping as the real one. */
// Robolectric: the scenarios that fail go through ApiCaller, which logs with android.util.Log.
@RunWith(AndroidJUnit4::class)
class MockInventoryRepositoryTest {
    private val json = NetworkModule.json()
    private val repository =
        InventoryRepositoryImpl(MockInventoryApi(json, latencyMillis = 0), ApiCaller(json))
    private val eevee = "mock-card-eevee"
    private val charizard = "mock-card-charizard"

    private suspend fun items(): List<Possession> =
        (repository.list(1) as InventoryResult.Success).possessions.items

    private fun added(result: AddResult) = (result as AddResult.Success).possession

    @Test
    fun theInventoryStartsEmpty() = runTest {
        val result = repository.list(1) as InventoryResult.Success

        assertTrue(result.possessions.items.isEmpty())
        assertEquals(0, result.possessions.total)
        assertFalse(result.possessions.hasMore)
    }

    @Test
    fun addingTheSameCardAndFinish_accumulates() = runTest {
        val first = added(repository.add(eevee, Finish.HOLO, 2))
        val second = added(repository.add(eevee, Finish.HOLO, 3))

        assertEquals(2, first.quantity)
        assertEquals(5, second.quantity)
        assertEquals(first.id, second.id)
        assertEquals(listOf(second), items())
    }

    @Test
    fun anotherFinish_isAnotherPossession() = runTest {
        repository.add(eevee, Finish.HOLO, 1)
        repository.add(eevee, Finish.NORMAL, 4)

        assertEquals(
            listOf(Finish.HOLO to 1, Finish.NORMAL to 4).sortedBy { it.first.apiValue },
            items().map { it.finish to it.quantity }
        )
    }

    @Test
    fun quantitiesAboveTenThousand_areAccepted() = runTest {
        assertEquals(50_000, added(repository.add(eevee, Finish.NORMAL, 50_000)).quantity)
    }

    @Test
    fun aRefusedAddition_changesNothing() = runTest {
        assertEquals(
            AddResult.InvalidQuantity(QuantityError.NOT_POSITIVE),
            repository.add(eevee, Finish.NORMAL, 0)
        )
        assertEquals(AddResult.FinishNotAvailable, repository.add(charizard, Finish.NORMAL, 1))
        assertEquals(AddResult.CardNotFound, repository.add("unknown", Finish.NORMAL, 1))

        assertTrue(items().isEmpty())
    }

    @Test
    fun overflow_isRefusedAndKeepsTheTotal() = runTest {
        repository.add(eevee, Finish.NORMAL, Int.MAX_VALUE)

        assertEquals(AddResult.QuantityOverflow, repository.add(eevee, Finish.NORMAL, 1))
        assertEquals(Int.MAX_VALUE, items().single().quantity)
    }

    @Test
    fun scenarioCards_failLikeTheirNames() = runTest {
        suspend fun failure(cardId: String) =
            (repository.add(cardId, Finish.NORMAL, 1) as AddResult.Failed).failure

        assertEquals(RequestFailure.NETWORK, failure(MockCatalogData.CARD_OFFLINE))
        assertEquals(RequestFailure.SERVER, failure(MockCatalogData.CARD_SERVER_ERROR))
        assertEquals(
            RequestFailure.TOO_MANY_REQUESTS,
            failure(MockCatalogData.CARD_TOO_MANY_REQUESTS)
        )
        assertEquals(RequestFailure.SESSION_EXPIRED, failure(MockCatalogData.CARD_UNAUTHORIZED))
        assertTrue(items().isEmpty())
    }

    @Test
    fun theListIsPaginated() = runTest {
        val real = MockCatalogData.cards.filterNot { it.name.endsWith("Test Card") }.take(11)
        real.forEach { repository.add(it.id, Finish.fromApi(it.availableFinishes.first())!!, 1) }

        val first = (repository.list(1) as InventoryResult.Success).possessions
        val second = (repository.list(2) as InventoryResult.Success).possessions

        assertEquals(10, first.items.size)
        assertTrue(first.hasMore)
        assertEquals(1, second.items.size)
        assertFalse(second.hasMore)
    }

    @Test
    fun changingTheFinish_movesThePossession() = runTest {
        val holo = added(repository.add(eevee, Finish.HOLO, 2))

        val result = repository.changeFinish(holo.id, Finish.REVERSE) as ChangeFinishResult.Success

        assertEquals(holo.id, result.possession.id)
        assertEquals(Finish.REVERSE, result.possession.finish)
        assertEquals(listOf(result.possession), items())
    }

    @Test
    fun changingToAnOwnedFinish_mergesTheQuantities() = runTest {
        val holo = added(repository.add(eevee, Finish.HOLO, 2))
        val normal = added(repository.add(eevee, Finish.NORMAL, 3))

        val result = repository.changeFinish(holo.id, Finish.NORMAL) as ChangeFinishResult.Success

        assertEquals(normal.id, result.possession.id)
        assertEquals(5, result.possession.quantity)
        assertEquals(listOf(result.possession), items())
    }

    @Test
    fun mergingPastTheLargestQuantity_isRefused() = runTest {
        val holo = added(repository.add(eevee, Finish.HOLO, 1))
        repository.add(eevee, Finish.NORMAL, Int.MAX_VALUE)

        assertEquals(
            ChangeFinishResult.QuantityOverflow,
            repository.changeFinish(holo.id, Finish.NORMAL)
        )
        assertEquals(2, items().size)
    }

    @Test
    fun theFinishAlreadyHeld_isNotAChange() = runTest {
        val holo = added(repository.add(eevee, Finish.HOLO, 2))

        val result = repository.changeFinish(holo.id, Finish.HOLO) as ChangeFinishResult.Success

        assertEquals(holo, result.possession)
    }

    @Test
    fun aRefusedFinishChange_changesNothing() = runTest {
        val holo = added(repository.add(charizard, Finish.HOLO, 1))

        assertEquals(
            ChangeFinishResult.FinishNotAvailable,
            repository.changeFinish(holo.id, Finish.NORMAL)
        )
        assertEquals(ChangeFinishResult.NotFound, repository.changeFinish("unknown", Finish.HOLO))
        assertEquals(listOf(holo), items())
    }

    @Test
    fun aPersonalCard_isDistinctAndCanBeAdded() = runTest {
        val draft = LocalCardDraft(
            name = " Pikachu des Alpes ",
            collectorNumber = "12/99",
            category = CardCategory.TRAINER,
            rarity = ""
        )

        val card = (
            repository.createLocalCard(
                draft,
                MockCatalogData.verificationIdFor("Pikachu des Alpes")
            )
                as CreateCardResult.Created
            ).card

        assertTrue(card.isLocal)
        assertNull(card.setName)
        assertNull(card.rarity)
        assertEquals("Pikachu des Alpes", card.name)
        assertEquals("12/99", card.collectorNumber)
        assertEquals(CardCategory.TRAINER, card.category)
        assertEquals(Finish.entries, card.availableFinishes)
        assertFalse(MockCatalogData.cards.any { it.id == card.id })
        assertEquals(1, added(repository.add(card.id, Finish.REVERSE, 1)).quantity)
    }

    @Test
    fun aPersonalCard_needsTheVerification() = runTest {
        val draft = LocalCardDraft(name = "Pikachu des Alpes")

        assertEquals(
            CreateCardResult.VerificationRequired,
            repository.createLocalCard(draft, "mock-absent-another-name")
        )
        assertEquals(
            CreateCardResult.Rejected(mapOf(LocalCardField.NAME to LocalCardError.REQUIRED)),
            repository.createLocalCard(LocalCardDraft(name = " "), "whatever")
        )
    }
}
