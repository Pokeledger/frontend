package ca.cstjean.pokeledger.ui.catalogue

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueSearchRepositoryTest {
    private val repository = MockCatalogueRepository()

    @Test
    fun name_findsEnglishNamesAcrossExtensions() = runTest {
        assertEquals(
            listOf("mock-151-133", "mock-promo-eevee"),
            ids(CatalogueSearchQuery(text = "eEv"))
        )
        assertEquals(emptyList<String>(), ids(CatalogueSearchQuery(text = "Évoli")))
    }

    @Test
    fun pokedexNumber_keepsEveryCandidateOfTheSpecies() = runTest {
        assertEquals(
            listOf("mock-151-133", "mock-promo-eevee"),
            ids(pokedex("133"))
        )
        assertEquals(listOf("mock-pre-034"), ids(pokedex("0196")))
        assertEquals(emptyList<String>(), ids(pokedex("25")))
    }

    @Test
    fun collectionNumber_matchesPrintedNumbers() = runTest {
        assertEquals(listOf("mock-151-133"), ids(collection("133")))
        assertEquals(listOf("mock-151-133"), ids(collection("133/165")))
        assertEquals(listOf("mock-pre-034"), ids(collection("34")))
    }

    @Test
    fun filters_combineWithTextAndWithoutText() = runTest {
        assertEquals(
            listOf("mock-promo-eevee"),
            ids(CatalogueSearchQuery(text = "Eevee", category = CardCategory.Promo))
        )
        assertEquals(
            listOf("mock-151-133"),
            ids(CatalogueSearchQuery(text = "Eevee", extensionId = "151"))
        )
        assertEquals(
            listOf("mock-151-159"),
            ids(CatalogueSearchQuery(extensionId = "151", category = CardCategory.Trainer))
        )
        assertEquals(
            emptyList<String>(),
            ids(pokedex("133").copy(extensionId = "pre"))
        )
        assertEquals(emptyList<String>(), ids(CatalogueSearchQuery()))
    }

    @Test
    fun pagination_isStableAndTerminal() = runTest {
        val query = CatalogueSearchQuery(text = "e")
        val first = repository.search(query, 1).value()
        val second = repository.search(query, first.nextPage!!).value()
        val third = repository.search(query, second.nextPage!!).value()
        val ids = (first.items + second.items + third.items).map { it.id }
        assertEquals(MockCards.filter { it.name!!.contains("e", true) }.map { it.id }, ids)
        assertNull(third.nextPage)
        assertTrue(repository.search(query, Int.MAX_VALUE).value().items.isEmpty())
    }

    @Test
    fun invalidRequests_areRejected() = runTest {
        assertEquals(CatalogueError.InvalidRequest, failure(CatalogueSearchQuery(text = "e"), 0))
        assertEquals(CatalogueError.InvalidRequest, failure(pokedex("abc")))
        assertEquals(
            CatalogueError.InvalidRequest,
            failure(CatalogueSearchQuery(extensionId = "unknown"))
        )
        assertEquals(
            CatalogueError.Forbidden,
            failure(CatalogueSearchQuery(extensionId = "unsupported"))
        )
    }

    @Test
    fun scenarios_failOnceThenRecover() = runTest {
        mapOf(
            MockScenario.Error to CatalogueError.Unavailable,
            MockScenario.Offline to CatalogueError.Offline,
            MockScenario.Forbidden to CatalogueError.Forbidden
        ).forEach { (scenario, error) ->
            val failing = MockCatalogueRepository(scenario)
            val query = CatalogueSearchQuery(text = "Eevee")
            assertEquals(error, (failing.search(query, 1) as CatalogueResponse.Failure).error)
            assertEquals(2, failing.search(query, 1).value().items.size)
        }
        val empty = MockCatalogueRepository(MockScenario.Empty)
        assertTrue(empty.search(CatalogueSearchQuery(text = "Eevee"), 1).value().items.isEmpty())
        val missing = MockCatalogueRepository(MockScenario.MissingData)
        val card = missing.search(collection("133"), 1).value().items.single()
        assertNull(card.collectionNumber)
        assertEquals(setOf(133), card.pokedexNumbers)
    }

    private suspend fun ids(query: CatalogueSearchQuery): List<String> {
        val items = mutableListOf<String>()
        var page: Int? = 1
        while (page != null) {
            val result = repository.search(query, page).value()
            items += result.items.map { it.id }
            page = result.nextPage
        }
        return items
    }

    private suspend fun failure(query: CatalogueSearchQuery, page: Int = 1): CatalogueError =
        (repository.search(query, page) as CatalogueResponse.Failure).error

    private fun pokedex(text: String) =
        CatalogueSearchQuery(text = text, field = CatalogueSearchField.PokedexNumber)

    private fun collection(text: String) =
        CatalogueSearchQuery(text = text, field = CatalogueSearchField.CollectionNumber)
}
