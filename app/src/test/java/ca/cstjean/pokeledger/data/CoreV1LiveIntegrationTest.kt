package ca.cstjean.pokeledger.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.LoginRequestDto
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.data.binders.BinderRepositoryImpl
import ca.cstjean.pokeledger.data.binders.remote.CoreV1BinderRoutes
import ca.cstjean.pokeledger.data.binders.remote.CoreV1BindersApi
import ca.cstjean.pokeledger.data.catalog.CatalogRepositoryImpl
import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1CatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CoreV1LocalRoutes
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.common.mock.InMemoryMockStorage
import ca.cstjean.pokeledger.data.common.mock.MockIdentity
import ca.cstjean.pokeledger.data.common.mock.MockServer
import ca.cstjean.pokeledger.data.common.mock.MockState
import ca.cstjean.pokeledger.data.inventory.InventoryRepositoryImpl
import ca.cstjean.pokeledger.data.inventory.mock.MockInventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.CoreV1InventoryApi
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.binders.AddToBinderResult
import ca.cstjean.pokeledger.domain.binders.BinderResult
import ca.cstjean.pokeledger.domain.binders.BindersResult
import ca.cstjean.pokeledger.domain.binders.ReorderResult
import ca.cstjean.pokeledger.domain.binders.SaveBinderResult
import ca.cstjean.pokeledger.domain.catalog.CardQuery
import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchResult
import ca.cstjean.pokeledger.domain.inventory.AddResult
import ca.cstjean.pokeledger.domain.inventory.ChangeFinishResult
import ca.cstjean.pokeledger.domain.inventory.InventoryChanges
import ca.cstjean.pokeledger.domain.inventory.RemoveResult
import ca.cstjean.pokeledger.domain.inventory.ShelvesResult
import ca.cstjean.pokeledger.domain.inventory.SummaryResult
import java.util.UUID
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/** Opt-in: writes only fresh test accounts into the explicitly supplied isolated local stack. */
@RunWith(AndroidJUnit4::class)
class CoreV1LiveIntegrationTest {
    private val json = NetworkModule.json()

    private fun retrofit(url: String, token: String? = null): Retrofit = Retrofit.Builder()
        .baseUrl(url)
        .client(
            OkHttpClient.Builder().retryOnConnectionFailure(false).addInterceptor { chain ->
                val request = chain.request().newBuilder()
                if (token != null) request.header("Authorization", "Bearer $token")
                chain.proceed(request.build())
            }.build()
        )
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Test
    @Suppress("LongMethod") // One stateful journey against an explicitly selected isolated stack.
    fun releasedStackSupportsTheExistingCatalogInventoryAndBinderContracts() = runTest {
        val coreUrl = System.getenv("POKELEDGER_LIVE_CORE_URL")
        val authUrl = System.getenv("POKELEDGER_LIVE_AUTH_URL")
        assumeTrue("Explicit local test stack URLs required", coreUrl != null && authUrl != null)
        val auth = retrofit(requireNotNull(authUrl)).create<AuthApi>()
        val name = "it${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val password = UUID.randomUUID().toString()
        assertEquals(
            201,
            auth.register(RegisterRequestDto("$name@example.test", name, password)).code()
        )
        val session = requireNotNull(auth.login(LoginRequestDto(name, password)).body())
        val core = retrofit(requireNotNull(coreUrl), session.token)
        val server =
            MockServer(json, InMemoryMockStorage(), {
                MockIdentity.Remote(session.user.id)
            }, { MockState() })
        val caller = ApiCaller(json)
        val catalogApi =
            CoreV1CatalogApi(core.create(), MockCatalogApi(json, 0), core.create(), server)
        val inventoryApi =
            CoreV1InventoryApi(
                core.create(),
                MockInventoryApi(json, server, 0),
                server,
                core.create()
            )
        val catalog = CatalogRepositoryImpl(catalogApi, caller)
        val inventory = InventoryRepositoryImpl(inventoryApi, caller, InventoryChanges())
        val binders =
            BinderRepositoryImpl(
                CoreV1BindersApi(
                    core.create<CoreV1BinderRoutes>(),
                    inventoryApi,
                    catalogApi,
                    server
                ),
                caller
            )

        try {
            assertEquals(401, retrofit(coreUrl).create<InventoryApi>().listItems(1, 10).code())
            assertTrue(auth.refresh("Bearer ${session.token}").isSuccessful)
            val search = catalog.browse(CardQuery(text = "Integration"), 1) as SearchResult.Success
            assertTrue(search.cards.items.size >= 2)
            val first = search.cards.items[0]
            val second = search.cards.items[1]
            val added = (inventory.add(first.id, Finish.NORMAL, 2) as AddResult.Success).possession
            val cumulative = (
                inventory.add(
                    first.id,
                    Finish.NORMAL,
                    1
                ) as AddResult.Success
                ).possession
            assertEquals(3, cumulative.quantity)
            val holo = (inventory.add(first.id, Finish.HOLO, 2) as AddResult.Success).possession
            val another = (
                inventory.add(
                    second.id,
                    Finish.NORMAL,
                    1
                ) as AddResult.Success
                ).possession
            assertEquals(2, (inventory.summary() as SummaryResult.Success).summary.distinctCards)
            assertEquals(3L, (inventory.summary() as SummaryResult.Success).summary.duplicates)
            assertEquals(
                2,
                (inventory.sets(1) as ShelvesResult.Success).shelves.items.single().cardCount
            )

            val binder = (binders.create("Integration") as SaveBinderResult.Saved).binder
            suspend fun revision() =
                (binders.get(binder.id) as BinderResult.Success).binder.revision
            assertEquals(AddToBinderResult.Added, binders.add(binder.id, added.id, revision()))
            assertEquals(AddToBinderResult.AlreadyIn, binders.add(binder.id, added.id, revision()))
            assertEquals(AddToBinderResult.Added, binders.add(binder.id, another.id, revision()))
            val detail = (binders.get(binder.id) as BinderResult.Success).binder
            val order = detail.entries.map { it.id }.reversed()
            assertEquals(
                order,
                (
                    binders.reorder(
                        binder.id,
                        order,
                        detail.revision
                    ) as ReorderResult.Saved
                    ).binder.entries.map {
                    it.id
                }
            )
            val summary = (binders.list() as BindersResult.Success).binders.single {
                it.id ==
                    binder.id
            }
            assertTrue(
                binders.update(summary, "Integration renamed", null) is SaveBinderResult.Saved
            )
            val fused = (
                inventory.update(
                    holo.id,
                    Finish.NORMAL,
                    4
                ) as ChangeFinishResult.Success
                ).possession
            assertEquals(7, fused.quantity)
            assertEquals(RemoveResult.Success, inventory.remove(fused.id))
            assertEquals(1, (binders.get(binder.id) as BinderResult.Success).binder.entries.size)
            assertEquals(RemoveResult.Success, inventory.remove(another.id))
            assertTrue(
                binders.delete(
                    binder.id
                ) is ca.cstjean.pokeledger.domain.binders.DeleteBinderResult.Deleted
            )
            if (System.getenv("POKELEDGER_LIVE_CARDEX") == "true") {
                verifyProviderAndPersonalCard(catalog, inventory)
            }
        } finally {
            assertEquals(204, auth.logout("Bearer ${session.token}").code())
        }
        assertEquals(401, core.create<InventoryApi>().listItems(1, 10).code())
    }
    private suspend fun verifyProviderAndPersonalCard(
        catalog: CatalogRepositoryImpl,
        inventory: InventoryRepositoryImpl
    ) {
        val officialDraft = ca.cstjean.pokeledger.domain.catalog.LocalCardDraft(
            name = "Alakazam",
            collectorNumber = "01/102",
            verificationSetId = "base1"
        )
        val found = catalog.verify(
            officialDraft
        ) as ca.cstjean.pokeledger.domain.catalog.VerifyResult.Found
        val card = found.cards.single()
        assertEquals("base1-1", card.id)
        val owned = (
            inventory.add(
                card.id,
                card.availableFinishes.first(),
                1
            ) as AddResult.Success
            ).possession
        assertTrue(!owned.card.isLocal)
        assertEquals(RemoveResult.Success, inventory.remove(owned.id))

        val personalDraft = ca.cstjean.pokeledger.domain.catalog.LocalCardDraft(
            name = "Integration local ${UUID.randomUUID().toString().take(8)}",
            collectorNumber = "999999",
            verificationSetId = "base1"
        )
        val absent = catalog.verify(
            personalDraft
        ) as ca.cstjean.pokeledger.domain.catalog.VerifyResult.Absent
        inventory.createLocalCard(personalDraft, absent.verificationId)
        assertEquals(0L, (inventory.summary() as SummaryResult.Success).summary.copies)
        val local = (
            inventory.addLocal(
                personalDraft,
                Finish.NORMAL,
                2
            ) as AddResult.Success
            ).possession
        assertEquals(2, local.quantity)
        assertTrue(local.card.isLocal)
        assertEquals(null, local.card.setId)
        assertEquals(ca.cstjean.pokeledger.domain.catalog.CardCategory.UNKNOWN, local.card.category)
        assertEquals(RemoveResult.Success, inventory.remove(local.id))
    }
}
