package ca.cstjean.pokeledger.domain.goals

import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The progress of a goal (cards reached, all finishes together) and the missing cards. */
class GoalProgressTest {
    private fun card(id: String) =
        CatalogCard(id, id, null, "151", CardCategory.POKEMON, null, Finish.entries, false)

    private fun target(
        id: String,
        quantity: Int = 1,
        owned: Int = 0,
        priority: Priority = Priority.MEDIUM,
        secret: Boolean = false
    ) = GoalTarget(card(id), quantity, priority, owned, secret)

    @Test
    fun theMockUpFigures_areRounded() {
        assertEquals(67, GoalProgress(6, 9).percent)
        assertEquals(68, GoalProgress(112, 165).percent)
        assertEquals(0, GoalProgress(0, 3).percent)
        assertEquals(100, GoalProgress(3, 3).percent)
    }

    @Test
    fun aGoalNotComplete_neverShows100() {
        assertEquals(99, GoalProgress(999, 1000).percent)
    }

    @Test
    fun anEmptyGoal_hasNoPercentage() {
        assertNull(GoalProgress(0, 0).percent)
    }

    @Test
    fun aCardCounts_onceTheCopiesOwnedReachItsTarget() {
        val goal = Goal(
            "g",
            "n",
            GoalKind.CUSTOM,
            null,
            null,
            listOf(target("a", 2, owned = 1), target("b", 1, owned = 4), target("c"))
        )

        assertEquals(GoalProgress(1, 3, acquired = 2, target = 4, missing = 2), goal.progress)
    }

    @Test
    fun inASetGoal_theSecretCardsAreLeftOut_elsewhereTheyCount() {
        val targets = listOf(target("a", owned = 1), target("s", owned = 1, secret = true))

        assertEquals(
            GoalProgress(1, 1, acquired = 1, target = 1, missing = 0),
            GoalRules.progress(GoalKind.SET, targets)
        )
        assertEquals(
            GoalProgress(2, 2, acquired = 2, target = 2, missing = 0),
            GoalRules.progress(GoalKind.WISHLIST, targets)
        )
    }

    @Test
    fun theMissingCards_areMergedSortedAndWithoutTheReachedOnes() {
        val first = Goal(
            "1",
            "A",
            GoalKind.CUSTOM,
            null,
            null,
            listOf(target("b", 3, owned = 1, priority = Priority.LOW), target("done", owned = 1))
        )
        val second = Goal(
            "2",
            "B",
            GoalKind.CUSTOM,
            null,
            null,
            listOf(
                target("b", 2, owned = 1, priority = Priority.HIGH),
                target("a", priority = Priority.LOW)
            )
        )

        val missing = GoalRules.missingCards(listOf(first, second))

        assertEquals(listOf("b", "a"), missing.map { it.card.id })
        assertEquals(MissingCard(card("b"), 2, Priority.HIGH, 2), missing[0])
        assertEquals(1, missing[1].goalCount)
    }
}
