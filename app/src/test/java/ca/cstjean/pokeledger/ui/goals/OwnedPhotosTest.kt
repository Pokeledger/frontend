package ca.cstjean.pokeledger.ui.goals

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.PagedResult
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.goals.OwnedPhotos
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.InventoryRepository
import ca.cstjean.pokeledger.domain.inventory.InventoryResult
import ca.cstjean.pokeledger.domain.inventory.Possession
import ca.cstjean.pokeledger.ui.addcard.FakeInventoryRepository
import ca.cstjean.pokeledger.ui.addcard.card
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnedPhotosTest {
    private val inventory = FakeInventoryRepository()
    private val changes = InventoryChanges()
    private var clock = 0L
    private val photos = OwnedPhotos(inventory, changes) { clock }
    private val eevee = card("eevee", "Eevee")
    private val eeveePhoto = Possession("p1", eevee, Finish.NORMAL, 1, photoUrl = "https://p/1")

    private fun page(vararg possessions: Possession, total: Int = possessions.size) =
        InventoryResult.Success(PagedResult(possessions.toList(), 1, total))

    private fun pagedInventory() = object : InventoryRepository by inventory {
        override suspend fun list(
            page: Int,
            filter: InventoryFilter,
            pageSize: Int
        ): InventoryResult {
            inventory.list(page, filter, pageSize)
            val start = (page - 1) * pageSize
            val items = (start until minOf(start + pageSize, 120)).map {
                eeveePhoto.copy(id = "p$it")
            }
            return InventoryResult.Success(PagedResult(items, page, 120))
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun photoReadsUseAtMostFourConcurrentPages() = runTest {
        var active = 0
        var maximum = 0
        val paged = object : InventoryRepository by inventory {
            override suspend fun list(
                page: Int,
                filter: InventoryFilter,
                pageSize: Int
            ): InventoryResult {
                active++
                maximum = maxOf(maximum, active)
                delay(100)
                active--
                val items = (1..50).map { eeveePhoto.copy(id = "$page-$it") }
                return InventoryResult.Success(PagedResult(items, page, 450))
            }
        }
        val reader = OwnedPhotos(paged, changes) { clock }
        assertTrue(reader.of(setOf("eevee")).complete)
        assertEquals(4, maximum)
        assertEquals(300L, testScheduler.currentTime)
    }

    @Test
    fun noAcquiredCard_readsNothing() = runTest {
        assertEquals(OwnedPhotos.Result(emptyMap(), complete = true), photos.of(emptySet()))
        assertEquals(emptyList<Int>(), inventory.listCalls)
    }

    @Test
    fun theInventoryIsRead_pageByPage_untilItsTotal() = runTest {
        inventory.listResult = page(eeveePhoto, total = 120)

        val result = OwnedPhotos(pagedInventory(), changes) { clock }.of(setOf("eevee"))

        // 120 possessions, 50 a page: three pages.
        assertEquals(listOf(1, 2, 3), inventory.listCalls)
        assertEquals(listOf(50, 50, 50), inventory.pageSizes)
        assertEquals(mapOf("eevee" to "https://p/1"), result.photos)
        assertTrue(result.complete)
    }

    @Test
    fun aCompleteReading_isKept_untilTheInventoryChangesOrAPullAsksAgain() = runTest {
        inventory.listResult = page(eeveePhoto)

        photos.of(setOf("eevee"))
        photos.of(setOf("eevee"))
        assertEquals("shown again: nothing read", listOf(1), inventory.listCalls)

        changes.changed()
        photos.of(setOf("eevee"))
        assertEquals("the inventory changed in the app", listOf(1, 1), inventory.listCalls)

        photos.of(setOf("eevee"), refresh = true)
        assertEquals("a pull reads it again", listOf(1, 1, 1), inventory.listCalls)
    }

    @Test
    fun theCopyChosenToShowTheCard_givesItsPhoto_otherwiseTheHoloOne() = runTest {
        inventory.listResult = page(
            Possession("p1", eevee, Finish.NORMAL, 1, photoUrl = "https://p/normal"),
            Possession("p2", eevee, Finish.HOLO, 1, photoUrl = "https://p/holo")
        )
        assertEquals(mapOf("eevee" to "https://p/holo"), photos.of(setOf("eevee")).photos)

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
        assertEquals(
            mapOf("eevee" to "https://p/normal"),
            photos.of(setOf("eevee"), refresh = true).photos
        )
    }

    @Test
    fun aCardWithoutPhoto_orNotAsked_givesNoPhoto() = runTest {
        inventory.listResult = page(
            Possession("p1", eevee, Finish.NORMAL, 1),
            Possession("p2", card("umbreon", "Umbreon"), Finish.NORMAL, 1, photoUrl = "https://p/u")
        )
        assertEquals(emptyMap<String, String>(), photos.of(setOf("eevee")).photos)
    }

    @Test
    fun aFailedReading_isPartial_andNotKept() = runTest {
        inventory.listResult = InventoryResult.Failed(RequestFailure.NETWORK)
        val failed = photos.of(setOf("eevee"))
        assertFalse(failed.complete)
        assertEquals(emptyMap<String, String>(), failed.photos)

        inventory.listResult = page(eeveePhoto)
        assertEquals(mapOf("eevee" to "https://p/1"), photos.of(setOf("eevee")).photos)
        assertEquals("the failure was not kept: read again", listOf(1, 1), inventory.listCalls)
    }

    @Test
    fun aReading_isNotServedPastItsMaxAge_theSignedUrlsMayHaveExpired() = runTest {
        inventory.listResult = page(eeveePhoto)

        photos.of(setOf("eevee"))
        clock = 4 * 60 * 1000L
        photos.of(setOf("eevee"))
        assertEquals("four minutes: still kept", listOf(1), inventory.listCalls)

        clock = 5 * 60 * 1000L
        photos.of(setOf("eevee"))
        assertEquals("five minutes: read again", listOf(1, 1), inventory.listCalls)
    }

    @Test
    fun theAgeOfAReading_countsFromItsStart_notFromItsLastPage() = runTest {
        // Each page takes two minutes: three pages, six minutes.
        val slow = OwnedPhotos(pagedInventory(), changes) {
            inventory.listCalls.size * 2 * 60 * 1000L
        }
        inventory.listResult = page(eeveePhoto, total = 120)

        slow.of(setOf("eevee"))
        slow.of(setOf("eevee"))

        // The first URLs are six minutes old: past the five minutes, the inventory is read again.
        assertEquals(listOf(1, 2, 3, 1, 2, 3), inventory.listCalls)
    }

    @Test
    fun theNextAccount_neverGetsThePhotosOfThePreviousOne() = runTest {
        inventory.listResult = page(eeveePhoto)
        photos.of(setOf("eevee"))

        // Signed in again on the phone: new ViewModels, so a new reader with nothing kept.
        val other = FakeInventoryRepository().apply { listResult = page() }
        val nextAccount = OwnedPhotos(other, changes) { clock }

        assertEquals(emptyMap<String, String>(), nextAccount.of(setOf("eevee")).photos)
        assertEquals(listOf(1), other.listCalls)
    }
}
