package ca.cstjean.pokeledger.data

import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.LoginRequestDto
import ca.cstjean.pokeledger.data.auth.remote.PasswordRecoveryApi
import ca.cstjean.pokeledger.data.auth.remote.PasswordResetRequestDto
import ca.cstjean.pokeledger.data.auth.remote.RecoveryRequestDto
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.collection.remote.CollectionToolsApi
import ca.cstjean.pokeledger.data.collection.remote.ConfirmImportDto
import ca.cstjean.pokeledger.data.goals.remote.GoalCreateRequestDto
import ca.cstjean.pokeledger.data.goals.remote.GoalsApi
import ca.cstjean.pokeledger.data.goals.remote.TargetRequestDto
import ca.cstjean.pokeledger.data.history.remote.HistoryApi
import ca.cstjean.pokeledger.data.inventory.photoUrlOf
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.profile.remote.ProfileApi
import ca.cstjean.pokeledger.data.profile.remote.SocialApi
import ca.cstjean.pokeledger.data.trades.remote.CreateOfferDto
import ca.cstjean.pokeledger.data.trades.remote.TradesApi
import ca.cstjean.pokeledger.data.valuation.remote.ValuationApi
import ca.cstjean.pokeledger.di.NetworkModule
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/**
 * The routes plugged with Auth/Core v0.2.0-preview, read through the app's own Retrofit interfaces and DTOs
 * against an explicitly selected local stack (POKELEDGER_LIVE_CORE_URL, POKELEDGER_LIVE_AUTH_URL). Skipped
 * otherwise, in CI included.
 */
class CoreV02LiveContractsTest {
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
    fun everyPluggedRouteAnswersTheAndroidShapes() = runTest {
        val coreUrl = System.getenv("POKELEDGER_LIVE_CORE_URL")
        val authUrl = System.getenv("POKELEDGER_LIVE_AUTH_URL")
        assumeTrue("Explicit local test stack URLs required", coreUrl != null && authUrl != null)
        val authRetrofit = retrofit(requireNotNull(authUrl))
        val auth = authRetrofit.create<AuthApi>()
        val name = "lc${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val email = "$name@example.test"
        val password = UUID.randomUUID().toString()
        assertEquals(201, auth.register(RegisterRequestDto(email, name, password)).code())
        val session = requireNotNull(auth.login(LoginRequestDto(name, password)).body())
        val core = retrofit(requireNotNull(coreUrl), session.token)
        try {
            val recovery = authRetrofit.create<PasswordRecoveryApi>()
            assertEquals(202, recovery.requestCode(RecoveryRequestDto(email)).code())
            assertEquals(
                400,
                recovery.resetPassword(PasswordResetRequestDto(email, "000000", password)).code()
            )

            val catalog = core.create<CatalogApi>()
            assertTrue(catalog.sets(sort = "name_asc").body()!!.items.isNotEmpty())
            assertEquals(
                "Eevee",
                catalog.pokemon(nationalPokedexNumber = 133).body()!!.items.single().name
            )
            val card = catalog.cards(name = "Eevee", finish = "holo", page = 1, pageSize = 1)
                .body()!!.items.single()
            assertTrue("holo" in card.availableFinishes)
            val matches = catalog.matchCards(name = "Eevee", page = 1, pageSize = 5).body()!!
            assertTrue(matches.items.isNotEmpty())

            val inventory = core.create<InventoryApi>()
            val item = inventory.addItem(AddItemRequestDto(card.id, "holo", 3)).body()!!
            assertEquals(2, inventory.summary().body()!!.duplicates.toInt())
            assertEquals(1, inventory.listSets(1, 10).body()!!.items.single().cardCount)
            val png = Base64.getDecoder().decode(PNG)
            val photo = inventory.uploadPhoto(
                item.id,
                MultipartBody.Part.createFormData(
                    "image",
                    "photo.png",
                    png.toRequestBody("image/png".toMediaType())
                )
            ).body()!!
            // Core v0.3.1 (P2A26E1-207): a relative path, resolved on the Core this app uses.
            assertTrue(photo.photoUrl!!.startsWith("collection/items/${item.id}/photo?v="))
            assertEquals(
                "$coreUrl${photo.photoUrl}".toHttpUrl().toString(),
                photoUrlOf(photo.photoUrl, coreUrl)
            )
            assertTrue(inventory.setCover(item.id).body()!!.cover)
            assertTrue(inventory.exportInventory().body()!!.string().contains(card.id))

            val tools = core.create<CollectionToolsApi>()
            assertEquals(3L, tools.statistics().body()!!.copies)
            val csv = "pokeledger_card_id,finish,quantity\n${card.id},holo,1\n"
            val preview = tools.preview(
                MultipartBody.Part.createFormData(
                    "file",
                    "import.csv",
                    csv.toRequestBody("text/csv".toMediaType())
                ),
                "pokeledger_csv_v1".toRequestBody("text/plain".toMediaType())
            ).body()!!
            assertEquals(1, preview.summary.validRows)
            assertEquals(
                "completed",
                tools.confirm(preview.id, ConfirmImportDto(preview.revision)).body()!!.status
            )

            val valuation = core.create<ValuationApi>().estimate().body()!!
            assertEquals("USD", valuation.currency)
            assertEquals(1, valuation.items.size)

            val goals = core.create<GoalsApi>()
            val goal = goals.createGoal(
                GoalCreateRequestDto(
                    name = "Wishlist",
                    kind = "wishlist",
                    defaultPriority = "high",
                    targets = listOf(TargetRequestDto(card.id, 6, "high"))
                )
            ).body()!!
            assertEquals(4, goals.getGoal(goal.id).body()!!.targets.single().owned)
            assertEquals(1, goals.listGoals().body()!!.items.size)
            assertEquals(2, goals.missingCards().body()!!.items.single().missing)

            val history = core.create<HistoryApi>()
            assertTrue(history.events(limit = 20).body()!!.items.size >= 2)
            assertEquals(1, history.events(type = "import").body()!!.items.size)

            val profile = core.create<ProfileApi>().me().body()!!
            assertEquals(name, profile.username)
            val social = core.create<SocialApi>()
            assertEquals(0, social.search(name, 1, 10).body()!!.total)
            assertEquals(0, social.binders(profile.id, 1, 10).body()!!.total)
            val trades = core.create<TradesApi>()
            assertEquals("active", trades.createOffer(CreateOfferDto(item.id, 1)).body()!!.status)
            assertEquals(1, trades.offers(1, 10, ownerId = profile.id).body()!!.total)
            assertEquals(0, trades.friends(1, 10).body()!!.total)
            assertEquals(0, trades.proposals("incoming", 1, 10).body()!!.total)
        } finally {
            assertEquals(204, auth.logout("Bearer ${session.token}").code())
        }
    }

    private companion object {
        /** A 1×1 PNG. */
        const val PNG =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGP4z8AAAAMBAQDJ/pLvAAAAAElFTkSuQmCC"
    }
}
