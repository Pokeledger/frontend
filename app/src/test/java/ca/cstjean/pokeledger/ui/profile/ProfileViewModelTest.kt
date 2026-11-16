package ca.cstjean.pokeledger.ui.profile

import ca.cstjean.pokeledger.domain.profile.OwnProfile
import ca.cstjean.pokeledger.domain.profile.ProfileDraft
import ca.cstjean.pokeledger.domain.profile.ProfileField
import ca.cstjean.pokeledger.domain.profile.ProfileFieldError
import ca.cstjean.pokeledger.domain.profile.ProfileLoadResult
import ca.cstjean.pokeledger.domain.profile.ProfileRepository
import ca.cstjean.pokeledger.domain.profile.ProfileRules
import ca.cstjean.pokeledger.domain.profile.ProfileSaveResult
import ca.cstjean.pokeledger.domain.profile.ProfileVisibility
import ca.cstjean.pokeledger.domain.profile.PublicProfileResult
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val ash = OwnProfile("p1", "Ash", ProfileVisibility.PRIVATE, null, 2)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun cancelDiscardsTheDraft() = runTest(dispatcher) {
        val viewModel = ProfileViewModel(FakeProfileRepository(ash))
        viewModel.load()
        advanceUntilIdle()

        viewModel.edit()
        viewModel.changeVisibility(ProfileVisibility.PUBLIC)
        viewModel.changeContactMessage("Discord")
        viewModel.cancel()

        val state = viewModel.state.value
        assertFalse(state.isEditing)
        assertEquals(ProfileVisibility.PRIVATE, state.visibility)
        assertEquals("", state.contactMessage)
    }

    @Test
    fun saveSendsTheTrimmedDraftWithTheRevisionRead() = runTest(dispatcher) {
        val repository = FakeProfileRepository(ash)
        val viewModel = ProfileViewModel(repository)
        viewModel.load()
        advanceUntilIdle()

        viewModel.edit()
        viewModel.changeVisibility(ProfileVisibility.PUBLIC)
        viewModel.changeContactMessage("  Discord  ")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(
            ProfileDraft(ProfileVisibility.PUBLIC, "Discord", ash.displayName) to 2,
            repository.saved
        )
        assertTrue(viewModel.state.value.saved)
        assertFalse(viewModel.state.value.isEditing)
    }

    @Test
    fun aTooLongMessageIsNotSent() = runTest(dispatcher) {
        val repository = FakeProfileRepository(ash)
        val viewModel = ProfileViewModel(repository)
        viewModel.load()
        advanceUntilIdle()

        viewModel.edit()
        viewModel.changeContactMessage("a".repeat(ProfileRules.CONTACT_MESSAGE_MAX_LENGTH + 1))
        viewModel.save()
        advanceUntilIdle()

        assertNull(repository.saved)
        assertEquals(
            mapOf(ProfileField.CONTACT_MESSAGE to ProfileFieldError.TOO_LONG),
            viewModel.state.value.fieldErrors
        )
    }

    @Test
    fun aConflictReadsTheProfileAgain_andSaysSo() = runTest(dispatcher) {
        val repository = FakeProfileRepository(ash, saveResult = ProfileSaveResult.Conflict)
        val viewModel = ProfileViewModel(repository)
        viewModel.load()
        advanceUntilIdle()
        repository.profile = ash.copy(contactMessage = "from another phone", revision = 3)

        viewModel.edit()
        viewModel.changeContactMessage("mine")
        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(ProfileFailure.CONFLICT, state.failure)
        assertEquals(3, state.profile?.revision)
        assertEquals("from another phone", state.contactMessage)
        assertFalse(state.isEditing)
    }

    @Test
    fun aNetworkFailureKeepsTheDraft() = runTest(dispatcher) {
        val viewModel =
            ProfileViewModel(
                FakeProfileRepository(ash, saveResult = ProfileSaveResult.NetworkError)
            )
        viewModel.load()
        advanceUntilIdle()

        viewModel.edit()
        viewModel.changeContactMessage("Discord")
        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(ProfileFailure.NETWORK, state.failure)
        assertTrue(state.isEditing)
        assertEquals("Discord", state.contactMessage)
    }

    private class FakeProfileRepository(
        var profile: OwnProfile,
        private val saveResult: ProfileSaveResult? = null
    ) : ProfileRepository {
        var saved: Pair<ProfileDraft, Int>? = null

        override suspend fun load() = ProfileLoadResult.Success(profile)

        override suspend fun save(draft: ProfileDraft, expectedRevision: Int): ProfileSaveResult {
            saved = draft to expectedRevision
            return saveResult ?: ProfileSaveResult.Success(
                profile.copy(
                    visibility = draft.visibility,
                    contactMessage = draft.contactMessage.ifEmpty { null },
                    revision = expectedRevision + 1
                ).also { profile = it }
            )
        }

        override suspend fun profile(profileId: String) = PublicProfileResult.NotFound
    }
}
