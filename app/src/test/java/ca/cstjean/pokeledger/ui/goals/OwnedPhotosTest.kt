package ca.cstjean.pokeledger.ui.goals

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.OwnedPhotos
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OwnedPhotosTest {
    private val inventory = FakeInventoryRepository()
    private val photos = OwnedPhotos(inventory)
    private val eevee = card("eevee", "Eevee")

    private fun page(vararg possessions: Possession, total: Int = possessions.size) =
        InventoryResult.Success(PagedResult(possessions.toList(), 1, total))

    @Test
    fun noAcquiredCard_readsNothing() = runTest {
        assertEquals(emptyMap<String, String>(), photos.of(emptySet()))
        assertEquals(emptyList<Int>(), inventory.listCalls)
    }

    @Test
    fun theInventoryIsRead_pageByPage_untilItsTotal() = runTest {
        inventory.listResult =
            page(Possession("p1", eevee, Finish.NORMAL, 1, photoUrl = "https://p/1"), total = 120)

        val result = photos.of(setOf("eevee"))

        // 120 possessions, 50 a page: three pages.
        assertEquals(listOf(1, 2, 3), inventory.listCalls)
        assertEquals(listOf(50, 50, 50), inventory.pageSizes)
        assertEquals(mapOf("eevee" to "https://p/1"), result)
    }

    @Test
    fun theCopyChosenToShowTheCard_givesItsPhoto_otherwiseTheHoloOne() = runTest {
        inventory.listResult = page(
            Possession("p1", eevee, Finish.NORMAL, 1, photoUrl = "https://p/normal"),
            Possession("p2", eevee, Finish.HOLO, 1, photoUrl = "https://p/holo")
        )
        assertEquals(mapOf("eevee" to "https://p/holo"), photos.of(setOf("eevee")))

        inventory.listResult = page(
            Possession(
                "p1",
                eevee,
                Finish.NORMAL,
                1,
                photoUrl = "https://p/normal",
                isCover = true
            ),
            Possession("p2", eevee, Finish.HOLO, 1, photoUrl = "https://p/holo")
        )
        assertEquals(mapOf("eevee" to "https://p/normal"), photos.of(setOf("eevee")))
    }

    @Test
    fun aCardWithoutPhoto_orNotAsked_orAFailure_givesNoPhoto() = runTest {
        inventory.listResult = page(
            Possession("p1", eevee, Finish.NORMAL, 1),
            Possession("p2", card("umbreon", "Umbreon"), Finish.NORMAL, 1, photoUrl = "https://p/u")
        )
        assertEquals(emptyMap<String, String>(), photos.of(setOf("eevee")))

        inventory.listResult = InventoryResult.Failed(RequestFailure.NETWORK)
        assertEquals(emptyMap<String, String>(), photos.of(setOf("eevee")))
    }
}
