package ca.cstjean.pokeledger.ui.catalogue

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueRepositoryTest {
    @Test
    fun extensionOptions_areCompleteSupportedAndIndependentOfBrowsing() = runTest {
        val repository = MockCatalogueRepository()
        val expected = MockExtensions.filter { it.supported }
        assertEquals(expected, repository.extensionOptions().value())
        assertEquals(3, repository.extensions(1).value().items.size)
        assertEquals(expected, repository.extensionOptions().value())
        assertTrue(MockCatalogueRepository(MockScenario.Empty).extensionOptions().value().isEmpty())
        val failing = MockCatalogueRepository(MockScenario.Offline)
        assertEquals(CatalogueError.Offline, failing.extensionOptions().error())
        assertEquals(expected, failing.extensionOptions().value())
    }

    @Test
    fun pagination_hasStableDistinctItemsAndTerminalPage() = runTest {
        val repository = MockCatalogueRepository()
        val first = repository.extensions(1).value()
        val second = repository.extensions(first.nextPage!!).value()
        assertEquals(3, first.items.size)
        assertEquals(1, second.items.size)
        assertNull(second.nextPage)
        assertEquals(MockExtensions, first.items + second.items)
        assertFalse(second.items.single().supported)
        assertTrue(repository.extensions(Int.MAX_VALUE).value().items.isEmpty())

        val cards = repository.cards("151", null, 1).value()
        val moreCards = repository.cards("151", null, cards.nextPage!!).value()
        assertEquals(6, (cards.items + moreCards.items).map { it.id }.distinct().size)
        assertNull(moreCards.nextPage)
        assertTrue(repository.cards("151", null, Int.MAX_VALUE).value().items.isEmpty())
        assertEquals(cards.items.first(), repository.card(cards.items.first().id).value())
    }

    @Test
    fun categories_areConsultableAndNamesStayEnglish() = runTest {
        val repository = MockCatalogueRepository()
        CardCategory.entries.forEach { category ->
            val extension = if (category == CardCategory.Promo) "promos" else "151"
            val page = repository.cards(extension, category, 1).value()
            assertTrue(page.items.isNotEmpty())
            assertTrue(page.items.all { it.category == category })
        }
        assertEquals("Eevee", repository.card("mock-151-133").value().name)
        assertTrue(repository.cards("pre", CardCategory.Energy, 1).value().items.isEmpty())
    }

    @Test
    fun invalidRequestsAndUnsupportedExtensions_areExplicitFailures() = runTest {
        val repository = MockCatalogueRepository()
        assertEquals(CatalogueError.InvalidRequest, repository.extensions(0).error())
        assertEquals(CatalogueError.InvalidRequest, repository.cards("151", null, -1).error())
        assertEquals(CatalogueError.InvalidRequest, repository.cards("unknown", null, 1).error())
        assertEquals(CatalogueError.InvalidRequest, repository.card("").error())
        assertEquals(CatalogueError.Forbidden, repository.cards("unsupported", null, 1).error())
    }

    @Test
    fun errorOfflineAndRefusal_canBeRetriedAtEveryLevel() = runTest {
        mapOf(
            MockScenario.Error to CatalogueError.Unavailable,
            MockScenario.Offline to CatalogueError.Offline,
            MockScenario.Forbidden to CatalogueError.Forbidden
        ).forEach { (scenario, expected) ->
            val repository = MockCatalogueRepository(scenario)
            assertEquals(expected, repository.extensions(1).error())
            assertTrue(repository.extensions(1).value().items.isNotEmpty())
            assertEquals(expected, repository.cards("151", null, 1).error())
            assertTrue(repository.cards("151", null, 1).value().items.isNotEmpty())
            assertEquals(expected, repository.card("mock-151-133").error())
            assertEquals("Eevee", repository.card("mock-151-133").value().name)
        }
    }

    @Test
    fun emptyAndMissingData_useTheSameContract() = runTest {
        val empty = MockCatalogueRepository(MockScenario.Empty)
        assertEquals(
            CataloguePage<CatalogueExtension>(emptyList(), null),
            empty.extensions(1).value()
        )
        assertTrue(empty.cards("151", null, 1).value().items.isEmpty())
        val repository = MockCatalogueRepository(MockScenario.MissingData)
        val card = repository.card("mock-151-133").value()
        assertNull(card.collectionNumber)
        assertNull(card.rarity)
        assertNull(card.imageUrl)
        assertNull(card.mockArtworkRes)
        assertTrue(card.finishes.isEmpty())
        assertEquals(card, repository.cards("151", null, 1).value().items.first())
    }

    @Test
    fun filters_combineIgnoreCaseAndDoNotTranslateNames() {
        assertEquals(9, filterCatalogue(MockCards, "", null, null).size)
        assertEquals(2, filterCatalogue(MockCards, " eeVEE ", null, null).size)
        assertEquals(3, filterCatalogue(MockCards, "", CardRarity.Rare, CardFinish.Reverse).size)
        assertTrue(filterCatalogue(MockCards, "Évoli", null, null).isEmpty())
        assertTrue(filterCatalogue(MockCards, "Eevee", CardRarity.Rare, CardFinish.Holo).isEmpty())
        assertTrue(
            filterCatalogue(
                listOf(MockCards.first().copy(name = null)),
                "",
                null,
                null
            ).isNotEmpty()
        )
    }

    @Test
    fun pageValidation_rejectsCyclesDuplicatesBlankIdsAndEmptyContinuation() {
        fun valid(
            items: List<String>,
            next: Int? = null,
            previous: List<String> = emptyList(),
            page: Int = 1
        ) = CataloguePage(items, next).isValid(page, previous) { it }

        assertTrue(valid(listOf("1"), next = 2))
        assertTrue(valid(emptyList()))
        assertFalse(valid(listOf("1"), next = 1))
        assertFalse(valid(emptyList(), next = 2))
        assertFalse(valid(listOf("1", "1")))
        assertFalse(valid(listOf("")))
        assertFalse(valid(listOf("1"), previous = listOf("1")))
        assertFalse(valid(listOf("1"), page = 0))
    }
}

internal fun <T> CatalogueResponse<T>.value(): T = when (this) {
    is CatalogueResponse.Success -> value
    is CatalogueResponse.Failure -> error("Expected success, received $error")
}

internal fun CatalogueResponse<*>.error(): CatalogueError = when (this) {
    is CatalogueResponse.Success -> error("Expected failure, received $value")
    is CatalogueResponse.Failure -> error
}
