package ca.cstjean.pokeledger.data

import ca.cstjean.pokeledger.data.auth.AuthRepositoryImpl
import ca.cstjean.pokeledger.data.auth.remote.AuthApi
import ca.cstjean.pokeledger.data.auth.remote.LoginRequestDto
import ca.cstjean.pokeledger.data.auth.remote.RegisterRequestDto
import ca.cstjean.pokeledger.data.binders.remote.CoreBinderCreate
import ca.cstjean.pokeledger.data.binders.remote.CoreBinderRoutes
import ca.cstjean.pokeledger.data.binders.remote.CoreItemLink
import ca.cstjean.pokeledger.data.catalog.PrintedTotalRepositoryImpl
import ca.cstjean.pokeledger.data.catalog.remote.CatalogApi
import ca.cstjean.pokeledger.data.catalog.toDomain
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.history.remote.HistoryApi
import ca.cstjean.pokeledger.data.history.toDomain
import ca.cstjean.pokeledger.data.inventory.remote.AddItemRequestDto
import ca.cstjean.pokeledger.data.inventory.remote.InventoryApi
import ca.cstjean.pokeledger.data.preferences.AccountPreferencesRepositoryImpl
import ca.cstjean.pokeledger.data.profile.remote.ProfileApi
import ca.cstjean.pokeledger.data.profile.remote.UpdateProfileDto
import ca.cstjean.pokeledger.data.trades.remote.CreateOfferDto
import ca.cstjean.pokeledger.data.trades.remote.CreateProposalDto
import ca.cstjean.pokeledger.data.trades.remote.ExpectedRevisionDto
import ca.cstjean.pokeledger.data.trades.remote.TradesApi
import ca.cstjean.pokeledger.di.NetworkModule
import ca.cstjean.pokeledger.domain.auth.DeleteAccountResult
import ca.cstjean.pokeledger.domain.history.CardMovement
import ca.cstjean.pokeledger.domain.preferences.AccountPreferences
import ca.cstjean.pokeledger.domain.preferences.DarkModeChange
import ca.cstjean.pokeledger.domain.preferences.LanguageChange
import ca.cstjean.pokeledger.domain.preferences.PreferencesChange
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/**
 * The routes and fixes of Auth/Core v0.3.0 the app relies on, against an explicitly selected local
 * stack (POKELEDGER_LIVE_CORE_URL, POKELEDGER_LIVE_AUTH_URL). Skipped otherwise, in CI included.
 */
class CoreV03LiveContractsTest {
    private val json = NetworkModule.json()

    private fun client(token: String? = null) =
        OkHttpClient.Builder().retryOnConnectionFailure(false).addInterceptor { chain ->
            val request = chain.request().newBuilder()
            if (token != null) request.header("Authorization", "Bearer $token")
            chain.proceed(request.build())
        }.build()

    private fun retrofit(url: String, token: String? = null): Retrofit = Retrofit.Builder()
        .baseUrl(url)
        .client(client(token))
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    private data class Account(val name: String, val password: String, val token: String)

    private suspend fun account(auth: AuthApi, prefix: String): Account {
        val name = "$prefix${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val password = UUID.randomUUID().toString()
        val registered = auth.register(RegisterRequestDto("$name@example.test", name, password))
        assertEquals(201, registered.code())
        val session = requireNotNull(auth.login(LoginRequestDto(name, password)).body())
        return Account(name, password, session.token)
    }

    @Test
    @Suppress("LongMethod") // One stateful journey of two accounts on an explicitly selected stack.
    fun theV030RoutesAnswerWhatTheAppExpects() = runTest {
        val coreUrl = System.getenv("POKELEDGER_LIVE_CORE_URL")
        val authUrl = System.getenv("POKELEDGER_LIVE_AUTH_URL")
        assumeTrue("Explicit local test stack URLs required", coreUrl != null && authUrl != null)
        val auth = retrofit(requireNotNull(authUrl)).create<AuthApi>()
        val owner = account(auth, "ow")
        val requester = account(auth, "rq")
        val core = retrofit(requireNotNull(coreUrl), owner.token)

        // P2A26E1-191: a numeric collector number is found with or without its leading zeros.
        val catalog = core.create<CatalogApi>()
        val card = catalog.cards(name = "Eevee", finish = "holo", page = 1, pageSize = 20).body()!!
            .items.first { it.number?.substringBefore('/')?.all(Char::isDigit) == true }
        val printed = card.number!!.substringBefore('/').trimStart('0')
        val padded = catalog
            .cards(number = "00$printed", setId = card.setId, page = 1, pageSize = 50)
            .body()!!.items
        assertTrue(padded.any { it.id == card.id })

        // P2A26E1-208: Core gives no printed total; the app counts it (151 is printed « /165 »).
        assertEquals(null, card.printedTotal)
        val set151 = catalog.sets("151", null).body()!!.items.single { it.name == "151" }
        val printedTotals = PrintedTotalRepositoryImpl(catalog, this)
        printedTotals.request(
            card.toDomain().copy(setId = set151.id, setName = "151", collectorNumber = "133")
        )
        assertEquals(165, printedTotals.totals.first { set151.id in it }[set151.id])

        // P2A26E1-201: the scanned marker of this acquisition.
        val inventory = core.create<InventoryApi>()
        val item =
            inventory.addItem(AddItemRequestDto(card.id, "holo", 2, scanned = true)).body()!!
        val acquisition = core.create<HistoryApi>().events(limit = 5, type = "acquisition")
            .body()!!.toDomain().events.first() as CardMovement
        assertTrue(acquisition.scanned)

        // P2A26E1-187/188: v2 writes with the revision, and every binder listed for a card.
        val binders = core.create<CoreBinderRoutes>()
        val holding = binders.create(CoreBinderCreate("Holding", null)).body()!!
        binders.create(CoreBinderCreate("Empty", null)).body()!!
        assertEquals(0, holding.revision)
        val added = binders.add(
            holding.id,
            CoreItemLink(item.id.toInt(), holding.revision)
        ).body()!!
        assertEquals(1, added.entries.size)
        assertEquals(409, binders.remove(holding.id, item.id.toInt(), holding.revision).code())
        val listed = binders.list(card.id, null).body()!!.items
        assertEquals(2, listed.size)
        assertEquals(listOf(item.id), listed.single { it.id == holding.id }.possessionIds)

        // P2A26E1-200: defaults, then a partial change.
        val preferences = AccountPreferencesRepositoryImpl(core.create(), ApiCaller(json))
        assertEquals(AccountPreferences("eevee", null, null), preferences.load())
        assertEquals(
            AccountPreferences("umbreon", true, null),
            preferences.save(PreferencesChange(themeKey = "umbreon", dark = DarkModeChange(true)))
        )
        assertEquals(
            AccountPreferences("umbreon", true, "en"),
            preferences.save(PreferencesChange(languageTag = LanguageChange("en")))
        )

        // P2A26E1-198: the requester marks the accepted trade completed.
        val profiles = core.create<ProfileApi>()
        val me = profiles.me().body()!!
        profiles.updateMe(UpdateProfileDto("public", "Contact", me.revision)).body()!!
        val ownerTrades = core.create<TradesApi>()
        val offer = ownerTrades.createOffer(CreateOfferDto(item.id, 1)).body()!!
        val requesterTrades = retrofit(coreUrl, requester.token).create<TradesApi>()
        val proposal = requesterTrades.createProposal(CreateProposalDto(offer.id, 1)).body()!!
        val accepted = ownerTrades.transition(
            proposal.id,
            "accept",
            ExpectedRevisionDto(proposal.revision)
        ).body()!!
        val completed = requesterTrades.transition(
            proposal.id,
            "complete",
            ExpectedRevisionDto(accepted.revision)
        ).body()!!
        assertEquals("completed", completed.status)
        assertEquals(
            409,
            ownerTrades.transition(proposal.id, "complete", ExpectedRevisionDto(completed.revision))
                .code()
        )

        // P2A26E1-199: a wrong password keeps everything, the right one deletes the account.
        val accounts = AuthRepositoryImpl(auth, json)
        for (account in listOf(owner, requester)) {
            assertEquals(
                DeleteAccountResult.WrongPassword,
                accounts.deleteAccount(account.token, "wrong")
            )
            assertTrue(auth.refresh("Bearer ${account.token}").isSuccessful)
            assertEquals(
                DeleteAccountResult.Deleted,
                accounts.deleteAccount(account.token, account.password)
            )
            assertEquals(
                DeleteAccountResult.SessionLost,
                accounts.deleteAccount(account.token, account.password)
            )
            assertEquals(401, auth.login(LoginRequestDto(account.name, account.password)).code())
        }
    }
}
