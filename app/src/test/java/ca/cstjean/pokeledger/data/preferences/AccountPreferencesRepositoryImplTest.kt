package ca.cstjean.pokeledger.data.preferences

import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.CoreHttpTestSupport
import ca.cstjean.pokeledger.data.common.ApiCaller
import ca.cstjean.pokeledger.data.preferences.remote.PreferencesApi
import ca.cstjean.pokeledger.domain.preferences.AccountPreferences
import ca.cstjean.pokeledger.domain.preferences.DarkModeChange
import ca.cstjean.pokeledger.domain.preferences.LanguageChange
import ca.cstjean.pokeledger.domain.preferences.PreferencesChange
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.create

/** `GET`/`PATCH /profiles/me/preferences` of Core v0.3.0 (P2A26E1-200), over real HTTP. */
@RunWith(AndroidJUnit4::class)
class AccountPreferencesRepositoryImplTest {
    private val http = CoreHttpTestSupport()
    private val repository get() =
        AccountPreferencesRepositoryImpl(
            http.retrofit().create<PreferencesApi>(),
            ApiCaller(http.json)
        )

    @Before
    fun setUp() = http.start()

    @After
    fun tearDown() = http.close()

    @Test
    fun coresDefaultsMeanThePhonesModeAndLanguage() = runTest {
        http.enqueue(200, """{"theme":"eevee","darkMode":"system","language":"system"}""")
        assertEquals(AccountPreferences("eevee", null, null), repository.load())
        val request = http.server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/profiles/me/preferences", request.url.encodedPath)
    }

    @Test
    fun savedValuesAreReadBack() = runTest {
        http.enqueue(200, """{"theme":"umbreon","darkMode":"dark","language":"en"}""")
        assertEquals(AccountPreferences("umbreon", true, "en"), repository.load())
        http.enqueue(200, """{"theme":"leafeon","darkMode":"light","language":"fr"}""")
        assertEquals(AccountPreferences("leafeon", false, "fr"), repository.load())
    }

    @Test
    fun onlyTheChangedFieldsAreSent() = runTest {
        http.enqueue(200, """{"theme":"glaceon","darkMode":"system","language":"fr"}""")
        val saved = repository.save(
            PreferencesChange(themeKey = "glaceon", dark = DarkModeChange(null))
        )
        assertEquals(AccountPreferences("glaceon", null, "fr"), saved)
        val request = http.server.takeRequest()
        assertEquals("PATCH", request.method)
        assertEquals("""{"theme":"glaceon","darkMode":"system"}""", request.body!!.utf8())
        http.enqueue(200, """{"theme":"glaceon","darkMode":"system","language":"system"}""")
        repository.save(PreferencesChange(languageTag = LanguageChange(null)))
        assertEquals("""{"language":"system"}""", http.server.takeRequest().body!!.utf8())
    }

    @Test
    fun aRefusalOrAFailureIsNoPreferences() = runTest {
        http.enqueueError(400, "VALIDATION_FAILED", "theme" to "INVALID_VALUE")
        assertNull(repository.save(PreferencesChange(themeKey = "pikachu")))
        http.enqueueError(500, "INTERNAL_ERROR")
        assertNull(repository.load())
    }
}
