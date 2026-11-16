package ca.cstjean.pokeledger.ui.goals

import ca.cstjean.pokeledger.ui.addcard.card
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalDetailUiStateTest {
    private val state = GoalDetailUiState(
        goalId = "g1",
        goal = goal(
            targets = listOf(
                target(card(id = "eevee"), quantity = 2, owned = 2),
                target(card(id = "vaporeon"), quantity = 2, owned = 1),
                target(card(id = "umbreon"), quantity = 1, owned = 0, isSecret = true)
            )
        ),
        isLoading = false
    )

    @Test
    fun aCardBelowItsTarget_isMissing_soItsDetailOffersToAddIt() {
        assertTrue(state.isMissing("vaporeon"))
        assertTrue(state.isMissing("umbreon"))
    }

    @Test
    fun aReachedCardOrACardOutsideTheGoal_isNotMissing() {
        assertFalse(state.isMissing("eevee"))
        assertFalse(state.isMissing("jolteon"))
        assertFalse(GoalDetailUiState().isMissing("eevee"))
    }
}
