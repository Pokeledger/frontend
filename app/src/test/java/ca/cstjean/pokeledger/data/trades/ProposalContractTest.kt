package ca.cstjean.pokeledger.data.trades

import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.profile.remote.PublicProfileDto
import ca.cstjean.pokeledger.data.trades.remote.ProposalCardDto
import ca.cstjean.pokeledger.data.trades.remote.ProposalDto
import ca.cstjean.pokeledger.data.trades.remote.TradesApi
import ca.cstjean.pokeledger.domain.trades.ProposalItem
import ca.cstjean.pokeledger.domain.trades.TradeResult
import ca.cstjean.pokeledger.domain.trades.carries
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.create

class ProposalContractTest {
    @Test
    fun cardsInReturn_useTheExistingRoute_andADroppedSnapshotIsStillTheCreatedProposal() = runTest {
        val http = CoreHttpTestSupport()
        http.start()
        try {
            val repository =
                TradeRepositoryImpl(http.retrofit().create<TradesApi>(), ApiCaller(http.json))
            val profile = PublicProfileDto("requester", "Ash", "public")
            val old =
                ProposalDto(
                    "proposal",
                    "offer",
                    profile,
                    profile.copy(id = "owner"),
                    1,
                    "pending",
                    0
                )
            http.enqueue(201, http.json.encodeToString(old))
            val items = listOf(ProposalItem("my-copy", 2))
            // A server without the extension created the plain proposal: it is returned, never a failure.
            val plain = repository.propose("offer", 1, items) as TradeResult.Success
            assertEquals("proposal", plain.value.id)
            assertFalse(plain.value.carries(items))
            val request = http.server.takeRequest()
            assertEquals("/trade-proposals", request.url.encodedPath)
            val sent = http.json.parseToJsonElement(request.body!!.utf8()).jsonObject
            val item = sent.getValue("offeredItems").jsonArray.single().jsonObject
            assertEquals("my-copy", item.getValue("itemId").jsonPrimitive.content)
            assertEquals("2", item.getValue("quantity").jsonPrimitive.content)
            val updated = old.copy(
                offeredCards = listOf(ProposalCardDto(CatalogCardDto("card", "Eevee"), "holo", 2))
            )
            http.enqueue(201, http.json.encodeToString(updated))
            val result = repository.propose("offer", 1, items) as TradeResult.Success
            assertEquals("Eevee", result.value.offeredCards.single().card.name)
            assertTrue(result.value.carries(items))
            assertFalse(result.value.carries(emptyList()))
            assertTrue(plain.value.carries(emptyList()))
        } finally {
            http.close()
        }
    }
}
