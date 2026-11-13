package ca.cstjean.pokeledger.ui.profile

import ca.cstjean.pokeledger.domain.profile.Profile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileField
import ca.cstjean.pokeledger.domain.profile.ProfileFieldError
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.profile.ProfileRules
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun cancelDiscardsTheDraft_andEmptyProfileRemainsEditable() = runTest(dispatcher) {
        val repository = FakeProfileRepository(Profile("ash@example.com", "Ash", null, null))
        val viewModel = ProfileViewModel(repository)

        assertTrue(viewModel.state.value.isLoading)
        viewModel.load()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isEmpty)

        viewModel.edit()
        viewModel.changeDisplayName("Changed")
        viewModel.cancel()

        assertEquals("", viewModel.state.value.displayName)
        assertFalse(viewModel.state.value.isEditing)
        assertEquals(0, repository.saved.size)
    }

    @Test
    fun invalidValuesAreMarkedAndNotSent() = runTest(dispatcher) {
        val repository = FakeProfileRepository(profile())
        val viewModel = ProfileViewModel(repository)
        viewModel.load()
        advanceUntilIdle()

        viewModel.edit()
        viewModel.changeDisplayName("😀".repeat(ProfileRules.DISPLAY_NAME_MAX_LENGTH + 1))
        viewModel.save()
        advanceUntilIdle()

        assertEquals(
            ProfileFieldError.TOO_LONG,
            viewModel.state.value.fieldErrors[ProfileField.DISPLAY_NAME]
        )
        assertTrue(repository.saved.isEmpty())
        assertFalse(viewModel.state.value.saved)
    }

    @Test
    fun networkFailureKeepsTheDraft_retrySavesAndReloadReadsThePersistedProfile() =
        runTest(dispatcher) {
            val repository = FakeProfileRepository(
                profile(),
                ProfileSaveResult.NetworkError,
                ProfileSaveResult.Success(
                    Profile("ash@example.com", "Ash", "Ash K.", "Trainer")
                )
            )
            val viewModel = ProfileViewModel(repository)
            viewModel.load()
            advanceUntilIdle()
            viewModel.edit()
            viewModel.changeDisplayName(" Ash K. ")
            viewModel.changeBio(" Trainer ")

            viewModel.save()
            advanceUntilIdle()
            assertEquals(ProfileFailure.NETWORK, viewModel.state.value.failure)
            assertEquals(" Ash K. ", viewModel.state.value.displayName)
            assertTrue(viewModel.state.value.isEditing)
            assertFalse(viewModel.state.value.saved)

            viewModel.retry()
            advanceUntilIdle()
            assertTrue(viewModel.state.value.saved)
            assertEquals("Ash K.", viewModel.state.value.profile?.displayName)
            assertEquals(ProfileDraft("Ash K.", "Trainer"), repository.saved.last())

            viewModel.load()
            advanceUntilIdle()
            assertEquals("Ash K.", viewModel.state.value.displayName)
            assertEquals("Trainer", viewModel.state.value.bio)
        }

    private fun profile() = Profile("ash@example.com", "Ash", "Ash Ketchum", "Trainer")

    private class FakeProfileRepository(
        private var current: Profile,
        vararg answers: ProfileSaveResult
    ) : ProfileRepository {
        private val saveAnswers = ArrayDeque(answers.toList())
        val saved = mutableListOf<ProfileDraft>()

        override suspend fun load(): ProfileLoadResult = ProfileLoadResult.Success(current)

        override suspend fun save(draft: ProfileDraft): ProfileSaveResult {
            saved += draft
            return saveAnswers.removeFirstOrNull()?.also {
                if (it is ProfileSaveResult.Success) current = it.profile
            } ?: error("No save result configured")
        }
    }
}
