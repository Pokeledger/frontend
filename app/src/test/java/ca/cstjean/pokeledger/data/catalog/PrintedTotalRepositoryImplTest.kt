package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.catalog.remote.CardSetDto
import ca.cstjean.pokeledger.data.catalog.remote.CardSetListDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogPageDto
import ca.cstjean.pokeledger.data.catalog.remote.PokemonListDto
import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.collectorNumberWith
import ca.cstjean.pokeledger.domain.catalog.printedNumberWith
import ca.cstjean.pokeledger.domain.catalog.wantsPrintedTotal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class PrintedTotalRepositoryImplTest {
    private data class Count(val setId: String?, val rarity: String?, val secret: Boolean?)

    /** Answers a `total` per (set, rarity) among the cards that are not secret; records each read. */
    private class FakeCatalog(private val totals: Map<Pair<String, String?>, Int>) : CatalogApi {
        val reads = mutableListOf<Count>()
        var failing = false
        var sets: List<CardSetDto> = emptyList()

        override suspend fun cards(
            name: String?,
            setId: String?,
            rarity: String?,
            supertype: String?,
            number: String?,
            nationalPokedexNumber: Int?,
            finish: String?,
            page: Int,
            pageSize: Int,
            secret: Boolean?,
            type: String?,
            sort: String?
        ): Response<CatalogPageDto> {
            reads += Count(setId, rarity, secret)
            if (failing) return Response.error(503, "{}".toResponseBody())
            val total = totals[setId.orEmpty() to rarity] ?: 0
            return Response.success(CatalogPageDto(emptyList(), page, pageSize, total))
        }

        override suspend fun card(cardId: String): Response<CatalogCardDto> = error("unused")
        override suspend fun sets(name: String?, sort: String?): Response<CardSetListDto> =
            Response.success(CardSetListDto(sets.filter { it.name.contains(name.orEmpty(), true) }))
        override suspend fun pokemon(
            name: String?,
            nationalPokedexNumber: Int?
        ): Response<PokemonListDto> = error("unused")
        override suspend fun matchCards(
            name: String?,
            collectorNumber: String?,
            pokedexNumber: Int?,
            page: Int,
            pageSize: Int
        ): Response<CatalogPageDto> = error("unused")
    }

    private fun card(
        number: String? = "133",
        setId: String? = "sv3pt5",
        setName: String? = "151",
        isLocal: Boolean = false
    ) = CatalogCard(
        id = "c-$number",
        name = "Eevee",
        collectorNumber = number,
        setName = setName,
        category = CardCategory.POKEMON,
        rarity = "Common",
        availableFinishes = Finish.entries,
        isLocal = isLocal,
        setId = setId
    )

    @Test
    fun theTotalIsTheCardsNotSecret_lessTheShinyVault_countedOncePerExtension() = runTest {
        val catalog = FakeCatalog(
            mapOf(
                ("sv4pt5" to null) to 223,
                ("sv4pt5" to "Shiny Rare") to 120,
                ("sv4pt5" to "Shiny Ultra Rare") to 12
            )
        )
        val totals = PrintedTotalRepositoryImpl(catalog, this)

        totals.request(card("1", "sv4pt5", "Paldean Fates"))
        totals.request(card("2", "sv4pt5", "Paldean Fates"))
        advanceUntilIdle()

        assertEquals(mapOf("sv4pt5" to 91), totals.totals.value)
        assertEquals(3, catalog.reads.size)
        assertTrue(catalog.reads.all { it.secret == false && it.setId == "sv4pt5" })
    }

    @Test
    fun aFailedCount_showsNothing_andIsAskedAgain() = runTest {
        val catalog = FakeCatalog(mapOf(("sv3pt5" to null) to 165)).apply { failing = true }
        val totals = PrintedTotalRepositoryImpl(catalog, this)

        totals.request(card())
        advanceUntilIdle()
        assertEquals(emptyMap<String, Int>(), totals.totals.value)

        catalog.failing = false
        totals.request(card())
        advanceUntilIdle()
        assertEquals(mapOf("sv3pt5" to 165), totals.totals.value)
    }

    @Test
    fun anEmptyCount_isNoTotal() = runTest {
        val totals = PrintedTotalRepositoryImpl(FakeCatalog(emptyMap()), this)
        totals.request(card())
        advanceUntilIdle()
        assertEquals(emptyMap<String, Int>(), totals.totals.value)
    }

    @Test
    fun onlyADigitNumberOfAnExtensionThatIsNotAPromo_wantsATotal() {
        assertTrue(card("133").wantsPrintedTotal())
        assertTrue(card("001").wantsPrintedTotal())
        assertFalse(card("133/165").wantsPrintedTotal())
        assertFalse(card("TG05").wantsPrintedTotal())
        assertFalse(card("SWSH001").wantsPrintedTotal())
        assertFalse(card(null).wantsPrintedTotal())
        assertFalse(card(setId = null).wantsPrintedTotal())
        assertFalse(card(isLocal = true).wantsPrintedTotal())
        assertFalse(card(setName = "SV Black Star Promos").wantsPrintedTotal())
    }

    @Test
    fun theNumberGetsItsTotalOnlyOnceKnown() = runTest {
        val catalog = FakeCatalog(emptyMap())
        val totals = PrintedTotalRepositoryImpl(catalog, this)
        totals.request(card("TG05"))
        totals.request(card(setName = "SV Black Star Promos"))
        advanceUntilIdle()
        assertTrue(catalog.reads.isEmpty())

        assertEquals("133", card().collectorNumberWith(emptyMap()))
        assertEquals("133/165", card().collectorNumberWith(mapOf("sv3pt5" to 165)))
        assertEquals("205/165", card("205").collectorNumberWith(mapOf("sv3pt5" to 165)))
        assertEquals("TG05", card("TG05").collectorNumberWith(mapOf("sv3pt5" to 165)))
    }

    @Test
    fun byName_theOnlyExtensionWithThatExactName_givesItsTotal() = runTest {
        val catalog = FakeCatalog(
            mapOf(
                ("base2" to null) to 64,
                ("x1" to null) to 10,
                ("x2" to null) to 12
            )
        )
        catalog.sets = listOf(
            CardSetDto("base2", "Jungle"),
            CardSetDto("jungle-tg", "Jungle Trainer Gallery"),
            CardSetDto("x1", "Twin"),
            CardSetDto("x2", "Twin")
        )
        val totals = PrintedTotalRepositoryImpl(catalog, this)

        totals.requestByName("Jungle")
        totals.requestByName("Twin")
        totals.requestByName("SV Black Star Promos")
        advanceUntilIdle()

        // « Jungle Trainer Gallery » contains the name but is not it; two « Twin » give no total.
        assertEquals(mapOf("Jungle" to 64), totals.totalsByName.value)
        assertEquals("51/64", printedNumberWith("Jungle", "51", totals.totalsByName.value))
        assertEquals("51", printedNumberWith("Twin", "51", totals.totalsByName.value))
        assertEquals("TG05", printedNumberWith("Jungle", "TG05", totals.totalsByName.value))
    }
}
