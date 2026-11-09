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

    private fun goal(kind: GoalKind, vararg targets: GoalTarget) =
        Goal("g", "n", kind, null, null, targets.toList())

    @Test
    fun theCopies_areAcquiredTargetAndMissing_cappedPerCard() {
        // Targets 5 and 2, owned 3 and 7: acquired 3 + 2, target 5 + 2, missing 2 + 0 (RM-GOL-06).
        val progress = goal(GoalKind.CUSTOM, target(5, 3), target(2, 7)).progress

        assertEquals(1, progress.completed)
        assertEquals(2, progress.total)
        assertEquals(5, progress.acquired)
        assertEquals(7, progress.target)
        assertEquals(2, progress.missing)
        assertTrue(progress.hasCopies)
    }

    @Test
    fun theProgress_staysBetweenZeroAndOneHundredPercent() {
        assertEquals(0, goal(GoalKind.CUSTOM, target(2, 0), target(1, 0)).progress.percent)
        // Far more copies than wanted: still at most 100 %, never a negative shortfall.
        val owned = goal(GoalKind.CUSTOM, target(1, 50)).progress
        assertEquals(100, owned.percent)
        assertEquals(0, owned.missing)
        // One card short of the end never reads 100 %.
        val almost = goal(
            GoalKind.CUSTOM,
            *Array(300) {
                target(
                    1,
                    if (it ==
                        0
                    ) {
                        0
                    } else {
                        1
                    }
                )
            }
        ).progress
        assertEquals(99, almost.percent)
        assertFalse(almost.isComplete)
    }

    @Test
    fun aCompleteGoal_isDistinctFromAnEmptyOne() {
        val complete = goal(GoalKind.CUSTOM, target(1, 1)).progress
        val empty = goal(GoalKind.CUSTOM).progress

        assertTrue(complete.isComplete)
        assertFalse(empty.isComplete)
        assertNull(empty.percent)
        assertFalse(empty.hasCopies)
    }

    @Test
    fun theSecretCards_ofASetGoal_areCountedApartFromItsBaseSet() {
        val set = goal(
            GoalKind.SET,
            target(1, 1),
            target(1, 0),
            target(2, 1, secret = true),
            target(1, 1, secret = true)
        )

        assertEquals(GoalProgress(1, 2, acquired = 1, target = 2, missing = 1), set.progress)
        val secret = set.secretProgress!!
        assertEquals(1, secret.completed)
        assertEquals(2, secret.total)
        assertEquals(2, secret.acquired)
        assertEquals(3, secret.target)
        assertEquals(1, secret.missing)
    }

    @Test
    fun withoutSecretCardsOrOutsideASetGoal_thereIsNoSecretProgress() {
        assertNull(goal(GoalKind.SET, target(1, 1)).secretProgress)
        // Another goal counts the secret cards the user chose in its own progress.
        val custom = goal(GoalKind.CUSTOM, target(1, 0), target(1, 1, secret = true))
        assertNull(custom.secretProgress)
        assertEquals(2, custom.progress.total)
    }

    @Test
    fun aWishlist_followsTheSameRulesAsAGoal() {
        val targets = arrayOf(target(3, 1), target(1, 1))

        assertEquals(
            goal(GoalKind.CUSTOM, *targets).progress,
            goal(GoalKind.WISHLIST, *targets).progress
        )
    }
}
