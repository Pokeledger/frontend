package ca.cstjean.pokeledger.data.binders

import ca.cstjean.pokeledger.data.binders.mock.MockBindersApi
import ca.cstjean.pokeledger.data.binders.remote.AddBinderItemDto
import ca.cstjean.pokeledger.data.binders.remote.BinderDto
import ca.cstjean.pokeledger.data.binders.remote.BinderOrderRequestDto
import ca.cstjean.pokeledger.data.binders.remote.BinderSummaryDto
import ca.cstjean.pokeledger.data.binders.remote.CreateBinderDto
import ca.cstjean.pokeledger.data.binders.remote.UpdateBinderDto
import ca.cstjean.pokeledger.data.common.mock.MockSeed
import ca.cstjean.pokeledger.data.common.mock.MockState
import ca.cstjean.pokeledger.data.common.mock.StoredBinder
import ca.cstjean.pokeledger.data.common.mock.StoredBinderEntry
import ca.cstjean.pokeledger.data.common.mock.TestServer
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.ChangeFinishRequestDto
import java.io.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Response

/**
 * The simulated binders service applies the rules of docs/api/binders-contract.md, and refuses what the server
 * would.
 */
class MockBindersApiTest {
    private val test = TestServer(TestServer::emptySeed)
    private val inventory = MockInventoryApi(test.json, test.server, latencyMillis = 0)
    private val api = MockBindersApi(test.json, test.server, latencyMillis = 0)

    @Before
    fun signIn() = runTest { test.signIn() }

    private suspend fun create(name: String = "Famille Évoli"): BinderSummaryDto {
        val response = api.createBinder(CreateBinderDto(name, null))
        assertEquals(201, response.code())
        return response.body()!!
    }

    private suspend fun own(cardId: String, finish: String = "normal", quantity: Int = 1): String =
        inventory.addItem(AddItemRequestDto(cardId, finish, quantity)).body()!!.id

    private suspend fun place(binderId: String, possessionId: String): String {
        val response = api.addItem(binderId, AddBinderItemDto(possessionId, rev(binderId)))
        assertEquals(201, response.code())
        return response.body()!!.entries.single { it.possession.id == possessionId }.id
    }

    // The revision the binder has now (0 when it is unknown): every change sends it.
    private suspend fun rev(id: String): Int = api.getBinder(id, "custom").body()?.revision ?: 0

    private suspend fun binder(id: String, sort: String = "custom"): BinderDto {
        val response = api.getBinder(id, sort)
        assertEquals(200, response.code())
        return response.body()!!
    }

    private fun errorCode(response: Response<*>): String =
        test.json.parseToJsonElement(response.errorBody()!!.string())
            .jsonObject.getValue("code").jsonPrimitive.content

    @Test
    fun theDefaultLatencyConstructorExists() {
        MockBindersApi(test.json, test.server)
    }

    @Test
    fun withoutSession_everyRouteAnswers401() = runTest {
        test.token = null

        assertEquals(401, api.listBinders().code())
        assertEquals(401, api.getBinder("x", "custom").code())
        assertEquals(401, api.createBinder(CreateBinderDto("n", null)).code())
        assertEquals(401, api.updateBinder("x", UpdateBinderDto("n", null, rev("x"))).code())
        assertEquals(401, api.deleteBinder("x").code())
        assertEquals(401, api.addItem("x", AddBinderItemDto("p", rev("x"))).code())
        assertEquals(401, api.removeItem("x", "p", 0).code())
        assertEquals(401, api.reorder("x", BinderOrderRequestDto(emptyList(), rev("x"))).code())
        assertEquals(401, inventory.removeItem("p").code())
    }

    @Test
    fun atTheStart_thereIsNoBinder() = runTest {
        assertTrue(api.listBinders().body()!!.items.isEmpty())
    }

    @Test
    fun aBinder_isCreatedWithItsTrimmedName_andListedByName() = runTest {
        val created = create("  Famille Évoli  ")
        create("À échanger")

        assertEquals("Famille Évoli", created.name)
        assertEquals(0, created.cardCount)
        assertEquals(
            listOf("Famille Évoli", "À échanger"),
            api.listBinders().body()!!.items.map { it.name }
        )
    }

    @Test
    fun twoBindersMayShareAName() = runTest {
        create("Doubles")
        create("Doubles")

        assertEquals(2, api.listBinders().body()!!.items.size)
    }

    @Test
    fun anInvalidName_isRefusedWithItsField_andNothingIsCreated() = runTest {
        listOf(
            "" to "REQUIRED",
            "   " to "REQUIRED",
            "x".repeat(101) to "TOO_LONG"
        ).forEach { (name, code) ->
            val response = api.createBinder(CreateBinderDto(name, null))
            assertEquals(400, response.code())
            assertTrue(
                response.errorBody()!!.string().contains("\"field\":\"name\",\"code\":\"$code\"")
            )
        }
        assertTrue(api.listBinders().body()!!.items.isEmpty())
    }

    @Test
    fun theScenarioNames_makeASaveFail_andNothingIsStored() = runTest {
        try {
            api.createBinder(CreateBinderDto("offline", null))
            fail("expected a network failure")
        } catch (_: IOException) {
            // The simulated outage.
        }
        assertEquals(500, api.createBinder(CreateBinderDto("servererror", null)).code())
        assertEquals(429, api.createBinder(CreateBinderDto("TooMany", null)).code())
        assertEquals(401, api.createBinder(CreateBinderDto("unauthorized", null)).code())
        val kept = create()
        assertEquals(
            500,
            api.updateBinder(kept.id, UpdateBinderDto("servererror", null, rev(kept.id))).code()
        )
        try {
            api.updateBinder(kept.id, UpdateBinderDto("offline", null, rev(kept.id)))
            fail("expected a network failure")
        } catch (_: IOException) {
            // The simulated outage.
        }

        assertEquals(listOf(kept.name), api.listBinders().body()!!.items.map { it.name })
    }

    @Test
    fun rename_changesTheNameOnly() = runTest {
        val created = create()
        val possession = own(EEVEE)
        place(created.id, possession)

        val renamed = api.updateBinder(
            created.id,
            UpdateBinderDto(" Évoli ", null, rev(created.id))
        ).body()!!

        assertEquals("Évoli", renamed.name)
        assertEquals(1, renamed.cardCount)
        assertEquals(1, binder(created.id).entries.size)
    }

    @Test
    fun rename_refusesAnInvalidName_andAnUnknownBinder() = runTest {
        val created = create()

        assertEquals(
            400,
            api.updateBinder(created.id, UpdateBinderDto("", null, rev(created.id))).code()
        )
        assertEquals("Famille Évoli", api.listBinders().body()!!.items.single().name)
        val unknown = api.updateBinder("nope", UpdateBinderDto("x", null, rev("nope")))
        assertEquals(404, unknown.code())
        assertEquals("BINDER_NOT_FOUND", errorCode(unknown))
    }

    @Test
    fun deleting_aBinder_neverRemovesThePossessions() = runTest {
        val created = create()
        val possession = own(EEVEE, quantity = 3)
        place(created.id, possession)

        assertEquals(200, api.deleteBinder(created.id).code())

        assertTrue(api.listBinders().body()!!.items.isEmpty())
        val items = inventory.listItems(1, 50).body()!!.items
        assertEquals(listOf(3), items.map { it.quantity })
        assertEquals(404, api.deleteBinder(created.id).code())
    }

    @Test
    fun aPossession_isPlacedOnce_withoutTouchingItsQuantity() = runTest {
        val created = create()
        val possession = own(EEVEE, "holo", quantity = 5)

        val first = api.addItem(created.id, AddBinderItemDto(possession, rev(created.id)))
        val again = api.addItem(created.id, AddBinderItemDto(possession, rev(created.id)))

        assertEquals(201, first.code())
        assertEquals(1, first.body()!!.entries.single().position)
        assertEquals(409, again.code())
        assertEquals("CARD_ALREADY_IN_BINDER", errorCode(again))
        assertEquals(1, binder(created.id).entries.size)
        assertEquals(5, inventory.listItems(1, 50).body()!!.items.single().quantity)
    }

    @Test
    fun theSamePossession_canBeInSeveralBinders_withTheSameQuantity() = runTest {
        val a = create("A")
        val b = create("B")
        val possession = own(EEVEE, "holo", quantity = 5)

        place(a.id, possession)
        place(b.id, possession)

        assertEquals(1, binder(a.id).entries.size)
        assertEquals(1, binder(b.id).entries.size)
        assertEquals(5, inventory.listItems(1, 50).body()!!.items.single().quantity)
        assertEquals(1, inventory.listItems(1, 50).body()!!.total)
    }

    @Test
    fun aCardNotOwned_orAnUnknownBinder_isRefusedWithoutEffect() = runTest {
        val created = create()

        val notOwned = api.addItem(created.id, AddBinderItemDto("not-mine", rev(created.id)))
        val unknown = api.addItem("nope", AddBinderItemDto(own(EEVEE), rev("nope")))

        assertEquals(404, notOwned.code())
        assertEquals("ITEM_NOT_FOUND", errorCode(notOwned))
        assertEquals(404, unknown.code())
        assertEquals("BINDER_NOT_FOUND", errorCode(unknown))
        assertTrue(binder(created.id).entries.isEmpty())
    }

    @Test
    fun list_withACard_tellsWhichPossessionsOfItEachBinderHolds() = runTest {
        val a = create("A")
        val b = create("B")
        val holo = own(EEVEE, "holo")
        val normal = own(EEVEE, "normal")
        val other = own(PIKACHU)
        place(a.id, holo)
        place(a.id, other)
        place(b.id, normal)

        val items = api.listBinders(EEVEE).body()!!.items.associateBy { it.name }

        assertEquals(listOf(holo), items.getValue("A").possessionIds)
        assertEquals(listOf(normal), items.getValue("B").possessionIds)
        assertEquals(2, items.getValue("A").cardCount)
        assertTrue(api.listBinders().body()!!.items.all { it.possessionIds.isEmpty() })
    }

    @Test
    fun theSorts_areViews_andThePersonalOrderComesBackAfterReloading() = runTest {
        val created = create()
        val jolteon = place(created.id, own(JOLTEON))
        val pikachu = place(created.id, own(PIKACHU))
        val eevee = place(created.id, own(EEVEE))
        val vaporeon = place(created.id, own(VAPOREON))

        assertEquals(
            listOf(jolteon, pikachu, eevee, vaporeon),
            binder(created.id).entries.map {
                it.id
            }
        )
        assertEquals(
            listOf(pikachu, eevee, vaporeon, jolteon),
            binder(created.id, "number").entries.map { it.id }
        )
        val byLineage = binder(created.id, "lineage")
        // The Eevee line first (Eevee, then its evolutions by number); Pikachu, unknown, after.
        assertEquals(listOf(eevee, vaporeon, jolteon, pikachu), byLineage.entries.map { it.id })
        assertEquals(3, byLineage.coverage!!.known)
        assertEquals(4, byLineage.coverage.total)
        assertNull(binder(created.id, "number").coverage)
        // Back to the personal order: nothing was lost, and positions are those of that order.
        val custom = binder(created.id)
        assertEquals(listOf(jolteon, pikachu, eevee, vaporeon), custom.entries.map { it.id })
        assertEquals(listOf(1, 2, 3, 4), custom.entries.map { it.position })
        assertEquals(listOf(2, 3, 4, 1), binder(created.id, "number").entries.map { it.position })
    }

    @Test
    fun anUnknownSort_orBinder_isRefused() = runTest {
        val created = create()

        assertEquals(400, api.getBinder(created.id, "random").code())
        assertEquals(404, api.getBinder("nope", "custom").code())
    }

    @Test
    fun reorder_savesThePersonalOrder_whichSurvivesASortAndAReload() = runTest {
        val created = create()
        val a = place(created.id, own(EEVEE))
        val b = place(created.id, own(VAPOREON))
        val c = place(created.id, own(PIKACHU))

        val saved = api.reorder(created.id, BinderOrderRequestDto(listOf(c, a, b), rev(created.id)))

        assertEquals(200, saved.code())
        assertEquals("custom", saved.body()!!.sort)
        assertEquals(listOf(c, a, b), saved.body()!!.entries.map { it.id })
        binder(created.id, "number")
        assertEquals(listOf(c, a, b), binder(created.id).entries.map { it.id })
        // A new server over the same storage (an app restart) still has the order.
        val restarted = TestServer(TestServer::emptySeed, test.storage)
        restarted.signIn()
        val again = MockBindersApi(restarted.json, restarted.server, latencyMillis = 0)
        assertEquals(
            listOf(c, a, b),
            again.getBinder(created.id, "custom").body()!!.entries.map {
                it.id
            }
        )
    }

    @Test
    fun reorder_mustListExactlyTheCardsOfTheBinder() = runTest {
        val created = create()
        val a = place(created.id, own(EEVEE))
        val b = place(created.id, own(VAPOREON))

        listOf(listOf(a), listOf(a, b, "extra"), listOf(a, a), listOf(a, "other")).forEach { ids ->
            val response = api.reorder(created.id, BinderOrderRequestDto(ids, rev(created.id)))
            assertEquals(400, response.code())
            assertEquals("INVALID_ORDER", errorCode(response))
        }
        assertEquals(404, api.reorder("nope", BinderOrderRequestDto(listOf(a), rev("nope"))).code())
        assertEquals(listOf(a, b), binder(created.id).entries.map { it.id })
    }

    @Test
    fun removingACard_takesItOutOfTheBinderOnly() = runTest {
        val created = create()
        val possession = own(EEVEE, quantity = 2)
        val entry = place(created.id, possession)

        assertTrue(entry.isNotEmpty())
        assertEquals(200, api.removeItem(created.id, possession, rev(created.id)).code())

        assertTrue(binder(created.id).entries.isEmpty())
        assertEquals(2, inventory.listItems(1, 50).body()!!.items.single().quantity)
        val again = api.removeItem(created.id, possession, rev(created.id))
        assertEquals(404, again.code())
        assertEquals("ITEM_NOT_FOUND", errorCode(again))
        assertEquals(404, api.removeItem("nope", possession, 0).code())
    }

    @Test
    fun removingAPossession_takesItOutOfEveryBinder_andLeavesTheOthers() = runTest {
        val a = create("A")
        val b = create("B")
        val eevee = own(EEVEE)
        val pikachu = own(PIKACHU)
        place(a.id, eevee)
        place(b.id, eevee)
        place(b.id, pikachu)

        assertEquals(200, inventory.removeItem(eevee).code())

        assertTrue(binder(a.id).entries.isEmpty())
        assertEquals(listOf(pikachu), binder(b.id).entries.map { it.possession.id })
        assertEquals(listOf(0, 1), api.listBinders().body()!!.items.map { it.cardCount })
        val gone = inventory.removeItem(eevee)
        assertEquals(404, gone.code())
        assertEquals("ITEM_NOT_FOUND", errorCode(gone))
    }

    @Test
    fun changingAFinish_intoOneAlreadyOwned_keepsASinglePlaceInEachBinder() = runTest {
        val onlyMoved = create("OnlyMoved")
        val onlyKept = create("OnlyKept")
        val normal = own(EEVEE, "normal")
        val holo = own(EEVEE, "holo")
        place(onlyMoved.id, normal)
        place(onlyKept.id, holo)

        val merged = inventory.changeFinish(normal, ChangeFinishRequestDto("holo")).body()!!

        assertEquals(holo, merged.id)
        assertEquals(listOf(holo), binder(onlyMoved.id).entries.map { it.possession.id })
        assertEquals(listOf(holo), binder(onlyKept.id).entries.map { it.possession.id })
        assertEquals(2, binder(onlyKept.id).entries.single().possession.quantity)
    }

    @Test
    fun aCard_isPlacedOncePerBinder_whateverTheFinish() = runTest {
        val created = create()
        place(created.id, own(EEVEE, "normal"))

        val other = api.addItem(created.id, AddBinderItemDto(own(EEVEE, "holo"), rev(created.id)))

        assertEquals(409, other.code())
        assertEquals("CARD_ALREADY_IN_BINDER", errorCode(other))
        assertEquals(1, binder(created.id).entries.size)
    }

    @Test
    fun twoPhonesAdding_fromTheSameRevision_bothKeepTheirCard() = runTest {
        val created = create()
        val eevee = own(EEVEE)
        val vaporeon = own(VAPOREON)

        // Both phones read revision 0, then add a different card (Core v0.3.3, P2A26E1-216).
        val first = api.addItem(created.id, AddBinderItemDto(eevee, 0))
        val second = api.addItem(created.id, AddBinderItemDto(vaporeon, 0))

        assertEquals(201, first.code())
        assertEquals(201, second.code())
        assertEquals(2, second.body()!!.revision)
        assertEquals(listOf(eevee, vaporeon), binder(created.id).entries.map { it.possession.id })
    }

    @Test
    fun everyChange_butAnAdd_needsTheCurrentRevision_andRaisesIt() = runTest {
        val created = create()
        assertEquals(0, created.revision)
        val eevee = own(EEVEE)

        val stale = api.addItem(created.id, AddBinderItemDto(eevee, 7))
        assertEquals(201, stale.code())
        assertEquals(1, rev(created.id))
        assertEquals(409, api.updateBinder(created.id, UpdateBinderDto("X", null, 0)).code())
        val coloured = api.updateBinder(created.id, UpdateBinderDto("X", "#1565C0", 1)).body()!!
        assertEquals("#1565C0", coloured.color)
        assertEquals(2, coloured.revision)
        assertEquals("#1565C0", binder(created.id).color)
    }

    @Test
    fun aColourOutsideThePalette_isRefused() = runTest {
        val refused = api.createBinder(CreateBinderDto("A", "#123456"))
        assertEquals(400, refused.code())
        assertEquals("#C62828", api.createBinder(CreateBinderDto("B", "#C62828")).body()!!.color)
    }

    @Test
    fun anOldBinderWithTwoFinishesOfACard_keepsTheCover() = runTest {
        val normal = own(EEVEE, "normal")
        val holo = own(EEVEE, "holo")
        assertEquals(200, inventory.setCover(holo).code())
        test.server.asUser { data ->
            data.binders += StoredBinder(
                "old",
                "Ancien",
                listOf(StoredBinderEntry("e1", normal), StoredBinderEntry("e2", holo))
            )
        }

        assertEquals(listOf(holo), binder("old").entries.map { it.possession.id })
        assertEquals(2, inventory.listItems(1, 50).body()!!.items.size)
    }

    @Test
    fun theSeed_givesAshABinderInAPersonalOrderThatIsNotTheNumberOrder() = runTest {
        val seeded = TestServer()
        seeded.signIn()
        val seededApi = MockBindersApi(seeded.json, seeded.server, latencyMillis = 0)

        val list = seededApi.listBinders().body()!!.items
        assertEquals(listOf("Famille Évoli", "À échanger"), list.map { it.name })
        assertEquals(listOf(6, 0), list.map { it.cardCount })
        val family = list.first { it.name == "Famille Évoli" }
        val custom = seededApi.getBinder(family.id, "custom").body()!!.entries.map { it.id }
        val byNumber = seededApi.getBinder(family.id, "number").body()!!.entries.map { it.id }
        assertFalse(custom == byNumber)
        assertEquals(custom.toSet(), byNumber.toSet())
    }

    @Test
    fun anOldSavedState_withoutBinders_stillLoads() {
        val state = test.json.decodeFromString(
            MockState.serializer(),
            """{"users":{"u":{"possessions":[]}}}"""
        )

        assertTrue(state.dataOf("u").binders.isEmpty())
    }

    @Test
    fun aBinderWhosePossessionIsGone_isCountedWithoutIt() = runTest {
        test.server.transaction { state ->
            state.dataOf(MockSeed.ASH_ID).binders +=
                StoredBinder("b", "Orphan", listOf(StoredBinderEntry("e", "ghost")))
        }

        val listed = api.listBinders().body()!!.items.single()

        assertEquals(0, listed.cardCount)
        assertTrue(api.getBinder("b", "custom").body()!!.entries.isEmpty())
    }

    private companion object {
        const val EEVEE = "sv3pt5-133"
        const val VAPOREON = "sv3pt5-134"
        const val JOLTEON = "sv3pt5-135"
        const val PIKACHU = "sv3pt5-25"
    }

    @Test
    fun list_withAName_keepsTheBindersWhoseNameContainsIt_whateverTheCase() = runTest {
        create("Famille Évoli")
        create("Doubles")
        create("Mes évolutions")

        assertEquals(
            listOf("Famille Évoli", "Mes évolutions"),
            api.listBinders(name = " ÉVOL").body()!!.items.map { it.name }
        )
        assertEquals(
            listOf("Doubles"),
            api.listBinders(name = "doub").body()!!.items.map {
                it.name
            }
        )
        assertTrue(api.listBinders(name = "zzz").body()!!.items.isEmpty())
        assertEquals(3, api.listBinders(name = "  ").body()!!.items.size)
    }

    @Test
    fun list_withACardAndAName_stillTellsWhichPossessionsEachMatchHolds() = runTest {
        val a = create("Famille")
        create("Autre")
        val holo = own(EEVEE, "holo")
        place(a.id, holo)

        val items = api.listBinders(cardId = EEVEE, name = "fam").body()!!.items

        assertEquals(listOf("Famille"), items.map { it.name })
        assertEquals(listOf(holo), items.single().possessionIds)
    }
}
