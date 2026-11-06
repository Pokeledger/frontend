package ca.cstjean.pokeledger.ui.goals

import ca.cstjean.pokeledger.R
import ca.cstjean.pokeledger.domain.goals.NameError
import ca.cstjean.pokeledger.domain.goals.SetError
import org.junit.Assert.assertEquals
import org.junit.Test

class GoalMessagesTest {
    @Test
    fun aNameThatIsTooLong_hasItsOwnMessage() {
        assertEquals(R.string.goal_name_error_too_long, nameErrorMessage(NameError.TOO_LONG))
    }

    @Test
    fun aMissingSet_isDistinctFromAnUnselectedSet() {
        assertEquals(R.string.goal_set_error_not_found, setErrorMessage(SetError.NOT_FOUND))
        assertEquals(R.string.goal_set_error_required, setErrorMessage(SetError.REQUIRED))
    }
}
