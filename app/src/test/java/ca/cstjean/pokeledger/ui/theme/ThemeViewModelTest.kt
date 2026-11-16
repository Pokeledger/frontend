package ca.cstjean.pokeledger.ui.theme

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeViewModelTest {
    private class FakeStore(
        var saved: ThemeChoice = ThemeChoice(),
        private val succeeds: Boolean = true
    ) : ThemeStore {
        override fun read() = saved

        override fun write(choice: ThemeChoice): Boolean {
            if (succeeds) saved = choice
            return succeeds
        }
    }

    private fun viewModel(store: ThemeStore) = ThemeViewModel(store, Dispatchers.Unconfined)

    @Test
    fun startsFromTheSavedChoice() {
        val vm = viewModel(FakeStore(ThemeChoice(AppTheme.FLAREON, false)))

        assertEquals(ThemeChoice(AppTheme.FLAREON, false), vm.choice.value)
        assertFalse(vm.saveFailed.value)
    }

    @Test
    fun apply_savesAndPublishesTheChoice() {
        val store = FakeStore()
        val vm = viewModel(store)

        vm.apply(ThemeChoice(AppTheme.LEAFEON, true))

        assertEquals(ThemeChoice(AppTheme.LEAFEON, true), vm.choice.value)
        assertEquals(ThemeChoice(AppTheme.LEAFEON, true), store.saved)
        assertFalse(vm.saveFailed.value)
    }

    @Test
    fun apply_keepsTheNewLookButSaysWhenSavingFails() {
        val vm = viewModel(FakeStore(succeeds = false))

        vm.apply(ThemeChoice(AppTheme.GLACEON, false))

        assertEquals(ThemeChoice(AppTheme.GLACEON, false), vm.choice.value)
        assertTrue(vm.saveFailed.value)
    }

    @Test
    fun aNewInstance_afterALanguageChangeRecreatesTheActivity_keepsTheAppliedTheme() {
        val store = FakeStore()
        viewModel(store).apply(ThemeChoice(AppTheme.UMBREON, true))

        val recreated = viewModel(store)

        assertEquals(ThemeChoice(AppTheme.UMBREON, true), recreated.choice.value)
    }
}
