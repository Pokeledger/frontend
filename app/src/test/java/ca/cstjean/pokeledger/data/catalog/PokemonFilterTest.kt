package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogData
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.CatalogRepository
import ca.cstjean.pokeledger.domain.catalog.PokemonResult
import ca.cstjean.pokeledger.domain.catalog.PokemonSpecies
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.catalog.SharedPokemon
import ca.cstjean.pokeledger.domain.common.RequestFailure
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create

/** The Pokémon filter of the catalogue (P2A26E1-147), and the simulated catalog without fake pictures. */
class PokemonFilterTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val repository =
        CatalogRepositoryImpl(MockCatalogApi(json, latencyMillis = 0), ApiCaller(json))
    private val http = CoreHttpTestSupport()

    @After
    fun tearDown() = http.close()

    @Test
    fun theSimulatedCatalog_hasNoFakePicture() {
        assertTrue(MockCatalogData.cards.all { it.imageSmall == null })
    }

    @Test
    fun thePokemonOfTheCatalog_areListedOnceEach_byPokedexNumber() = runTest {
        val pokemon = (repository.pokemon() as PokemonResult.Success).pokemon

        assertEquals(pokemon.sortedBy { it.pokedexNumber }, pokemon)
        assertEquals(pokemon.size, pokemon.distinctBy { it.pokedexNumber }.size)
        assertTrue(PokemonSpecies(133, "Eevee") in pokemon)
        assertTrue(PokemonSpecies(197, "Umbreon") in pokemon)
    }

    @Test
    fun thePokemonFilter_narrowsToThatPokemon_andCombinesWithTheOthers() = runTest {
        val eevees = repository.browse(CardQuery(pokemon = 133), 1) as SearchResult.Success
        val inPromos = repository.browse(
            CardQuery(pokemon = 133, setId = MockCatalogData.SET_PROMOS),
            1
        )
            as SearchResult.Success

        assertTrue(eevees.cards.items.all { 133 in it.pokedexNumbers })
        assertEquals(3, eevees.cards.total)
        assertEquals(listOf("svp-173"), inPromos.cards.items.map { it.id })
    }

    @Test
    fun aPokemonFilterThatDisagreesWithTheTypedNumber_matchesNothing_withoutARequest() = runTest {
        http.start()
        val remote =
            CatalogRepositoryImpl(http.retrofit().create<CatalogApi>(), ApiCaller(http.json))
        val query = CardQuery(text = "25", field = SearchField.POKEDEX_NUMBER, pokemon = 133)

        val result = remote.browse(query, 1) as SearchResult.Success

        assertEquals(0, result.cards.total)
        assertEquals(0, http.server.requestCount)
        assertEquals(25, CardQuery("25", SearchField.POKEDEX_NUMBER).pokedexFilter)
        assertEquals(133, CardQuery("133", SearchField.POKEDEX_NUMBER, pokemon = 133).pokedexFilter)
    }

    @Test
    fun overHttp_thePokemonAreCleaned_andAFailureIsKept() = runTest {
        http.start()
        val remote =
            CatalogRepositoryImpl(http.retrofit().create<CatalogApi>(), ApiCaller(http.json))
        http.enqueue(
            200,
            """{"items":[{"nationalPokedexNumber":133,"name":" Eevee "},""" +
                """{"nationalPokedexNumber":25,"name":"Pikachu"},""" +
                """{"nationalPokedexNumber":133,"name":"Eevee ex"},""" +
                """{"nationalPokedexNumber":0,"name":"Nobody"},""" +
                """{"nationalPokedexNumber":7,"name":" "}]}"""
        )
        http.enqueue(500, "{}")
        http.enqueueError(400, "VALIDATION_FAILED")

        assertEquals(
            PokemonResult.Success(
                listOf(PokemonSpecies(25, "Pikachu"), PokemonSpecies(133, "Eevee"))
            ),
            remote.pokemon()
        )
        assertEquals("/pokemon", http.server.takeRequest().url.encodedPath)
        assertEquals(PokemonResult.Failed(RequestFailure.SERVER), remote.pokemon())
        assertEquals(PokemonResult.Failed(RequestFailure.SERVER), remote.pokemon())
    }

    @Test
    fun theSharedList_isReadOnce_untilForced() = runTest {
        var calls = 0
        val counting = object : CatalogRepository by repository {
            override suspend fun pokemon(): PokemonResult {
                calls++
                return repository.pokemon()
            }
        }
        val shared = SharedPokemon(counting)

        shared.get()
        shared.get()
        shared.get(force = true)

        assertEquals(2, calls)
    }
}
