package ca.cstjean.pokeledger.domain.goals

import ca.cstjean.pokeledger.domain.catalog.CardCategory
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalRulesTest {
    private val eevee = CatalogCard(
        id = "eevee",
        name = "Eevee",
        collectorNumber = null,
        setName = "151",
        category = CardCategory.POKEMON,
        rarity = null,
        availableFinishes = Finish.entries,
        isLocal = false
    )

    private fun target(quantity: Int, owned: Int, secret: Boolean = false) =
        GoalTarget(eevee, quantity, Priority.HIGH, owned, secret)

    @Test
    fun aName_isRequiredAndLimitedTo100Characters() {
        assertEquals(NameError.REQUIRED, GoalRules.nameError(""))
        assertEquals(NameError.REQUIRED, GoalRules.nameError("   "))
        assertEquals(NameError.TOO_LONG, GoalRules.nameError("a".repeat(101)))
        assertNull(GoalRules.nameError("a".repeat(100)))
        assertNull(GoalRules.nameError("  " + "a".repeat(100) + "  "))
    }

    @Test
    fun aCardAlreadyInTheGoal_isADuplicate() {
        assertTrue(GoalRules.isDuplicate(listOf("a", "b"), "b"))
        assertFalse(GoalRules.isDuplicate(listOf("a", "b"), "c"))
        assertFalse(GoalRules.isDuplicate(emptyList(), "a"))
    }

    @Test
    fun acquiredAndMissing_followRmGol06() {
        // Owned 3 of a target of 5: 3 acquired, 2 missing.
        assertEquals(3, target(5, 3).acquired)
        assertEquals(2, target(5, 3).missing)
        // Owned more than the target: capped at the target, nothing missing.
        assertEquals(2, target(2, 7).acquired)
        assertEquals(0, target(2, 7).missing)
        assertTrue(target(2, 7).isComplete)
        // Not owned: the card is wanted, nothing is acquired.
        assertEquals(0, target(2, 0).acquired)
        assertEquals(2, target(2, 0).missing)
        assertFalse(target(2, 0).isOwned)
        assertFalse(target(2, 0).isComplete)
    }

    @Test
    fun theSameStock_countsIndependentlyInEachGoal() {
        // RM-GOL-05 / scenario S6: owned 3 against targets of 2 and 4 in two goals.
        assertEquals(0, target(2, 3).missing)
        assertEquals(1, target(4, 3).missing)
        assertEquals(3, target(4, 3).acquired)
    }

    @Test
    fun secretCards_areKeptApartFromTheBaseCards() {
        val goal = Goal(
            id = "g",
            name = "n",
            kind = GoalKind.SET,
            setId = "151",
            setName = "151",
            targets = listOf(target(1, 0), target(1, 0, secret = true), target(1, 1))
        )

        assertEquals(2, goal.baseTargets.size)
        assertEquals(1, goal.secretTargets.size)
        assertTrue(goal.secretTargets.all { it.isSecret })
    }

    @Test
    fun priorityAndKind_areReadFromTheirContractValues() {
        assertEquals(Priority.HIGH, Priority.fromApi("high"))
        assertEquals(Priority.MEDIUM, Priority.fromApi("medium"))
        assertEquals(Priority.LOW, Priority.fromApi("low"))
        assertNull(Priority.fromApi("urgent"))
        assertEquals(GoalKind.WISHLIST, GoalKind.fromApi("wishlist"))
        assertEquals(GoalKind.SET, GoalKind.fromApi("set"))
        assertEquals(GoalKind.CUSTOM, GoalKind.fromApi("custom"))
        assertNull(GoalKind.fromApi("other"))
    }
}
