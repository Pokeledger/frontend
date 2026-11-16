package ca.cstjean.pokeledger.ui.theme

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.cstjean.pokeledger.data.theme.PreferencesThemeStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PreferencesThemeStoreTest {
    // Robolectric shares one application between the tests of a class: start each from an empty file.
    @Before
    fun clearPreferences() {
        context().getSharedPreferences(PreferencesThemeStore.FILE_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun store(): PreferencesThemeStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return PreferencesThemeStore(
            context.getSharedPreferences(PreferencesThemeStore.FILE_NAME, Context.MODE_PRIVATE)
        )
    }

    @Test
    fun firstLaunch_isEeveeFollowingTheSystem() {
        store().let { s ->
            s.write(ThemeChoice(AppTheme.GLACEON, true))
            context().getSharedPreferences(PreferencesThemeStore.FILE_NAME, Context.MODE_PRIVATE)
                .edit().clear().commit()
            assertEquals(AppTheme.EEVEE, s.read().theme)
            assertNull(s.read().dark)
        }
    }

    @Test
    fun choice_isFoundAgainByANewStore_likeAfterARestart() {
        assertTrue(store().write(ThemeChoice(AppTheme.UMBREON, dark = true)))

        assertEquals(ThemeChoice(AppTheme.UMBREON, true), store().read())
    }

    @Test
    fun unknownSavedTheme_fallsBackToEevee() {
        context().getSharedPreferences(PreferencesThemeStore.FILE_NAME, Context.MODE_PRIVATE)
            .edit().putString("theme", "missingno").commit()

        assertEquals(AppTheme.EEVEE, store().read().theme)
    }

    private fun context() = ApplicationProvider.getApplicationContext<Context>()
}
