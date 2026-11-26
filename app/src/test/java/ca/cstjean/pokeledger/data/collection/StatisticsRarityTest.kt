package ca.cstjean.pokeledger.data.collection

import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.collection.remote.CollectionToolsApi
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.domain.collection.RarityStatistic
import ca.cstjean.pokeledger.domain.collection.StatisticsResult
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.create

class StatisticsRarityTest {
    private val http = CoreHttpTestSupport()

    @Before fun start() = http.start()

    @After fun close() = http.close()

    @Test
    fun theProvidersNone_isCountedWithTheUnknownRarities_onOneLine() = runTest {
        http.enqueue(
            200,
            """{"copies":6,"distinctCards":4,"references":4,"duplicates":2,"byRarity":[""" +
                """{"rarity":"Common","copies":3,"distinctCards":1},""" +
                """{"rarity":"None","copies":1,"distinctCards":1},""" +
                """{"copies":2,"distinctCards":2}],"sets":[]}"""
        )
        val tools = CollectionToolsRepositoryImpl(
            http.retrofit().create<CollectionToolsApi>(),
            ApiCaller(http.json),
            InventoryChanges()
        )

        val result = tools.statistics(null, null, null) as StatisticsResult.Success

        assertEquals(
            listOf(RarityStatistic("Common", 3, 1), RarityStatistic(null, 3, 3)),
            result.statistics.byRarity
        )
    }
}
